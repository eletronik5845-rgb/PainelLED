package com.painelled.app;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Lista de mensagens: cada uma com seu horário. O envio manda as marcadas de uma vez. */
public class MensagensActivity extends Activity {

    private List<Mensagem> lista, envio;    // envio = as marcadas mais a hora, se estiver ligada
    private Painel painel;
    private LinearLayout caixa;
    private TextView memoria, hora;
    private Button enviar, todas, originais;     // originais: as que o painel de testes tinha antes do app
    private boolean grande;          // passa do maior envio já provado nesta placa

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        painel = Painel.atual(this);
        Ui.titulo(this, "Mensagens");
        Fontes.carrega(this);
        LinearLayout root = Ui.pagina(this);
        root.addView(Ui.dica(this, "Marque as mensagens que vão para o painel e toque em Enviar. "
            + "As que valem no mesmo horário aparecem uma depois da outra."));
        todas = Ui.botao(this, "", Ui.COMUM, new Runnable() { public void run() {
            boolean marca = marcadas() < lista.size();
            for (Mensagem m : lista) m.envia = marca;
            guarda();
        }});
        root.addView(todas, Ui.lp(this, 12));
        caixa = Ui.coluna(this);
        root.addView(caixa, Ui.lp(this, 0));
        root.addView(Ui.botao(this, "Nova mensagem", Ui.COMUM, new Runnable() { public void run() { edita(-1); } }), Ui.lp(this, 12));
        originais = Ui.botao(this, "", Ui.COMUM, new Runnable() { public void run() {
            lista.addAll(Mensagem.originaisQueFaltam(MensagensActivity.this, lista));
            guarda();
        }});
        root.addView(originais, Ui.lp(this, 8));

        LinearLayout h = Ui.cartao(this);
        hora = Ui.secao(this, "");
        h.addView(hora);
        h.addView(Ui.botao(this, "Mudar a hora no painel", Ui.COMUM, new Runnable() { public void run() {
            startActivity(new Intent(MensagensActivity.this, PreviaActivity.class).putExtra("hora", true));
        }}), Ui.lp(this, 10));
        root.addView(h, Ui.lp(this, 16));

        LinearLayout g = Ui.cartao(this);
        g.addView(Ui.secao(this, "Guardar ou passar para outro celular"));
        g.addView(Ui.dica(this, "Leva as mensagens, os horários e a hora do painel. A senha não vai."));
        LinearLayout sa = new LinearLayout(this);
        poe(sa, "Salvar lista", new Runnable() { public void run() { salvaLista(); } });
        poe(sa, "Abrir lista", new Runnable() { public void run() {
            pede(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), ABRIR);
        }});
        g.addView(sa, Ui.lp(this, 10));
        root.addView(g, Ui.lp(this, 12));

        memoria = Ui.dica(this, "");
        root.addView(memoria, Ui.lp(this, 16));
        enviar = Ui.botao(this, "Enviar para o painel", Ui.PRINCIPAL, new Runnable() { public void run() { pedeSenha(); } });
        root.addView(enviar, Ui.lp(this, 8));
        root.addView(Ui.dica(this, "O que você enviar substitui o que está no painel \"" + painel.nome + "\"."), Ui.lp(this, 8));
    }

    @Override protected void onResume() { super.onResume(); lista = Mensagem.le(this); mostra();
        if (getIntent().getBooleanExtra("enviar", false)) {      // veio da tela da hora
            getIntent().removeExtra("enviar");
            if (enviar.isEnabled()) pedeSenha();
        }
    }

    private void mostra() {
        hora.setText(Mensagem.horaLigada(this) ? "Hora no painel: LIGADA (vai junto no envio)" : "Hora no painel: desligada");
        caixa.removeAllViews();
        for (int i = 0; i < lista.size(); i++) caixa.addView(cartao(i), Ui.lp(this, 12));
        if (lista.isEmpty()) {
            TextView v = Ui.texto(this, "Nenhuma mensagem ainda.", 16);
            v.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 8));
            caixa.addView(v);
        }
        int faltam = painel.deTestes() ? Mensagem.originaisQueFaltam(this, lista).size() : 0;
        originais.setVisibility(faltam > 0 ? View.VISIBLE : View.GONE);
        originais.setText(faltam == 1 ? "Trazer 1 mensagem original" : "Trazer as " + faltam + " mensagens originais");
        resumo();
    }

    private int marcadas() {
        int n = 0;
        for (Mensagem m : lista) if (m.envia) n++;
        return n;
    }

    /** O que muda quando uma mensagem é marcada ou desmarcada: o que vai no envio e o espaço usado. */
    private void resumo() {
        envio = Mensagem.doPainel(this, lista);
        grande = false;
        int n1 = marcadas();
        todas.setVisibility(lista.size() > 1 ? View.VISIBLE : View.GONE);
        todas.setText(n1 < lista.size() ? "Marcar todas" : "Desmarcar todas");
        enviar.setText(n1 == lista.size() || n1 == 0 ? "Enviar para o painel" : "Enviar " + n1 + " de " + lista.size() + " para o painel");
        boolean cabe = !envio.isEmpty();
        if (envio.isEmpty()) memoria.setText(lista.isEmpty() ? "" : "Marque pelo menos uma mensagem para enviar.");
        else try {
            int n = Restaurar.tamanho(this, Mensagem.paraPlaca(envio));
            int uso = (int) Math.ceil(100.0 * n / Programa.MAX_N);
            grande = n > Programa.PROVADO_N;
            cabe = uso <= 100;
            memoria.setText(cabe ? "Espaço usado: " + uso + "%"
                : "Não cabe na placa (" + uso + "%). Apague uma mensagem ou encurte um texto.");
        } catch (Exception e) {
            cabe = false;
            memoria.setText("Não consegui calcular o espaço: " + e.getMessage());
        }
        memoria.setTextColor(cabe || envio.isEmpty() ? Ui.CINZA : Ui.VERMELHO);
        Ui.ativa(enviar, cabe);
    }

    private static final String VAI = "Vai para o painel", NAO_VAI = "Não vai (fica só no celular)";

    private View cartao(final int i) {
        final Mensagem m = lista.get(i);
        LinearLayout c = Ui.cartao(this);
        final CheckBox vai = new CheckBox(this);
        vai.setTextSize(16);
        vai.setChecked(m.envia);
        vai.setText(m.envia ? VAI : NAO_VAI);
        vai.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            m.envia = vai.isChecked();
            vai.setText(m.envia ? VAI : NAO_VAI);
            Mensagem.grava(MensagensActivity.this, lista);
            resumo();
        }});
        c.addView(vai);
        PreviaActivity.PainelView p = new PreviaActivity.PainelView(this);
        p.mostra(m);
        c.addView(p, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
        c.addView(Ui.secao(this, m.titulo()), Ui.lp(this, 10));
        c.addView(Ui.dica(this, m.quando()));

        LinearLayout l = new LinearLayout(this);
        poe(l, "Editar", new Runnable() { public void run() { edita(i); } });
        if (i > 0) poe(l, "Subir", new Runnable() { public void run() {
            lista.remove(i); lista.add(i - 1, m); guarda();
        }});
        poe(l, "Apagar", new Runnable() { public void run() {
            Ui.pergunta(MensagensActivity.this, "Apagar esta mensagem?", null,
                "\"" + m.titulo() + "\"\n\nEla sai da lista do celular. O painel só muda no próximo envio.", "Apagar",
                new Runnable() { public void run() { lista.remove(i); guarda(); } });
        }});
        c.addView(l, Ui.lp(this, 10));
        return c;
    }

    private void guarda() { Mensagem.grava(this, lista); mostra(); }

    private void edita(int i) {
        startActivity(new Intent(this, PreviaActivity.class).putExtra("indice", i));
    }

    // ---- lista em arquivo ----

    private static final int ABRIR = 1, SALVAR = 2;

    private void pede(Intent i, int qual) {
        try { startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE), qual); }
        catch (android.content.ActivityNotFoundException e) {
            Ui.aviso(this, "Não deu certo", "Este celular não tem um aplicativo para escolher arquivos.");
        }
    }

    private void salvaLista() {
        Lista l = Lista.doCelular(this);
        if (l.vazia()) { Ui.aviso(this, "Nada para salvar", "A lista está vazia."); return; }
        final String nome = Lista.nomeArquivo();
        if (android.os.Build.VERSION.SDK_INT < 29) {      // sem acesso direto a Downloads: a pessoa escolhe onde
            pede(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain").putExtra(Intent.EXTRA_TITLE, nome), SALVAR);
            return;
        }
        final android.net.Uri uri = Report.salva(this, nome, "text/plain", l.arquivo());
        if (uri == null) { Ui.aviso(this, "Não deu certo", "Não consegui salvar a lista."); return; }
        new android.app.AlertDialog.Builder(this).setTitle("Lista salva").setMessage("Está em Downloads, com o nome:\n" + nome
            + "\n\nPara usar em outro celular, mande o arquivo e, lá, toque nele ou use Abrir lista.")
            .setNegativeButton("Fechar", null)
            .setPositiveButton("Mandar", new android.content.DialogInterface.OnClickListener() { public void onClick(android.content.DialogInterface d, int w) {
                Intent s = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                s.setClipData(android.content.ClipData.newRawUri(null, uri));
                startActivity(Intent.createChooser(s, "Mandar a lista"));
            }}).show();
    }

    @Override protected void onActivityResult(int qual, int r, Intent d) {
        if (r != RESULT_OK || d == null || d.getData() == null) return;
        if (qual == ABRIR) startActivity(new Intent(this, ListaActivity.class).setData(d.getData())
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        else if (qual == SALVAR) try (java.io.OutputStream o = getContentResolver().openOutputStream(d.getData())) {
            o.write(Lista.doCelular(this).arquivo());
            Ui.aviso(this, "Lista salva", "Para usar em outro celular, mande o arquivo e abra lá com Abrir lista.");
        } catch (Exception e) {
            Diag.get().line("Não consegui salvar a lista: " + e);
            Ui.aviso(this, "Não deu certo", "Não consegui salvar a lista.");
        }
    }

    // ---- envio ----

    private void pedeSenha() {
        for (Mensagem m : envio) if (m.problema() != null) {
            Ui.aviso(this, "Falta corrigir", "\"" + m.titulo() + "\": " + m.problema());
            return;
        }
        boolean horario = false, sempre = false, mostra = false;
        for (Mensagem m : envio) { horario |= m.temHorario; sempre |= !m.temHorario; mostra |= m.hora; }
        final boolean comHora = horario || mostra;
        final int vao = marcadas();

        LinearLayout box = Ui.coluna(this);
        box.setPadding(Ui.dp(this, 24), Ui.dp(this, 12), Ui.dp(this, 24), 0);
        box.addView(Ui.texto(this, "Isto SUBSTITUI o conteúdo do painel \"" + painel.nome + "\" por "
            + (vao == 0 ? "só a hora" : (vao == 1 ? "1 mensagem" : vao + " mensagens")
                + (mostra ? " e a hora" : "")) + ".\n\n"
            + (vao == lista.size() ? "" : "As desmarcadas (" + (lista.size() - vao) + ") não vão: saem do painel e continuam no celular.\n\n")
            + (painel.automatico() ? "" : "Confira se o Wi-Fi do celular está na rede "
                + (painel.rede.isEmpty() ? "deste painel" : painel.rede) + ".\n\n")
            + (painel.copiado ? "" : "É o primeiro envio para este painel: antes, o app guarda uma cópia do que está nele.\n\n")
            + (comHora ? "A hora da placa será acertada junto, pelo relógio deste celular.\n\n" : "")
            + (comHora && !sempre ? "Todas têm horário: fora deles o painel pode ficar apagado.\n\n" : "")
            + (grande ? "Este envio é maior do que os já testados. Se der errado, o painel pode ficar vazio.\n\n" : ""), 15));
        final EditText senha = Ui.senha(this);
        box.addView(senha);
        Ui.pergunta(this, "Enviar para " + painel.nome, box, null, "Enviar agora", new Runnable() { public void run() {
            String s = senha.getText().toString();
            if (s.isEmpty()) Ui.aviso(MensagensActivity.this, "Falta a senha", "Digite a senha do controlador para enviar.");
            else copiaEnvia(s, comHora);
        }});
    }

    /** No primeiro envio a um painel, guarda antes uma cópia do que está nele; sem cópia, não envia. */
    private void copiaEnvia(final String senha, final boolean comHora) {
        if (painel.copiado) { envia(senha, comHora); return; }
        final ProgressDialog e = Ui.espera(this, "Guardando uma cópia do painel...");
        Backup.run(this, painel.nome, new Backup.Callback() {
            public void onResult(final boolean ok, final String r) {
                runOnUiThread(new Runnable() { public void run() {
                    if (!ok) { Ui.fim(MensagensActivity.this, e, "Não deu certo", r + "\n\nNada foi enviado."); return; }
                    painel.copiado = true;
                    painel.grava(MensagensActivity.this);
                    e.dismiss();
                    envia(senha, comHora);
                }});
            }
        });
    }

    private void envia(final String senha, final boolean comHora) {
        final ProgressDialog prog = Ui.espera(this, "Enviando...");
        StringBuilder q = new StringBuilder();
        for (Mensagem m : envio) q.append(q.length() > 0 ? " | " : "").append(m.hora ? "hora, lado " + (m.outroLado ? 2 : 1) : m.quando());
        Diag.get().line("---- Usuário tocou em 'Enviar' (" + envio.size() + "): " + q + " ----");
        Restaurar.enviar(this, senha, Mensagem.paraPlaca(envio), new Restaurar.Callback() {
            public void onResult(final boolean ok, final String resumo) {
                if (!ok || !comHora) { Ui.fim(MensagensActivity.this, prog, ok ? "Mensagens enviadas" : "Não deu certo", resumo); return; }
                Control.clock(MensagensActivity.this, senha, new Control.Callback() {
                    public void onResult(boolean certo, String r) {
                        Ui.fim(MensagensActivity.this, prog, certo ? "Mensagens enviadas" : "Falta acertar a hora",
                            certo ? resumo + "\n\nA hora da placa foi acertada."
                                  : "As mensagens foram gravadas, mas a hora da placa não foi acertada.\n\n" + r
                                    + "\n\nUse Acertar a hora em Relógio e agenda.");
                    }
                });
            }
        });
    }

    private void poe(LinearLayout l, String nome, Runnable r) {
        Button b = Ui.botao(this, nome, Ui.COMUM, r);
        b.setTextSize(14);
        l.addView(b, Ui.parte(this, l.getChildCount() == 0 ? 0 : 8));
    }
}
