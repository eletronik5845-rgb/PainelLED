package com.painelled.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * A lista de mensagens num arquivo, para guardar ou passar a outro celular: mensagens e hora do
 * painel. Não leva senha nem rede Wi-Fi. O arquivo vem de fora, então tudo é conferido ao abrir.
 */
final class Lista {
    static final int VERSAO = 1, MAIOR_ARQUIVO = 512 * 1024;
    private static final int MAX_MENSAGENS = 200, MAX_TEXTO = 2000;

    /** Problema explicado em português, pronto para mostrar. */
    static final class Recusa extends Exception { Recusa(String m) { super(m); } }

    String painel = "";
    final List<Mensagem> mensagens = new ArrayList<>();
    Mensagem hora;
    boolean horaLigada;

    static Lista doCelular(Context c) {
        Lista l = new Lista();
        l.painel = Painel.atual(c).nome;
        l.mensagens.addAll(Mensagem.le(c));
        l.hora = Mensagem.leHora(c);
        l.horaLigada = Mensagem.horaLigada(c);
        return l;
    }

    boolean vazia() { return mensagens.isEmpty() && !horaLigada; }

    static String nomeArquivo() {
        return "PainelLED lista " + new SimpleDateFormat("yyyy-MM-dd HH'h'mm", Locale.US).format(new Date()) + ".txt";
    }

    byte[] arquivo() {
        try {
            JSONArray a = new JSONArray();
            for (Mensagem m : mensagens) a.put(m.json());
            return new JSONObject().put("app", "PainelLED").put("tipo", "lista").put("versao", VERSAO)
                .put("painel", painel).put("mensagens", a).put("hora", hora.json()).put("horaLigada", horaLigada)
                .toString(1).getBytes(StandardCharsets.UTF_8);
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    static Lista abre(byte[] b) throws Recusa {
        JSONObject o;
        try {
            String s = new String(b, StandardCharsets.UTF_8);
            o = new JSONObject(s.startsWith("\uFEFF") ? s.substring(1) : s);
        } catch (JSONException e) { throw new Recusa("Este arquivo não é uma lista do PainelLED, ou está incompleto."); }
        if (!"PainelLED".equals(o.optString("app")) || !"lista".equals(o.optString("tipo")))
            throw new Recusa("Este arquivo não é uma lista do PainelLED.");
        if (o.optInt("versao") > VERSAO)
            throw new Recusa("Esta lista foi salva por uma versão mais nova do app. Atualize o app neste celular.");
        try {
            Lista l = new Lista();
            l.painel = o.optString("painel");
            JSONArray a = o.getJSONArray("mensagens");
            if (a.length() > MAX_MENSAGENS) throw new JSONException("mensagens demais");
            for (int i = 0; i < a.length(); i++) {
                Mensagem m = Mensagem.de(a.getJSONObject(i));
                if (m.hora) throw new JSONException("hora no meio da lista");
                confere(m);
                l.mensagens.add(m);
            }
            l.hora = Mensagem.de(o.getJSONObject("hora"));
            confere(l.hora);
            l.horaLigada = o.getBoolean("horaLigada");
            return l;
        } catch (JSONException e) {
            Diag.get().line("Lista recusada: " + e.getMessage());
            throw new Recusa("O arquivo da lista está danificado. Salve a lista de novo no outro celular.");
        }
    }

    private static void confere(Mensagem m) throws JSONException {
        boolean ok = m.texto.length() <= MAX_TEXTO && m.cor.matches("#[0-9a-fA-F]{6}")
            && entre(m.altura, FaixaTexto.MENOR, FaixaTexto.MAIOR)
            && entre(m.posicao, FaixaTexto.CENTRO, FaixaTexto.EMBAIXO)
            && (m.efeito == Programa.PISCAR || m.efeito == Programa.PARADO || m.efeito == Programa.ROLAR_ESQUERDA)
            && entre(m.velocidade, 1, 8) && entre(m.fonte, 0, Fontes.NOMES.length - 1)
            && entre(m.dias, 0, Mensagem.TODOS)
            && entre(m.ini, 0, 1439) && entre(m.fim, 0, 1439) && entre(m.ini2, 0, 1439) && entre(m.fim2, 0, 1439);
        if (!ok) throw new JSONException("valor fora do esperado em \"" + m.titulo() + "\"");
    }

    private static boolean entre(int v, int de, int ate) { return v >= de && v <= ate; }

    /** Fica no lugar da lista do painel atual, com a hora. */
    void troca(Context c) {
        Mensagem.grava(c, mensagens);
        Mensagem.gravaHora(c, hora, horaLigada);
    }

    /** As deste arquivo que ainda não estão, iguaizinhas, na lista do painel atual. */
    List<Mensagem> novas(Context c) {
        List<String> tem = new ArrayList<>();
        for (Mensagem m : Mensagem.le(c)) tem.add(m.json().toString());
        List<Mensagem> l = new ArrayList<>();
        for (Mensagem m : mensagens) if (!tem.contains(m.json().toString())) l.add(m);
        return l;
    }
}
