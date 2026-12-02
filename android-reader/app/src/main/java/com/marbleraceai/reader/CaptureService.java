package com.marbleraceai.reader;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.view.WindowManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.FirebaseDatabase;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.*;

public class CaptureService extends Service {
    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader reader;
    private HandlerThread thread;
    private Handler handler;
    private int left=0, top=0, right=100, bottom=100;
    private String lastSignature="";
    private long stableSince=0, lastSent=0;
    private static final int COLS=15, ROWS=14;
    private static final String CHANNEL="marble_reader";

    @Override public void onCreate() {
        super.onCreate();
        createChannel();
        Notification n=new Notification.Builder(this,CHANNEL).setContentTitle("MARBLE RACE AI")
          .setContentText("Preparando leitura da grade 15 x 14").setSmallIcon(android.R.drawable.ic_menu_view)
          .setOngoing(true).build();
        if(Build.VERSION.SDK_INT>=29) startForeground(7,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(7,n);
        thread=new HandlerThread("MarbleScreenReader");thread.start();handler=new Handler(thread.getLooper());
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent==null || !intent.hasExtra("data")) { stopSelf(); return START_NOT_STICKY; }
        Intent data=intent.getParcelableExtra("data");
        int code=intent.getIntExtra("resultCode",Activity.RESULT_CANCELED);
        android.content.SharedPreferences prefs=getSharedPreferences("reader",MODE_PRIVATE);
        left=prefs.getInt("left",0); top=prefs.getInt("top",0);
        right=prefs.getInt("right",100); bottom=prefs.getInt("bottom",100);
        try {
            MediaProjectionManager mgr=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            projection=mgr.getMediaProjection(code,data);
            projection.registerCallback(new MediaProjection.Callback(){@Override public void onStop(){stopSelf();}},handler);
            android.util.DisplayMetrics dm=new android.util.DisplayMetrics();
            WindowManager wm=(WindowManager)getSystemService(WINDOW_SERVICE);
            wm.getDefaultDisplay().getRealMetrics(dm);
            int w=dm.widthPixels,h=dm.heightPixels,dpi=dm.densityDpi;
            reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);
            virtualDisplay=projection.createVirtualDisplay("MarbleReader",w,h,dpi,
              DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);
            reader.setOnImageAvailableListener(r->{Image image=null;try{image=r.acquireLatestImage();if(image!=null)inspect(image);}catch(Exception e){updateNotification("Falha ao analisar a grade");}finally{if(image!=null)image.close();}},handler);
            signIn();
        } catch(Exception e) { updateNotification("Não foi possível iniciar a captura"); stopSelf(); }
        return START_NOT_STICKY;
    }

    private void signIn() {
        FirebaseAuth.getInstance().signInAnonymously()
          .addOnFailureListener(e -> updateNotification("Falha de autenticação Firebase"));
    }

    private void inspect(Image image) {
        if(FirebaseAuth.getInstance().getCurrentUser()==null)return;
        int w=image.getWidth(),h=image.getHeight();
        int x0=w*left/100, y0=h*top/100, x1=w*right/100, y1=h*bottom/100;
        if(x1<=x0 || y1<=y0)return;
        Image.Plane plane=image.getPlanes()[0]; ByteBuffer buf=plane.getBuffer();
        int rs=plane.getRowStride(), ps=plane.getPixelStride();
        ArrayList<Map<String,Object>> cells=new ArrayList<>();
        StringBuilder signature=new StringBuilder();
        for(int row=0;row<ROWS;row++) for(int col=0;col<COLS;col++) {
            int cx=x0+((2*col+1)*(x1-x0))/(2*COLS);
            int cy=y0+((2*row+1)*(y1-y0))/(2*ROWS);
            int rr=0,gg=0,bb=0,count=0;
            for(int dy=-2;dy<=2;dy++)for(int dx=-2;dx<=2;dx++){
                int sx=Math.max(0,Math.min(w-1,cx+dx)), sy=Math.max(0,Math.min(h-1,cy+dy));
                int idx=sy*rs+sx*ps;
                if(idx+2<buf.limit()){rr+=buf.get(idx)&255;gg+=buf.get(idx+1)&255;bb+=buf.get(idx+2)&255;count++;}
            }
            if(count==0)return;
            String color=classify(rr/count,gg/count,bb/count);
            if(color==null)return;
            signature.append(color.charAt(0)).append(',');
            Map<String,Object> cell=new HashMap<>();
            cell.put("row",row);cell.put("column",col);cell.put("color",color);
            cells.add(cell);
        }
        String current=signature.toString();
        long now=System.currentTimeMillis();
        if(!current.equals(lastSignature)){lastSignature=current;stableSince=now;return;}
        if(now-stableSince<1400 || now-lastSent<5000)return;
        lastSent=now;
        Map<String,Object> event=new HashMap<>();
        event.put("type","grid-snapshot");event.put("rows",ROWS);event.put("columns",COLS);
        event.put("cellCount",cells.size());event.put("cells",cells);
        event.put("capturedAt",new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",Locale.US).format(new Date(now)));
        event.put("deviceId","android-reader");event.put("method","screen-grid");
        FirebaseDatabase.getInstance().getReference("marbleRaceAI/events").push().setValue(event)
          .addOnSuccessListener(v->updateNotification("Grade enviada: 210 bolinhas"))
          .addOnFailureListener(e->updateNotification("Erro ao enviar grade ao Firebase"));
    }

    private String classify(int r,int g,int b) {
        int max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b));
        if(max<65)return "Preta";
        if(min>185 && max-min<55)return "Branca";
        if(r>125 && r>g*1.35 && r>b*1.25)return "Vermelha";
        if(r>155 && g>125 && b<125 && r>g*1.02)return "Amarela";
        if(g>75 && g>r*1.15 && g>b*1.08)return "Verde";
        if(b>85 && b>r*1.12 && b>g*1.06)return "Azul";
        return null;
    }

    private void updateNotification(String msg) {
        Notification n=new Notification.Builder(this,CHANNEL).setContentTitle("MARBLE RACE AI")
          .setContentText(msg).setSmallIcon(android.R.drawable.ic_menu_view).setOngoing(true).build();
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(7,n);
    }
    private void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"Leitor Marble Race",NotificationManager.IMPORTANCE_LOW);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}}
    @Override public void onDestroy(){if(virtualDisplay!=null)virtualDisplay.release();if(reader!=null)reader.close();if(projection!=null)projection.stop();if(thread!=null)thread.quitSafely();stopForeground(true);super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}