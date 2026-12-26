package com.painelled.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;

/** Mostra uma lista vinda de arquivo (escolhido no app ou tocado no WhatsApp) e só guarda se a pessoa confirmar. */
public class ListaActivity extends Activity {
    private LinearLayout root;
    private Lista nova;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.titulo(this, "Abrir lista");
        root = Ui.pagina(this);
        final TextView lendo = Ui.texto(this, "Lendo o arquivo...", 16);
        root.addView(lendo);
        final Uri uri = getIntent().getData();
        new Thread(new Runnable() { public void run() {
            Lista l = null;
            String erro = null;
            try { l = Lista.abre(le(uri)); }
            catch (Lista.Recusa e) { erro = e.getMessage(); }
            catch (Throwable e) {
                Diag.get().line("Não consegui ler a lista: " + e);
                erro = "Não consegui ler o arquivo. Se ele estiver no Drive ou no WhatsApp, baixe primeiro e tente de novo.";
            }
            final Lista lida = l;
            final String problema = erro;
            runOnUiThread(new Runnable() { public void run() {
                if (isFinishing()) return;
                root.removeAllViews();
                nova = lida;
                if (problema != null) recusa(problema); else mostra();
            }});
        }}).start();
    }

    private byte[] le(Uri uri) throws Exception {
        if (uri == null || !"content".equals(uri.getScheme())) throw new Lista.Recusa("Não recebi nenhum arquivo.");
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) {
                o.write(buf, 0, n);
                if (o.size() > Lista.MAIOR_ARQUIVO) throw new Lista.Recusa("Este arquivo não é uma lista do PainelLED.");
            }
            return o.toByteArray();
        }
    }

    private void recusa(String m) {
        root.addView(Ui.texto(this, m + "\n\nNada foi mudado.", 16));
        root.addView(Ui.botao(this, "Voltar", Ui.COMUM, new Runnable() { public void run() { finish(); } }), Ui.lp(this, 16));
    }

    private void mostra() {
        final String aqui = Painel.atual(this).nome;
        final Lista atual = Lista.doCelular(this);
        root.addView(Ui.secao(this, conta(nova.mensagens.size()) + (nova.horaLigada ? " e a hora no painel" : "")));
        if (!nova.painel.isEmpty()) root.addView(Ui.dica(this, "Salva do painel \"" + nova.painel + "\""));
        LinearLayout c = Ui.cartao(this);
        for (Mensagem m : nova.mensagens) {
            c.addView(Ui.texto(this, m.titulo().isEmpty() ? "(sem texto)" : m.titulo(), 16), Ui.lp(this, c.getChildCount() == 0 ? 0 : 10));
            c.addView(Ui.dica(this, m.quando() + (m.envia ? "" : " · desmarcada")));
        }
        if (!nova.mensagens.isEmpty()) root.addView(c, Ui.lp(this, 12));

        if (atual.vazia()) {
            root.addView(Ui.botao(this, "Usar esta lista", Ui.PRINCIPAL, new Runnable() { public void run() { troca(atual); } }), Ui.lp(this, 16));
        } else {
            final List<Mensagem> faltam = nova.novas(this);
            root.addView(Ui.texto(this, "Neste celular, \"" + aqui + "\" já tem " + conta(atual.mensagens.size()) + ".", 16), Ui.lp(this, 16));
            root.addView(Ui.botao(this, "Trocar pela lista do arquivo", Ui.PRINCIPAL, new Runnable() { public void run() {
                Ui.pergunta(ListaActivity.this, "Trocar a lista?", null, "A lista de \"" + aqui + "\" neste celular ("
                    + conta(atual.mensagens.size()) + ") sai e entra a do arquivo.\n\nAntes, o app guarda uma cópia da atual em Downloads.",
                    "Trocar", new Runnable() { public void run() { troca(atual); } });
            }}), Ui.lp(this, 12));
            if (!faltam.isEmpty()) root.addView(Ui.botao(this, "Juntar com as que já tenho (+" + faltam.size() + ")", Ui.COMUM, new Runnable() { public void run() {
                List<Mensagem> l = Mensagem.le(ListaActivity.this);
                l.addAll(faltam);
                Mensagem.grava(ListaActivity.this, l);
                pronto();
            }}), Ui.lp(this, 8));
        }
        root.addView(Ui.botao(this, "Cancelar", Ui.COMUM, new Runnable() { public void run() { finish(); } }), Ui.lp(this, 8));
        root.addView(Ui.dica(this, "Vai para o painel \"" + aqui + "\" do app. O painel de LED só muda quando você tocar em Enviar."), Ui.lp(this, 12));
    }

    private static String conta(int n) { return n == 0 ? "nenhuma mensagem" : n == 1 ? "1 mensagem" : n + " mensagens"; }

    private void troca(Lista atual) {
        if (!atual.vazia() && Report.saveBytesToDownloads(this, "Antes da troca - " + Lista.nomeArquivo(), "text/plain", atual.arquivo()) == null) {
            Ui.aviso(this, "Não troquei", "Não consegui guardar a cópia da lista atual. Nada foi mudado.");
            return;
        }
        nova.troca(this);
        pronto();
    }

    /** Recomeça as telas: uma edição aberta por trás apontaria para a lista antiga. */
    private void pronto() {
        Diag.get().line("Lista aberta de arquivo: " + nova.mensagens.size() + " mensagens.");
        Toast.makeText(this, "Lista guardada neste celular.", Toast.LENGTH_LONG).show();
        startActivities(new Intent[] {
            new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK),
            new Intent(this, MensagensActivity.class)});
        finish();
    }
}
