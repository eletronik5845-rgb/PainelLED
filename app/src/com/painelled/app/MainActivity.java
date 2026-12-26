package com.painelled.app;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Tela inicial: o painel escolhido e o que dá para fazer com ele. */
public class MainActivity extends Activity {

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Fontes.carrega(this);
    }

    @Override protected void onResume() { super.onResume(); monta(); }

    private void monta() {
        final Painel p = Painel.atual(this);
        LinearLayout root = Ui.pagina(this);

        // ---- o painel escolhido ----
        LinearLayout c = Ui.cartao(this);
        LinearLayout topo = new LinearLayout(this);
        topo.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout nomes = Ui.coluna(this);
        nomes.addView(Ui.dica(this, "Painel escolhido"));
        TextView nome = Ui.secao(this, p.nome);
        nome.setTextSize(22);
        nomes.addView(nome);
        topo.addView(nomes, Ui.parte(this, 0));
        topo.addView(Ui.botao(this, "Trocar", Ui.COMUM, abre(PaineisActivity.class)),
            new LinearLayout.LayoutParams(Ui.dp(this, 96), ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(topo);

        List<Mensagem> l = Mensagem.le(this);
        boolean hora = Mensagem.horaLigada(this);
        PreviaActivity.PainelView v = new PreviaActivity.PainelView(this);
        if (!l.isEmpty()) v.mostra(l.get(0)); else if (hora) v.mostra(Mensagem.leHora(this));
        LinearLayout.LayoutParams vp = Ui.lp(this, 12);
        vp.height = Ui.dp(this, 56);
        c.addView(v, vp);
        c.addView(Ui.dica(this, (l.isEmpty() ? "Nenhuma mensagem criada" : l.size() == 1 ? "1 mensagem"
            : l.size() + " mensagens") + (hora ? " e a hora" : "") + " neste celular"), Ui.lp(this, 8));
        root.addView(c);

        // ---- o que fazer ----
        LinearLayout a = linha(root);
        quadro(a, 0, R.drawable.ic_mensagens, "Mensagens", "Criar e enviar", abre(MensagensActivity.class));
        quadro(a, 12, R.drawable.ic_hora, "Hora no painel", "Mostrar ou não", new Runnable() { public void run() {
            startActivity(new Intent(MainActivity.this, PreviaActivity.class).putExtra("hora", true));
        }});
        LinearLayout d = linha(root);
        quadro(d, 0, R.drawable.ic_ligar, "Ligar e brilho", "Ligar, desligar, brilho", abre(EnviarActivity.class));
        quadro(d, 12, R.drawable.ic_agenda, "Relógio e agenda", "Ligar sozinho na hora", abre(AgendaActivity.class));

        // ---- ferramentas ----
        root.addView(Ui.secao(this, "Ferramentas"), Ui.lp(this, 24));
        ferramenta(root, "Testar conexão", new Runnable() { public void run() { testar(); } }, false);
        ferramenta(root, "Fazer cópia de segurança", new Runnable() { public void run() { copiar(p); } }, false);
        if (p.deTestes()) ferramenta(root, "Restaurar painel de testes",
            new Runnable() { public void run() { pedirRestaurar(); } }, true);
        ferramenta(root, "Diagnóstico", abre(DiagnosticoActivity.class), false);

        TextView ver = Ui.dica(this, "PainelLED " + BuildInfo.VERSION);
        ver.setGravity(Gravity.CENTER);
        root.addView(ver, Ui.lp(this, 20));
    }

    private Runnable abre(final Class<?> tela) {
        return new Runnable() { public void run() { startActivity(new Intent(MainActivity.this, tela)); } };
    }

    private LinearLayout linha(LinearLayout root) {
        LinearLayout l = new LinearLayout(this);
        root.addView(l, Ui.lp(this, 12));
        return l;
    }

    private void quadro(LinearLayout l, int esq, int icone, String nome, String dica, final Runnable r) {
        LinearLayout q = Ui.cartao(this);
        q.setBackground(Ui.toque(this, 0xFFFFFFFF, Ui.BORDA, 14));
        ImageView i = new ImageView(this);
        i.setImageResource(icone);
        q.addView(i, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
        q.addView(Ui.secao(this, nome), Ui.lp(this, 10));
        q.addView(Ui.dica(this, dica));
        q.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        LinearLayout.LayoutParams p = Ui.parte(this, esq);
        p.height = ViewGroup.LayoutParams.MATCH_PARENT;
        l.addView(q, p);
    }

    private void ferramenta(LinearLayout root, String nome, Runnable r, boolean perigo) {
        Button b = Ui.botao(this, nome, perigo ? Ui.PERIGO : Ui.COMUM, r);
        root.addView(b, Ui.lp(this, 8));
    }

    // ---- ações ----

    private void testar() {
        Diag.get().line("---- Usuário tocou em 'Testar conexão' ----");
        final ProgressDialog e = Ui.espera(this, "Procurando o painel...");
        Net.connectAndRead(this, new Net.Callback() {
            public void onResult(boolean ok, String r) { Ui.fim(MainActivity.this, e, ok ? "Conexão certa" : "Não deu certo", r); }
        });
    }

    private void copiar(final Painel p) {
        Diag.get().line("---- Usuário tocou em 'Fazer cópia de segurança' ----");
        final ProgressDialog e = Ui.espera(this, "Lendo o conteúdo da placa...");
        Backup.run(this, p.nome, new Backup.Callback() {
            public void onResult(boolean ok, String r) {
                if (ok) { p.copiado = true; p.grava(MainActivity.this); }
                Ui.fim(MainActivity.this, e, ok ? "Cópia guardada" : "Não deu certo", r);
            }
        });
    }

    private void pedirRestaurar() {
        final EditText senha = Ui.senha(this);
        LinearLayout box = Ui.coluna(this);
        box.setPadding(Ui.dp(this, 24), Ui.dp(this, 12), Ui.dp(this, 24), 0);
        box.addView(Ui.texto(this, "Coloca de volta as mensagens originais que estavam na placa.\n\n"
            + "Use SÓ no painel de testes: em outro painel, isto apagaria o conteúdo dele.", 15));
        box.addView(senha, Ui.lp(this, 8));
        Ui.pergunta(this, "Restaurar painel de testes", box, null, "Restaurar", new Runnable() { public void run() {
            String s = senha.getText().toString();
            if (s.isEmpty()) { Ui.aviso(MainActivity.this, "Falta a senha", "Nada foi enviado."); return; }
            Diag.get().line("---- Usuário tocou em 'Restaurar painel' ----");
            final ProgressDialog e = Ui.espera(MainActivity.this, "Restaurando o painel...");
            Restaurar.run(MainActivity.this, s, new Restaurar.Callback() {
                public void onResult(boolean ok, String r) {
                    Ui.fim(MainActivity.this, e, ok ? "Painel restaurado" : "Não deu certo", r);
                }
            });
        }});
    }
}
