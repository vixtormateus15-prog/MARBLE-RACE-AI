package com.marbleraceai.reader;

import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.graphics.Color;
import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

public class MainActivity extends ComponentActivity {
    private EditText leftField, topField, rightField, bottomField;
    private LinearLayout calibrationPanel;
    private TextView status;
    private ActivityResultLauncher<Intent> captureLauncher;

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
    private TextView text(String value, int size, int color) {
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;
    }
    private EditText percentField(String hint,String value) {
        EditText f=new EditText(this);f.setSingleLine(true);f.setText(value);f.setTextColor(Color.WHITE);f.setHintTextColor(Color.LTGRAY);f.setHint(hint);f.setInputType(2);return f;
    }
    private void addField(LinearLayout parent,String label,EditText field) {
        parent.addView(text(label,13,Color.LTGRAY));parent.addView(field);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        captureLauncher=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), this::onCaptureResult);
        int bg=Color.rgb(7,18,14),green=Color.rgb(48,224,130);
        android.content.SharedPreferences prefs=getSharedPreferences("reader",MODE_PRIVATE);
        if((prefs.getInt("top",-1)==72&&prefs.getInt("bottom",-1)==87)||(prefs.getInt("top",-1)==34&&prefs.getInt("bottom",-1)==87)){prefs.edit().putInt("top",49).putInt("bottom",89).apply();}
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(22),dp(24),dp(22),dp(20));root.setBackgroundColor(bg);
        TextView title=text("MARBLE RACE AI",26,green);title.setGravity(Gravity.CENTER);title.setTypeface(null,1);root.addView(title);
        TextView subtitle=text("LEITOR DO HISTÓRICO DE VENCEDORES",14,Color.LTGRAY);subtitle.setGravity(Gravity.CENTER);subtitle.setPadding(0,dp(8),0,dp(18));root.addView(subtitle);
        TextView explanation=text("1. Abra Estatísticas no jogo e selecione 500 rodadas.\n2. Ajuste a área para incluir somente a grade de vencedores.\n3. Inicie a captura e autorize o Android.\n4. O leitor analisará 210 posições visíveis (15 colunas x 14 linhas).\n5. Você pode sair do painel; a captura continua pela notificação enquanto o Android permitir.",15,Color.WHITE);
        explanation.setPadding(dp(14),dp(14),dp(14),dp(14));explanation.setBackgroundColor(Color.rgb(17,39,29));root.addView(explanation);
        Button calibrate=new Button(this);calibrate.setText("AJUSTAR ÁREA DA GRADE");calibrate.setAllCaps(false);root.addView(calibrate);
        calibrationPanel=new LinearLayout(this);calibrationPanel.setOrientation(LinearLayout.VERTICAL);calibrationPanel.setVisibility(View.GONE);
        TextView info=text("Informe os limites da grade HISTÓRICO DE VENCEDORES, em porcentagem da tela. No layout do vídeo, comece perto de 49% no topo e 89% na base. Inclua somente as 210 bolinhas, sem gráficos ou controles.",12,Color.LTGRAY);calibrationPanel.addView(info);
        leftField=percentField("Esquerda (%)",String.valueOf(prefs.getInt("left",2)));
        topField=percentField("Topo (%)",String.valueOf(prefs.getInt("top",49)));
        rightField=percentField("Direita (%)",String.valueOf(prefs.getInt("right",98)));
        bottomField=percentField("Base (%)",String.valueOf(prefs.getInt("bottom",89)));
        addField(calibrationPanel,"Esquerda",leftField);addField(calibrationPanel,"Topo",topField);
        addField(calibrationPanel,"Direita",rightField);addField(calibrationPanel,"Base",bottomField);
        Button save=new Button(this);save.setText("SALVAR ÁREA");save.setAllCaps(false);calibrationPanel.addView(save);
        root.addView(calibrationPanel);
        calibrate.setOnClickListener(v->calibrationPanel.setVisibility(calibrationPanel.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        save.setOnClickListener(v->{
            try{
                int l=Integer.parseInt(leftField.getText().toString()),t=Integer.parseInt(topField.getText().toString());
                int r=Integer.parseInt(rightField.getText().toString()),b=Integer.parseInt(bottomField.getText().toString());
                if(l<0||t<0||r>100||b>100||r<=l||b<=t){status.setText("Confira os limites: valores de 0 a 100 e direita/base maiores.");return;}
                prefs.edit().putInt("left",l).putInt("top",t).putInt("right",r).putInt("bottom",b).apply();
                status.setText("Área salva: "+l+"%, "+t+"% até "+r+"%, "+b+"%.");
                calibrationPanel.setVisibility(View.GONE);
            }catch(Exception e){status.setText("Digite números inteiros de 0 a 100.");}
        });
        Button start=new Button(this);start.setText("COMEÇAR LEITURA");start.setTextSize(17);start.setAllCaps(false);root.addView(start,new LinearLayout.LayoutParams(-1,dp(58)));
        Button stop=new Button(this);stop.setText("PARAR LEITURA");stop.setAllCaps(false);root.addView(stop,new LinearLayout.LayoutParams(-1,dp(50)));
        status=text("Status: aguardando para começar.",14,green);status.setGravity(Gravity.CENTER);status.setPadding(0,dp(18),0,0);root.addView(status);
        start.setOnClickListener(v->requestCapturePermission());
        stop.setOnClickListener(v->{stopService(new Intent(this,CaptureService.class));status.setText("Leitura parada.");});
        setContentView(root);
    }

    private void requestCapturePermission() {
        try {
            MediaProjectionManager mgr=(MediaProjectionManager)getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            if(mgr==null){status.setText("Erro: serviço de captura de tela indisponível neste Android.");return;}
            status.setText("Abrindo autorização de captura do Android...");
            captureLauncher.launch(mgr.createScreenCaptureIntent());
        } catch(Exception e) {
            status.setText("Não foi possível abrir a autorização: "+e.getClass().getSimpleName());
        }
    }

    private void onCaptureResult(ActivityResult result) {
        if(result.getResultCode()==RESULT_OK&&result.getData()!=null) {
            try {
                Intent service=new Intent(this,CaptureService.class);
                service.putExtra("resultCode",result.getResultCode());
                service.putExtra("data",result.getData());
                if(Build.VERSION.SDK_INT>=26) startForegroundService(service); else startService(service);
                status.setText("LEITURA ATIVA — captura em segundo plano pela notificação.");
            } catch(Exception e) {
                status.setText("Autorizado, mas o leitor não iniciou: "+e.getClass().getSimpleName());
            }
        } else {
            status.setText("Autorização cancelada ou não recebida. Toque em COMEÇAR LEITURA e permita a captura.");
        }
    }
}
