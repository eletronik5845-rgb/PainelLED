package com.painelled.app;

import android.app.Activity;
import android.app.ProgressDialog;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Liga/desliga o painel e ajusta o brilho. Nada aqui apaga as mensagens da placa.
 * A senha do controlador é digitada aqui e nunca fica salva.
 */
public class EnviarActivity extends Activity {

    private EditText senha;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.titulo(this, "Ligar e brilho");
        LinearLayout root = Ui.pagina(this);

        root.addView(Ui.dica(this, "Nada aqui apaga as mensagens da placa. A senha não fica salva."));
        senha = Ui.senha(this);
        root.addView(senha, Ui.lp(this, 8));

        LinearLayout c = Ui.cartao(this);
        c.addView(Ui.secao(this, "Painel"));
        LinearLayout l = new LinearLayout(this);
        l.addView(Ui.botao(this, "Ligar", Ui.PRINCIPAL, new Runnable() { public void run() { liga(true); } }), Ui.parte(this, 0));
        l.addView(Ui.botao(this, "Desligar", Ui.COMUM, new Runnable() { public void run() { liga(false); } }), Ui.parte(this, 10));
        c.addView(l, Ui.lp(this, 10));
        root.addView(c, Ui.lp(this, 16));

        LinearLayout d = Ui.cartao(this);
        final TextView rotulo = Ui.secao(this, "Brilho: 16 (máximo)");
        d.addView(rotulo);
        final SeekBar brilho = new SeekBar(this);
        brilho.setMax(15);            // 0..15 -> nível 1..16
        brilho.setProgress(15);
        brilho.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                rotulo.setText("Brilho: " + (p + 1) + (p == 15 ? " (máximo)" : p == 0 ? " (mínimo)" : ""));
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        d.addView(brilho, Ui.lp(this, 14));
        d.addView(Ui.botao(this, "Aplicar brilho", Ui.PRINCIPAL, new Runnable() { public void run() {
            int nivel = brilho.getProgress() + 1;
            ProgressDialog e = comeca("Aplicando brilho " + nivel);
            if (e != null) Control.brightness(EnviarActivity.this, senha(), nivel, resposta(e));
        }}), Ui.lp(this, 14));
        root.addView(d, Ui.lp(this, 12));
    }

    private String senha() { return senha.getText().toString(); }

    private void liga(boolean sim) {
        ProgressDialog e = comeca(sim ? "Ligando o painel" : "Desligando o painel");
        if (e != null) Control.power(this, senha(), sim, resposta(e));
    }

    private ProgressDialog comeca(String oque) {
        if (senha().isEmpty()) { Ui.aviso(this, "Falta a senha", "Digite a senha do controlador primeiro."); return null; }
        Diag.get().line("---- Usuário pediu: " + oque + " ----");
        return Ui.espera(this, oque + "...");
    }

    private Control.Callback resposta(final ProgressDialog e) {
        return new Control.Callback() {
            public void onResult(boolean ok, String r) { Ui.fim(EnviarActivity.this, e, ok ? "Pronto" : "Não deu certo", r); }
        };
    }
}
