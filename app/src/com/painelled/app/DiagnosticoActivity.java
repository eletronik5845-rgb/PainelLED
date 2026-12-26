package com.painelled.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Tela Diagnóstico: mostra o registro e compartilha o relatório. */
public class DiagnosticoActivity extends Activity implements Diag.Listener {

    private TextView logView;
    private ScrollView sv;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Diagnóstico");

        int pad = dp(10);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(Ui.FUNDO);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        Button share = Ui.botao(this, "Compartilhar relatório", Ui.PRINCIPAL, new Runnable() { public void run() { shareReport(); } });
        row.addView(share, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f));

        Button clear = Ui.botao(this, "Limpar", Ui.COMUM, new Runnable() { public void run() {
            Diag.get().clear();
            Toast.makeText(DiagnosticoActivity.this, "Registro limpo.", Toast.LENGTH_SHORT).show();
        }});
        row.addView(clear, Ui.parte(this, 8));
        root.addView(row, lp());

        logView = new TextView(this);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextSize(12);
        logView.setTextColor(Color.BLACK);
        logView.setTextIsSelectable(true);
        logView.setPadding(dp(6), dp(6), dp(6), dp(6));

        sv = new ScrollView(this);
        sv.setBackgroundColor(Color.WHITE);
        sv.addView(logView);
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        svlp.topMargin = dp(8);
        root.addView(sv, svlp);

        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        Diag.get().addListener(this);
        refresh();
    }

    @Override protected void onPause() {
        super.onPause();
        Diag.get().removeListener(this);
    }

    public void onLog() {
        runOnUiThread(new Runnable() { public void run() { refresh(); } });
    }

    private void refresh() {
        logView.setText(Diag.get().text());
        sv.post(new Runnable() { public void run() { sv.fullScroll(View.FOCUS_DOWN); } });
    }

    private void shareReport() {
        String report = Diag.get().text();
        android.net.Uri uri = Report.saveToDownloads(this, report);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Relatório PainelLED v" + BuildInfo.VERSION);
        send.putExtra(Intent.EXTRA_TEXT, report);
        if (uri != null) {
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Toast.makeText(this, "Arquivo salvo na pasta Downloads.", Toast.LENGTH_LONG).show();
        }
        startActivity(Intent.createChooser(send, "Compartilhar relatório"));
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
    private LinearLayout.LayoutParams lp() {
        return new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
