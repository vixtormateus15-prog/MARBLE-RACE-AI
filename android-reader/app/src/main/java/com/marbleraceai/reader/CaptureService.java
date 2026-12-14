package com.marbleraceai.reader;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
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
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class CaptureService extends Service {
    private MediaProjection projection; private VirtualDisplay virtualDisplay; private ImageReader reader;
    private HandlerThread thread; private Handler handler; private TextRecognizer textRecognizer;
    private final AtomicBoolean ocrBusy=new AtomicBoolean(false);
    private int left=0,top=0,right=100,bottom=100;
    private String lastSignature="",lastSentSignature="",lastOcrText="";
    private long stableSince=0,lastSent=0,lastStatusAt=0,lastOcrAttempt=0,lastOcrSent=0;
    private boolean visionAvailable=false;
    private static final int COLS=15,ROWS=14; private static final String CHANNEL="marble_reader";
    @Override public void onCreate(){
        super.onCreate();createChannel();
        Notification n=new Notification.Builder(this,CHANNEL).setContentTitle("MARBLE RACE AI")
          .setContentText("Preparando leitura da tela e OCR").setSmallIcon(android.R.drawable.ic_menu_view).setOngoing(true).build();
        if(Build.VERSION.SDK_INT>=29)startForeground(7,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);else startForeground(7,n);
        thread=new HandlerThread("MarbleScreenReader");thread.start();handler=new Handler(thread.getLooper());
        textRecognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        visionAvailable=MarbleVision.initialize();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null||!intent.hasExtra("data")){stopSelf();return START_NOT_STICKY;}
        Intent data=intent.getParcelableExtra("data");int code=intent.getIntExtra("resultCode",Activity.RESULT_CANCELED);
        android.content.SharedPreferences p=getSharedPreferences("reader",MODE_PRIVATE);
        left=p.getInt("left",0);top=p.getInt("top",0);right=p.getInt("right",100);bottom=p.getInt("bottom",100);
        try{
            MediaProjectionManager mgr=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            projection=mgr.getMediaProjection(code,data);
            projection.registerCallback(new MediaProjection.Callback(){@Override public void onStop(){stopSelf();}},handler);
            android.util.DisplayMetrics dm=new android.util.DisplayMetrics();WindowManager wm=(WindowManager)getSystemService(WINDOW_SERVICE);wm.getDefaultDisplay().getRealMetrics(dm);
            int w=dm.widthPixels,h=dm.heightPixels;
            reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);
            virtualDisplay=projection.createVirtualDisplay("MarbleReader",w,h,dm.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);
            reader.setOnImageAvailableListener(r->{Image im=null;try{im=r.acquireLatestImage();if(im!=null){inspect(im);}}catch(Exception e){updateNotification("Falha ao analisar a tela");}finally{if(im!=null)im.close();}},handler);
            FirebaseAuth.getInstance().signInAnonymously().addOnSuccessListener(auth->{
                reportVisionStatus(visionAvailable ? "OpenCV inicializado; aguardando análise dos quadros" : "ERRO: OpenCV não inicializou neste aparelho", visionAvailable);
                updateNotification(visionAvailable ? "Captura ativa; OpenCV pronto" : "Captura ativa, mas OpenCV falhou");
            }).addOnFailureListener(e->updateNotification("Falha de autenticação Firebase"));
        }catch(Exception e){updateNotification("Não foi possível iniciar a captura");stopSelf();}
        return START_NOT_STICKY;
    }
    private void inspect(Image image){
        if(FirebaseAuth.getInstance().getCurrentUser()==null){updateNotificationThrottled("Aguardando conexão Firebase");return;}
        runOcr(image);
        int w=image.getWidth(),h=image.getHeight(),x0=w*left/100,y0=h*top/100,x1=w*right/100,y1=h*bottom/100;
        if(x1<=x0||y1<=y0)return;
        Image.Plane plane=image.getPlanes()[0];ByteBuffer buf=plane.getBuffer();int rs=plane.getRowStride(),ps=plane.getPixelStride();
        ArrayList<Map<String,Object>> cells=new ArrayList<>();StringBuilder sig=new StringBuilder();
        for(int row=0;row<ROWS;row++)for(int col=0;col<COLS;col++){
            int cx=x0+((2*col+1)*(x1-x0))/(2*COLS),cy=y0+((2*row+1)*(y1-y0))/(2*ROWS);
            int rr=0,gg=0,bb=0,count=0;
            for(int dy=-2;dy<=2;dy++)for(int dx=-2;dx<=2;dx++){
                int sx=Math.max(0,Math.min(w-1,cx+dx)),sy=Math.max(0,Math.min(h-1,cy+dy)),idx=sy*rs+sx*ps;
                if(idx+2<buf.limit()){rr+=buf.get(idx)&255;gg+=buf.get(idx+1)&255;bb+=buf.get(idx+2)&255;count++;}
            }
            if(count==0)return;String color=classify(rr/count,gg/count,bb/count);if(color==null)color="Indefinida";
            sig.append(color).append('|');Map<String,Object> cell=new HashMap<>();
            cell.put("row",row);cell.put("column",col);cell.put("color",color);cells.add(cell);
        }
        String current=sig.toString();long now=System.currentTimeMillis();
        if(!current.equals(lastSignature)){lastSignature=current;stableSince=now;return;}
        if(current.equals(lastSentSignature)||now-stableSince<1200||now-lastSent<1200)return;
        Map<String,Object> event=new HashMap<>();event.put("type","grid-snapshot");event.put("rows",ROWS);event.put("columns",COLS);
        event.put("cellCount",cells.size());event.put("cells",cells);event.put("capturedAt",iso(now));
        event.put("deviceId","android-reader");event.put("method","screen-grid");
        FirebaseDatabase.getInstance().getReference("marbleRaceAI/events").push().setValue(event)
          .addOnSuccessListener(v->{lastSent=System.currentTimeMillis();lastSentSignature=current;updateNotification("Histórico enviado: até 210 posições");})
          .addOnFailureListener(e->{lastSentSignature="";updateNotification("Falha Firebase na grade: "+e.getMessage());});
    }
    private void runOcr(Image image){
        long now=System.currentTimeMillis();
        if(FirebaseAuth.getInstance().getCurrentUser()==null||now-lastOcrAttempt<1800||!ocrBusy.compareAndSet(false,true))return;
        lastOcrAttempt=now;
        Bitmap bitmap=null;
        try{
            int w=image.getWidth(),h=image.getHeight();Image.Plane plane=image.getPlanes()[0];
            ByteBuffer src=plane.getBuffer();int rowStride=plane.getRowStride(),pixelStride=plane.getPixelStride();
            int[] pixels=new int[w*h];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                int i=y*rowStride+x*pixelStride;
                int r=src.get(i)&255,g=src.get(i+1)&255,b=src.get(i+2)&255,a=pixelStride>3?(src.get(i+3)&255):255;
                pixels[y*w+x]=(a<<24)|(r<<16)|(g<<8)|b;
            }
            bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);bitmap.setPixels(pixels,0,w,0,0,w,h);
            final Bitmap captured=bitmap;
            if(visionAvailable) MarbleVision.analyze(captured,left,top,right,bottom);
            else updateNotificationThrottled("OCR ativo; OpenCV indisponível");
            textRecognizer.process(InputImage.fromBitmap(captured,0))
              .addOnSuccessListener(result->handleOcr(result))
              .addOnFailureListener(e->updateNotificationThrottled("Leitura de texto em andamento"))
              .addOnCompleteListener(task->{captured.recycle();ocrBusy.set(false);});
        }catch(Exception e){if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();ocrBusy.set(false);}
    }
    private void handleOcr(Text result){
        String text=result.getText()==null?"":result.getText().trim().replaceAll("\\s+"," ");
        if(text.length()<3||text.equals(lastOcrText))return;
        long now=System.currentTimeMillis();lastOcrText=text;
        Map<String,Object> event=new HashMap<>();event.put("type","screen-text");event.put("text",text);
        event.put("charCount",text.length());event.put("capturedAt",iso(now));
        event.put("deviceId","android-reader");event.put("method","mlkit-ocr");
        FirebaseDatabase.getInstance().getReference("marbleRaceAI/events").push().setValue(event)
          .addOnSuccessListener(v->{lastOcrSent=now;updateNotification("Texto da tela enviado para análise");})
          .addOnFailureListener(e->updateNotification("Erro ao enviar texto reconhecido"));
    }
    private void reportVisionStatus(String message,boolean available){
        Map<String,Object> event=new HashMap<>();event.put("type","vision-status");event.put("message",message);
        event.put("available",available);event.put("capturedAt",iso(System.currentTimeMillis()));event.put("deviceId","android-reader");
        FirebaseDatabase.getInstance().getReference("marbleRaceAI/events").push().setValue(event);
    }
    private String iso(long now){return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",Locale.US).format(new Date(now));}
    private String classify(int r,int g,int b){
        int max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b));
        if(min>185&&max-min<55)return "Branca";if(max-min<42)return "Cinza";
        if(r>125&&r>g*1.35&&r>b*1.25)return "Vermelha";
        if(r>155&&g>125&&b<125&&r>g*1.02)return "Amarela";
        if(g>75&&g>r*1.15&&g>b*1.08)return "Verde";
        if(b>85&&b>r*1.12&&b>g*1.06)return "Azul";return null;
    }
    private void updateNotificationThrottled(String msg){long now=System.currentTimeMillis();if(now-lastStatusAt>5000){lastStatusAt=now;updateNotification(msg);}}
    private void updateNotification(String msg){lastStatusAt=System.currentTimeMillis();
        Notification n=new Notification.Builder(this,CHANNEL).setContentTitle("MARBLE RACE AI").setContentText(msg)
          .setSmallIcon(android.R.drawable.ic_menu_view).setOngoing(true).build();
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(7,n);
    }
    private void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"Leitor Marble Race",NotificationManager.IMPORTANCE_LOW);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}}
    @Override public void onDestroy(){if(virtualDisplay!=null)virtualDisplay.release();if(reader!=null)reader.close();if(projection!=null)projection.stop();if(textRecognizer!=null)textRecognizer.close();if(thread!=null)thread.quitSafely();stopForeground(true);super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}