package com.painelled.app;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * Registro de Diagnóstico: guarda tudo que acontece (conexão, comandos, respostas, erros)
 * em memória, para a tela Diagnóstico mostrar e para "Compartilhar relatório".
 * Nunca registra senhas (a v0.2 nem usa senha).
 */
final class Diag {
    private static final Diag INSTANCE = new Diag();
    static Diag get() { return INSTANCE; }

    interface Listener { void onLog(); }

    private final StringBuilder log = new StringBuilder();
    private final SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private final ArrayList<Listener> listeners = new ArrayList<>();

    private Diag() {
        log.append("=== Relatório PainelLED v").append(BuildInfo.VERSION).append(" ===\n");
        log.append("Início: ")
           .append(new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(new Date()))
           .append("\n");
    }

    synchronized void line(String s) {
        log.append(fmt.format(new Date())).append("  ").append(s).append('\n');
        try { android.util.Log.i("PainelLED", s); } catch (Throwable ignored) {}
        notifyListeners();
    }

    /** Linha de comando enviado, com os bytes em hexadecimal. */
    synchronized void sent(String what, byte[] bytes) {
        line("ENVIADO " + what + "  ->  " + Protocol.hex(bytes));
    }

    /** Linha de resposta recebida, com os bytes em hexadecimal. */
    synchronized void recv(String what, byte[] bytes, int len) {
        if (len <= 0) { line("RESPOSTA " + what + "  ->  (nada)"); return; }
        line("RESPOSTA " + what + "  ->  " + Protocol.hex(bytes, 0, len));
    }

    synchronized String text() { return log.toString(); }

    synchronized void clear() {
        log.setLength(0);
        log.append("=== Relatório PainelLED v").append(BuildInfo.VERSION).append(" (limpo) ===\n");
        notifyListeners();
    }

    synchronized void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    synchronized void removeListener(Listener l) { listeners.remove(l); }

    private void notifyListeners() {
        for (Listener l : listeners) {
            try { l.onLog(); } catch (Throwable ignored) {}
        }
    }
}
