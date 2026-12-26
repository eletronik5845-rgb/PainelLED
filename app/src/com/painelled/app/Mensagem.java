package com.painelled.app;

import android.content.Context;
import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Uma mensagem da lista, com aparência e horário. A lista fica guardada só no celular. */
final class Mensagem {
    static final String[] DIAS = {"Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"};
    static final int TODOS = 0x7f;

    String texto = "", cor = "#ff0000";
    int altura = FaixaTexto.MAIOR, posicao = FaixaTexto.CENTRO, efeito = Programa.ROLAR_ESQUERDA;
    int velocidade = 5, fonte = 0;
    boolean envia = true;              // marcada para ir no envio; desmarcada fica só no celular
    boolean hora = false;              // é a hora do painel (tela própria), não um texto da lista
    boolean outroLado = true;          // hora: colunas 224-319, a ponta que esta placa mostra (provado)
    boolean temHorario = false;
    int ini = 8 * 60, fim = 18 * 60;   // minutos desde a meia-noite; fim 0 = até a meia-noite
    boolean segundo = false;           // segundo horário nos mesmos dias (a tarde, por exemplo)
    int ini2 = 13 * 60 + 30, fim2 = 18 * 60;
    int dias = TODOS;                  // bit 0 = segunda ... bit 6 = domingo

    FaixaTexto desenha() {
        int c = Color.parseColor(cor);
        if (hora) return FaixaTexto.hora(c, altura, posicao, fonte, outroLado);
        String t = texto.trim();
        return t.isEmpty() ? null : FaixaTexto.criar(t, c, altura, posicao,
            efeito == Programa.ROLAR_ESQUERDA, fonte);
    }

    /** O que está errado nesta mensagem, ou null se ela pode ser enviada. */
    String problema() {
        FaixaTexto d = desenha();
        if (d == null) return "Escreva o texto da mensagem.";
        if (!d.cabe) return "Parado ou piscando, o texto precisa caber inteiro na largura do painel. "
            + "Encurte o texto ou escolha Rolar.";
        if (temHorario && dias == 0) return "Marque pelo menos um dia da semana.";
        if (temHorario && ini == fim && ini != 0) return "O início e o fim estão iguais.";
        if (temHorario && segundo && ini2 == fim2) return "No segundo horário, o início e o fim estão iguais.";
        if (temHorario && segundo && Programa.Horario.misturam(ini, fim, ini2, fim2))
            return "Os dois horários se misturam. O segundo precisa começar depois que o primeiro termina.";
        return null;
    }

    /** Vira mensagens da placa: ela só aceita um horário em cada, então vai uma cópia por período. */
    void junta(List<Programa.Msg> saida) {
        FaixaTexto f = desenha();
        if (!temHorario) { saida.add(msg(f, null)); return; }
        List<Programa.Horario> l = Programa.Horario.periodo(dias, ini, fim);
        if (segundo) l.addAll(Programa.Horario.periodo(dias, ini2, fim2));
        for (Programa.Horario h : l) saida.add(msg(f, h));
    }

    /** Liga o segundo horário. Se o primeiro atravessa o almoço, divide em manhã e tarde. */
    void abreSegundo() {
        segundo = true;
        int ate = fim == 0 ? 1440 : fim;
        if (ini < 12 * 60 && ate > 13 * 60 + 30) { ini2 = 13 * 60 + 30; fim2 = fim; fim = 12 * 60; }
        else { ini2 = (fim + 90) % 1440; fim2 = ini2 < 18 * 60 ? 18 * 60 : (ini2 + 60) % 1440; }
    }

    private Programa.Msg msg(FaixaTexto f, Programa.Horario h) {
        return new Programa.Msg(titulo(), cor.toLowerCase(Locale.US), velocidade,
            f.relogio == null ? f.faixa : null, f.relogio, efeito, h);
    }

    /** O nome nas listas e na ficha guardada na placa. */
    String titulo() { return hora ? "[hora]" : texto.trim(); }

    static List<Programa.Msg> paraPlaca(List<Mensagem> l) {
        List<Programa.Msg> s = new ArrayList<>();
        for (Mensagem m : l) m.junta(s);
        return s;
    }

    String quando() {
        if (!temHorario) return "Sempre";
        String d;
        if (dias == TODOS) d = "Todos os dias";
        else if (dias == 0x1f) d = "Segunda a sexta";
        else if (dias == 0x60) d = "Sábado e domingo";
        else {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 7; i++) if ((dias >> i & 1) != 0) b.append(b.length() > 0 ? ", " : "").append(DIAS[i]);
            d = b.toString();
        }
        return d + ", " + das(ini, fim) + (segundo ? " e " + das(ini2, fim2) : "");
    }

    private static String das(int ini, int fim) {
        return "das " + hhmm(ini) + " às " + hhmm(fim) + (fim != 0 && fim < ini ? " do dia seguinte" : "");
    }

    static String hhmm(int m) { return String.format(Locale.US, "%02d:%02d", m / 60, m % 60); }

    // ---- guardar no celular ----

    JSONObject json() {
        try {
            return new JSONObject().put("texto", texto).put("cor", cor).put("altura", altura)
                .put("posicao", posicao).put("efeito", efeito).put("vel", velocidade).put("fonte", fonte)
                .put("envia", envia).put("hora", hora).put("outroLado", outroLado).put("temHorario", temHorario).put("ini", ini).put("fim", fim).put("dias", dias)
                .put("segundo", segundo).put("ini2", ini2).put("fim2", fim2);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    static Mensagem de(JSONObject o) {
        Mensagem m = new Mensagem();
        m.texto = o.optString("texto", m.texto); m.cor = o.optString("cor", m.cor);
        m.altura = o.optInt("altura", m.altura); m.posicao = o.optInt("posicao", m.posicao);
        m.efeito = o.optInt("efeito", m.efeito); m.velocidade = o.optInt("vel", m.velocidade);
        m.fonte = o.optInt("fonte", 0); m.hora = o.optBoolean("hora", false);
        m.envia = o.optBoolean("envia", true);
        m.outroLado = o.optBoolean("outroLado", m.outroLado);
        m.temHorario = o.optBoolean("temHorario", false);
        m.ini = o.optInt("ini", m.ini); m.fim = o.optInt("fim", m.fim); m.dias = o.optInt("dias", m.dias);
        m.segundo = o.optBoolean("segundo", false);
        m.ini2 = o.optInt("ini2", m.ini2); m.fim2 = o.optInt("fim2", m.fim2);
        return m;
    }

    static List<Mensagem> le(Context c) {
        List<Mensagem> l = new ArrayList<>();
        boolean antiga = false;
        try {
            JSONArray a = new JSONArray(Painel.prefs(c, "mensagens").getString("lista", "[]"));
            for (int i = 0; i < a.length(); i++) l.add(de(a.getJSONObject(i)));
        } catch (Exception e) { Diag.get().line("Lista de mensagens ilegível: " + e); }
        // até a v0.7 a hora era uma opção da mensagem: o texto fica na lista e a hora vai para a tela dela
        for (java.util.Iterator<Mensagem> it = l.iterator(); it.hasNext(); ) {
            Mensagem m = it.next();
            if (!m.hora) continue;
            antiga = true;
            if (m.texto.trim().isEmpty()) {
                it.remove();
                m.efeito = Programa.PARADO; m.temHorario = false;
                gravaHora(c, m, true);
            } else m.hora = false;
        }
        if (antiga) grava(c, l);
        return l;
    }

    /** Mensagens que o painel de testes tinha antes do app e que não estão na lista (rolando, sem horário). */
    static List<Mensagem> originaisQueFaltam(Context c, List<Mensagem> lista) {
        List<Mensagem> l = new ArrayList<>();
        try {
            for (String[] o : Restaurar.originais(c)) {
                boolean tem = false;
                for (Mensagem m : lista) tem |= m.titulo().equals(o[0]);
                if (tem) continue;
                Mensagem m = new Mensagem();
                m.texto = o[0]; m.cor = o[1]; m.velocidade = Integer.parseInt(o[2]);
                l.add(m);
            }
        } catch (Exception e) { Diag.get().line("Mensagens originais ilegíveis: " + e); }
        return l;
    }

    // ---- a hora do painel ----

    static boolean horaLigada(Context c) { return Painel.prefs(c, "mensagens").getBoolean("horaLigada", false); }

    static Mensagem leHora(Context c) {
        Mensagem m = new Mensagem();
        try {
            String s = Painel.prefs(c, "mensagens").getString("hora", null);
            if (s != null) m = de(new JSONObject(s));
        } catch (Exception e) { Diag.get().line("Configuração da hora ilegível: " + e); }
        m.hora = true; m.texto = ""; m.efeito = Programa.PARADO; m.temHorario = false;
        return m;
    }

    static void gravaHora(Context c, Mensagem m, boolean ligada) {
        Painel.prefs(c, "mensagens").edit().putString("hora", m.json().toString())
            .putBoolean("horaLigada", ligada).apply();
    }

    /** O que vai para o painel: as marcadas da lista e, se estiver ligada, a hora no fim. */
    static List<Mensagem> doPainel(Context c, List<Mensagem> lista) {
        List<Mensagem> l = new ArrayList<>();
        for (Mensagem m : lista) if (m.envia) l.add(m);
        if (horaLigada(c)) l.add(leHora(c));
        return l;
    }

    static void grava(Context c, List<Mensagem> l) {
        JSONArray a = new JSONArray();
        for (Mensagem m : l) a.put(m.json());
        Painel.prefs(c, "mensagens").edit().putString("lista", a.toString()).apply();
    }
}
