package com.marbleraceai.reader;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.graphics.Color;

public class MainActivity extends Activity {
    private static final int REQUEST_CAPTURE = 4102;
    private EditText xField, yField;
    private LinearLayout advancedPanel;
    private TextView status;

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);

        int bg = Color.rgb(7, 18, 14);
        int green = Color.rgb(48, 224, 130);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(34), dp(24), dp(24));
        root.setBackgroundColor(bg);

        TextView title = text("MARBLE RACE AI", 27, green);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        root.addView(title);

        TextView subtitle = text("LEITOR INTELIGENTE DE CORES", 13, Color.LTGRAY);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(8), 0, dp(28));
        root.addView(subtitle);

        TextView explanation = text(
            "Vamos começar?\n\n1. Deixe a corrida aberta na tela.\n2. Toque no botão abaixo.\n3. Quando o Android perguntar, escolha “Iniciar agora”.\n4. Volte para o leitor. Pronto!",
            16, Color.WHITE);
        explanation.setLineSpacing(dp(5), 1f);
        explanation.setPadding(dp(18), dp(18), dp(18), dp(18));
        explanation.setBackgroundColor(Color.rgb(17, 39, 29));
        root.addView(explanation);

        TextView privacy = text(
            "A autorização é uma proteção do Android. Ela permite ao leitor analisar as cores que aparecem na tela enquanto a leitura estiver ativa.",
            12, Color.rgb(180, 197, 187));
        privacy.setPadding(dp(4), dp(18), dp(4), dp(18));
        root.addView(privacy);

        Button start = new Button(this);
        start.setText("COMEÇAR LEITURA");
        start.setTextSize(17);
        start.setAllCaps(false);
        root.addView(start, new LinearLayout.LayoutParams(-1, dp(58)));

        Button advanced = new Button(this);
        advanced.setText("Ajustar ponto de leitura (opcional)");
        advanced.setAllCaps(false);
        root.addView(advanced);

        advancedPanel = new LinearLayout(this);
        advancedPanel.setOrientation(LinearLayout.VERTICAL);
        advancedPanel.setVisibility(View.GONE);
        TextView advancedInfo = text("Use estes valores somente se precisar mudar o ponto analisado. Por enquanto, mantenha 50 e 50.", 12, Color.LTGRAY);
        advancedPanel.addView(advancedInfo);
        xField = new EditText(this);
        xField.setSingleLine(true);
        xField.setText("50");
        xField.setTextColor(Color.WHITE);
        xField.setHint("X (%)");
        advancedPanel.addView(xField);
        yField = new EditText(this);
        yField.setSingleLine(true);
        yField.setText("50");
        yField.setTextColor(Color.WHITE);
        yField.setHint("Y (%)");
        advancedPanel.addView(yField);
        root.addView(advancedPanel);

        advanced.setOnClickListener(v -> {
            advancedPanel.setVisibility(advancedPanel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });

        Button stop = new Button(this);
        stop.setText("PARAR LEITURA");
        stop.setAllCaps(false);
        root.addView(stop, new LinearLayout.LayoutParams(-1, dp(50)));

        status = text("Status: aguardando para começar.", 14, green);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(20), 0, 0);
        root.addView(status);

        start.setOnClickListener(v -> {
            try {
                int x = 50, y = 50;
                if (advancedPanel.getVisibility() == View.VISIBLE) {
                    x = Integer.parseInt(xField.getText().toString().trim());
                    y = Integer.parseInt(yField.getText().toString().trim());
                }
                if (x < 0 || x > 100 || y < 0 || y > 100) {
                    status.setText("Use valores entre 0 e 100.");
                    return;
                }
                getSharedPreferences("reader", MODE_PRIVATE).edit().putInt("x", x).putInt("y", y).apply();
                status.setText("Aguardando sua autorização do Android...");
                MediaProjectionManager mgr = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
                startActivityForResult(mgr.createScreenCaptureIntent(), REQUEST_CAPTURE);
            } catch (Exception e) {
                status.setText("Confira os números do ponto de leitura.");
            }
        });

        stop.setOnClickListener(v -> {
            stopService(new Intent(this, CaptureService.class));
            status.setText("Status: leitura parada.");
        });

        setContentView(root);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CAPTURE) {
            if (resultCode == RESULT_OK && data != null) {
                Intent service = new Intent(this, CaptureService.class);
                service.putExtra("resultCode", resultCode);
                service.putExtra("data", data);
                startForegroundService(service);
                status.setText("LEITURA ATIVA! Deixe a corrida visível na tela.");
            } else {
                status.setText("Autorização não concedida. Toque em COMEÇAR LEITURA para tentar novamente.");
            }
        }
    }
}