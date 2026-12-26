package com.painelled.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** O visual do app num lugar só: cores, cartões, botões e janelas. */
final class Ui {
    static final int TINTA = 0xFF14213D, FUNDO = 0xFFF2F4F7, CINZA = 0xFF5B6475, BORDA = 0xFFD5DAE3,
        VERDE = 0xFF1B6E3C, VERMELHO = 0xFFB3261E, AMBAR = 0xFFFFB000;
    static final int PRINCIPAL = 0, COMUM = 1, PERIGO = 2;

    private Ui() {}

    static int dp(Context c, float v) { return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f); }

    /** Título da tela, com o nome do painel embaixo: sempre à vista em qual deles se está mexendo. */
    static void titulo(Activity a, String t) {
        a.setTitle(t);
        if (a.getActionBar() != null) a.getActionBar().setSubtitle(Painel.atual(a).nome);
    }

    /** Coluna rolável que ocupa a tela. */
    static LinearLayout pagina(Activity a) {
        LinearLayout l = coluna(a);
        int p = dp(a, 16);
        l.setPadding(p, p, p, dp(a, 28));
        ScrollView sv = new ScrollView(a);
        sv.setBackgroundColor(FUNDO);
        sv.addView(l);
        a.setContentView(sv);
        return l;
    }

    static LinearLayout coluna(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout cartao(Context c) {
        LinearLayout l = coluna(c);
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        l.setBackground(fundo(c, Color.WHITE, BORDA, 14));
        return l;
    }

    static GradientDrawable fundo(Context c, int cor, int borda, int raio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(dp(c, raio));
        if (borda != 0) g.setStroke(dp(c, 1), borda);
        return g;
    }

    /** O mesmo fundo, com resposta ao toque. */
    static Drawable toque(Context c, int cor, int borda, int raio) {
        boolean escuro = Color.red(cor) + Color.green(cor) + Color.blue(cor) < 380;
        return new RippleDrawable(ColorStateList.valueOf(escuro ? 0x44FFFFFF : 0x22000000),
            fundo(c, cor, borda, raio), null);
    }

    static TextView texto(Context c, String s, int tam) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(tam);
        t.setTextColor(0xFF1D2433);
        return t;
    }

    static TextView dica(Context c, String s) {
        TextView t = texto(c, s, 14);
        t.setTextColor(CINZA);
        return t;
    }

    static TextView secao(Context c, String s) {
        TextView t = texto(c, s, 16);
        t.setTextColor(TINTA);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static Button botao(Context c, String nome, int tipo, final Runnable r) {
        Button b = new Button(c);
        b.setText(nome);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 48));
        b.setMinimumHeight(dp(c, 48));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(c, 8), 0, dp(c, 8), 0);
        b.setTextColor(tipo == PRINCIPAL ? Color.WHITE : tipo == PERIGO ? VERMELHO : TINTA);
        b.setBackground(toque(c, tipo == PRINCIPAL ? TINTA : Color.WHITE,
            tipo == PRINCIPAL ? 0 : tipo == PERIGO ? VERMELHO : 0xFFAEB6C4, 10));
        if (r != null) b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        return b;
    }

    static void ativa(View b, boolean sim) { b.setEnabled(sim); b.setAlpha(sim ? 1f : 0.4f); }

    /** Pinta um botão de escolha como marcado ou não. */
    static void marca(TextView b, boolean sel) {
        b.setBackground(toque(b.getContext(), sel ? TINTA : Color.WHITE, sel ? TINTA : 0xFFAEB6C4, 10));
        b.setTextColor(sel ? Color.WHITE : TINTA);
    }

    static EditText campo(Context c, String dica, String valor) {
        EditText e = new EditText(c);
        e.setHint(dica);
        e.setText(valor);
        e.setTextSize(18);
        e.setSingleLine(true);
        return e;
    }

    static EditText senha(Context c) {
        EditText e = campo(c, "Senha do controlador", "");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }

    static LinearLayout.LayoutParams lp(Context c, int cima) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(c, cima);
        return p;
    }

    /** Divide a linha em partes iguais. */
    static LinearLayout.LayoutParams parte(Context c, int esquerda) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.leftMargin = dp(c, esquerda);
        return p;
    }

    static void aviso(Activity a, String t, String m) {
        if (!a.isFinishing()) new AlertDialog.Builder(a).setTitle(t).setMessage(m).setPositiveButton("OK", null).show();
    }

    static void pergunta(Activity a, String t, View v, String m, String sim, final Runnable r) {
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(t);
        if (v != null) b.setView(v); else b.setMessage(m);
        b.setPositiveButton(sim, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) { r.run(); }
        }).setNegativeButton("Cancelar", null).show();
    }

    /** Janela que segura a tela até a conversa com a placa terminar. */
    static ProgressDialog espera(Activity a, String msg) {
        ProgressDialog p = new ProgressDialog(a);
        p.setMessage(msg + "\nNão desligue a placa nem saia desta tela.");
        p.setCancelable(false);
        p.show();
        p.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        return p;
    }

    /** Fecha a espera e mostra o resultado (pode ser chamado de qualquer linha de execução). */
    static void fim(final Activity a, final ProgressDialog p, final String titulo, final String msg) {
        a.runOnUiThread(new Runnable() { public void run() {
            try { p.dismiss(); } catch (Throwable ignored) {}
            aviso(a, titulo, msg);
        }});
    }
}
