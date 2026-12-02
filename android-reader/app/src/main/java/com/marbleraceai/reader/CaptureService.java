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
import com.google.firebase.database.DatabaseReference;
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
    private int sampleX=50, sampleY=50;
    private String lastColor="";
    private long stableSince=0, lastSent=0;
    private static final String CHANNEL="marble_reader";
    @Override public void onCreate() {
        super.onCreate();
        createChannel();
        Notification n=new Notification.Builder(this,CHANNEL).setContentTitle("MARBLE RACE AI")
          .setContentText("Leitor de tela ativo").setSmallIcon(android.R.drawable.ic_menu_view)
          .setOngoing(true).build();
        if(Build.VERSION.SDK_INT>=29) startForeground(7,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(7,n);
        thread=new HandlerThread("MarbleScreenReader");thread.start();handler=new Handler(thread.getLooper());
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent==null || !intent.hasExtra("data")) { stopSelf(); return START_NOT_STICKY; }
        Intent data=intent.getParcelableExtra("data");
        int code=intent.getIntExtra("resultCode",Activity.RESULT_CANCELED);
        sampleX=getSharedPreferences("reader",MODE_PRIVATE).getInt("x",50);
        sampleY=getSharedPreferences("reader",MODE_PRIVATE).getInt("y",50);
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
            reader.setOnImageAvailableListener(r->{Image image=null;try{image=r.acquireLatestImage();if(image!=null)inspect(image);}catch(Exception ignored){}finally{if(image!=null)image.close();}},handler);
            signIn();
        } catch(Exception e) { stopSelf(); }
        return START_NOT_STICKY;
    }
    private void signIn() {
        FirebaseAuth.getInstance().signInAnonymously().addOnFailureListener(e -> updateNotification("Falha de autenticação Firebase"));
    }
    private void inspect(Image image) {
        if(FirebaseAuth.getInstance().getCurrentUser()==null)return;
        Image.Plane plane=image.getPlanes()[0];ByteBuffer buf=plane.getBuffer();
        int w=image.getWidth(),h=image.getHeight(),cx=Math.max(3,Math.min(w-4,w*sampleX/100)),cy=Math.max(3,Math.min(h-4,h*sampleY/100));
        int rs=plane.getRowStride(),ps=plane.getPixelStride(),rr=0,gg=0,bb=0,count=0;
        for(int dy=-3;dy<=3;dy++)for(int dx=-3;dx<=3;dx++){
            int idx=(cy+dy)*rs+(cx+dx)*ps;
            if(idx+2<buf.limit()){rr+=buf.get(idx)&255;gg+=buf.get(idx+1)&255;bb+=buf.get(idx+2)&255;count++;}
        }
        if(count==0)return;
        String color=classify(rr/count,gg/count,bb/count);
        if(color==null){lastColor="";stableSince=0;return;}
        long now=System.currentTimeMillis();
        if(!color.equals(lastColor)){lastColor=color;stableSince=now;return;}
        if(now-stableSince<1800 || now-lastSent<9000)return;
        lastSent=now;
        Map<String,Object> event=new HashMap<>();
        event.put("color",color);event.put("capturedAt",new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",Locale.US).format(new Date(now)));
        event.put("deviceId","android-reader");event.put("method","screen-sample");
        FirebaseDatabase.getInstance().getReference("marbleRaceAI/events").push().setValue(event)
          .addOnSuccessListener(v->updateNotification("Leitura enviada: "+color))
          .addOnFailureListener(e->updateNotification("Erro ao enviar dados"));
    }
    private String classify(int r,int g,int b) {
        int max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b));
        if(max-min<30)return max>190?"Branco":max<145?"Cinza":null;
        if(r>145&&r>g*1.28&&r>b*1.2)return "Vermelho";
        if(r>155&&g>120&&b<120&&r>g*1.08)return "Amarelo";
        if(g>85&&g>r*1.15&&g>b*1.08)return "Verde";
        if(b>90&&b>r*1.1&&b>g*1.04)return "Azul";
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