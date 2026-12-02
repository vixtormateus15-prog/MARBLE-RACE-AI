package com.marbleraceai.reader;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.widget.*;
import android.view.View;
import android.graphics.Color;

public class MainActivity extends Activity {
    private static final int REQUEST_CAPTURE = 4102;
    private EditText xField, yField;
    private TextView status;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28,36,28,28);
        root.setBackgroundColor(Color.rgb(8,18,15));
        TextView title = new TextView(this);
        title.setText("MARBLE RACE AI");
        title.setTextColor(Color.rgb(55,229,142));
        title.setTextSize(25); title.setPadding(0,0,0,12);
        root.addView(title);
        TextView info = new TextView(this);
        info.setText("LEITOR DE TELA • BETA\n\nA captura só começa após sua autorização do Android. Mantenha o jogo aberto no primeiro celular.\n\nCalibre o ponto onde aparece a cor do resultado final. As coordenadas são percentuais da tela.");
        info.setTextColor(Color.WHITE); info.setTextSize(14);
        root.addView(info);
        xField = new EditText(this); xField.setSingleLine(true); xField.setText("50");
        xField.setHint("X em % (0 a 100)"); xField.setTextColor(Color.WHITE); xField.setHintTextColor(0xff9aab9f);
        root.addView(xField);
        yField = new EditText(this); yField.setSingleLine(true); yField.setText("50");
        yField.setHint("Y em % (0 a 100)"); yField.setTextColor(Color.WHITE); yField.setHintTextColor(0xff9aab9f);
        root.addView(yField);
        Button start = new Button(this); start.setText("AUTORIZAR CAPTURA DA TELA");
        root.addView(start);
        Button stop = new Button(this); stop.setText("PARAR LEITOR"); root.addView(stop);
        status = new TextView(this); status.setText("Aguardando autorização."); status.setTextColor(0xff9aab9f); status.setPadding(0,24,0,0); root.addView(status);
        start.setOnClickListener(v -> {
            try {
                int x = Math.max(0,Math.min(100,Integer.parseInt(xField.getText().toString())));
                int y = Math.max(0,Math.min(100,Integer.parseInt(yField.getText().toString())));
                getSharedPreferences("reader",MODE_PRIVATE).edit().putInt("x",x).putInt("y",y).apply();
                MediaProjectionManager mgr=(MediaProjectionManager)getSystemService(Context.MEDIA_PROJECTION_SERVICE);
                startActivityForResult(mgr.createScreenCaptureIntent(),REQUEST_CAPTURE);
            } catch(Exception e) { status.setText("Informe X e Y entre 0 e 100."); }
        });
        stop.setOnClickListener(v -> { stopService(new Intent(this,CaptureService.class)); status.setText("Leitor parado."); });
        setContentView(root);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==REQUEST_CAPTURE) {
            if(resultCode==RESULT_OK && data!=null) {
                Intent service=new Intent(this,CaptureService.class);
                service.putExtra("resultCode",resultCode); service.putExtra("data",data);
                startForegroundService(service);
                status.setText("Captura autorizada. Abra o Marble Race para iniciar a leitura.");
            } else status.setText("Permissão de captura não concedida.");
        }
    }
}