package com.painelled.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

/** Lista de painéis: tocar escolhe com qual deles o app vai trabalhar. */
public class PaineisActivity extends Activity {

    @Override protected void onCreate(Bundle b) { super.onCreate(b); setTitle("Painéis"); }

    @Override protected void onResume() {
        super.onResume();
        LinearLayout root = Ui.pagina(this);
        root.addView(Ui.dica(this, "Toque no painel que você quer usar. Cada um guarda as suas mensagens, hora e agenda."));
        int atual = Painel.atual(this).id;
        for (final Painel p : Painel.todos(this)) {
            LinearLayout c = Ui.cartao(this);
            boolean sel = p.id == atual;
            c.setBackground(Ui.toque(this, 0xFFFFFFFF, sel ? Ui.TINTA : Ui.BORDA, 14));
            android.widget.TextView n = Ui.secao(this, p.nome + (sel ? "  ✓" : ""));
            n.setTextSize(20);
            c.addView(n);
            c.addView(Ui.dica(this, p.rede.isEmpty() ? "Rede não informada" : "Rede " + p.rede));
            if (p.deTestes()) c.addView(Ui.dica(this, "Painel de testes"));
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                Painel.escolhe(PaineisActivity.this, p.id);
                finish();
            }});
            c.addView(Ui.botao(this, "Editar", Ui.COMUM, new Runnable() { public void run() { edita(p.id); } }), Ui.lp(this, 10));
            root.addView(c, Ui.lp(this, 12));
        }
        root.addView(Ui.botao(this, "Adicionar painel", Ui.PRINCIPAL, new Runnable() { public void run() { edita(0); } }), Ui.lp(this, 20));
    }

    private void edita(int id) { startActivity(new Intent(this, PainelActivity.class).putExtra("id", id)); }
}
