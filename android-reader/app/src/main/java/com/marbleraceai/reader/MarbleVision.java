package com.marbleraceai.reader;

import android.graphics.Bitmap;
import android.graphics.Color;
import com.google.firebase.database.FirebaseDatabase;
import org.opencv.android.OpenCVLoader;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.MatOfFloat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;
import java.util.*;

/**
 * Visual detector for colored marble-like circles.
 * It reports detections and a bottom-most candidate only; a human must confirm
 * the winner because Hough detections can be ambiguous in overlapping stacks.
 */
public final class MarbleVision {
    private static long stableSince=0,lastSnapshot=0,lastErrorAt=0;
    private static String previousSignature="",candidateSignature="";
    private MarbleVision() {}
    public static boolean initialize(){ try{return OpenCVLoader.initLocal();}catch(Throwable t){return false;} }

    public static void analyze(Bitmap source,int left,int top,int right,int bottom) {
        if(source==null||source.isRecycled())return;
        int w=source.getWidth(),h=source.getHeight();
        int x0=Math.max(0,w*left/100),y0=Math.max(0,h*top/100);
        int x1=Math.min(w,w*right/100),y1=Math.min(h,h*bottom/100);
        if(x1-x0<80||y1-y0<80)return;
        Bitmap crop=Bitmap.createBitmap(source,x0,y0,x1-x0,y1-y0);
        Mat rgba=new Mat(),gray=new Mat(),circles=new Mat();
        try {
            org.opencv.android.Utils.bitmapToMat(crop,rgba);
            Imgproc.cvtColor(rgba,gray,Imgproc.COLOR_RGBA2GRAY);
            Imgproc.GaussianBlur(gray,gray,new Size(9,9),2.0,2.0);
            int minSide=Math.min(crop.getWidth(),crop.getHeight());
            int minRadius=Math.max(5,minSide/100);
            int maxRadius=Math.max(minRadius+3,minSide/18);
            Imgproc.HoughCircles(gray,circles,Imgproc.HOUGH_GRADIENT,1.2,
                Math.max(10,minRadius*1.45),110,27,minRadius,maxRadius);
            ArrayList<Map<String,Object>> balls=new ArrayList<>();
            StringBuilder signature=new StringBuilder();
            int total=(int)Math.min(circles.total(),500);
            for(int i=0;i<total;i++){
                double[] c=circles.get(0,i); if(c==null||c.length<3)continue;
                int cx=(int)Math.round(c[0]),cy=(int)Math.round(c[1]),radius=(int)Math.round(c[2]);
                if(cx<0||cy<0||cx>=crop.getWidth()||cy>=crop.getHeight())continue;
                int color=sampleColor(crop,cx,cy,radius);
                String name=classify(Color.red(color),Color.green(color),Color.blue(color));
                Map<String,Object> ball=new HashMap<>();
                ball.put("x",cx+x0);ball.put("y",cy+y0);ball.put("radius",radius);ball.put("color",name);
                balls.add(ball);
            }
            balls.sort((a,b)->Integer.compare((int)a.get("y"),(int)b.get("y")));
            for(Map<String,Object> b:balls)signature.append(((int)b.get("x"))/8).append(':')
                .append(((int)b.get("y"))/8).append(':').append(b.get("color")).append('|');
            String sig=signature.toString();long now=System.currentTimeMillis();
            if(!sig.equals(previousSignature)){previousSignature=sig;stableSince=now;candidateSignature="";}
            if(now-lastSnapshot>2500){lastSnapshot=now;sendSnapshot(balls,crop.getWidth(),crop.getHeight(),now);}
            if(balls.size()>=2&&sig.length()>0&&now-stableSince>=3500&&!sig.equals(candidateSignature)){
                candidateSignature=sig;
                Map<String,Object> bottomBall=balls.get(balls.size()-1);
                Map<String,Object> event=new HashMap<>();event.put("type","winner-candidate");
                event.put("candidate",bottomBall.get("color"));event.put("x",bottomBall.get("x"));
                event.put("y",bottomBall.get("y"));event.put("detectedCount",balls.size());
                event.put("stableForMs",now-stableSince);event.put("capturedAt",new Date(now).toString());
                event.put("confirmationRequired",true);
                FirebaseDatabase.getInstance().getReference("marbleRaceAI/events").push().setValue(event);
            }
        } catch(Throwable error) {
            long now=System.currentTimeMillis();
            if(now-lastErrorAt>10000){lastErrorAt=now;Map<String,Object> event=new HashMap<>();event.put("type","vision-error");event.put("message",error.getClass().getSimpleName()+": "+String.valueOf(error.getMessage()));event.put("capturedAt",new Date(now).toString());event.put("deviceId","android-reader");FirebaseDatabase.getInstance().getReference("marbleRaceAI/events").push().setValue(event);}
        } finally { rgba.release();gray.release();circles.release();crop.recycle(); }
    }

    private static void sendSnapshot(ArrayList<Map<String,Object>> balls,int w,int h,long now){
        Map<String,Object> event=new HashMap<>();event.put("type","visual-snapshot");
        event.put("detectedCount",balls.size());event.put("balls",balls);
        event.put("roiWidth",w);event.put("roiHeight",h);event.put("capturedAt",new Date(now).toString());
        event.put("method","opencv-hough-circles");
        FirebaseDatabase.getInstance().getReference("marbleRaceAI/events").push().setValue(event);
    }
    private static int sampleColor(Bitmap b,int x,int y,int radius){
        int inset=Math.max(1,radius/3),xx=Math.max(0,Math.min(b.getWidth()-1,x+inset));
        int yy=Math.max(0,Math.min(b.getHeight()-1,y));
        return b.getPixel(xx,yy);
    }
    private static String classify(int r,int g,int b){
        int max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b));
        if(min>185&&max-min<55)return "Branca";
        if(max-min<42)return "Cinza";
        if(r>125&&r>g*1.30&&r>b*1.22)return "Vermelha";
        if(r>150&&g>115&&b<125&&r>g*1.02)return "Amarela";
        if(g>75&&g>r*1.15&&g>b*1.08)return "Verde";
        if(b>80&&b>r*1.12&&b>g*1.05)return "Azul";
        return "Indefinida";
    }
}
