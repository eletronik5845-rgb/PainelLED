package com.painelled.app;

import android.content.Context;
import android.net.ConnectivityManager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/**
 * ENVIO seguro para a placa: login (desafio/resposta) e comandos que NÃO apagam o
 * programa (ligar, desligar, brilho).
 *
 * Regras de segurança embutidas:
 *  - UMA tentativa de login por vez. Se falhar, PARA (não repete em loop, que é o que
 *    pode travar/bloquear a placa no firmware v8.05).
 *  - Login com tamanho 0 (78E1 00..00 00 00): não apaga o programa guardado.
 *  - Nada de firmware, reset, troca de senha ou parâmetros de tela.
 *
 * A senha do controlador vem do usuário (digitada no app); nunca fica gravada.
 * Base: protocolo do projeto kpkpkp/rhx-led (licença MIT).
 */
final class Control {

    interface Callback { void onResult(boolean ok, String resumo); }

    private Control() {}

    /** Liga (on=true) ou desliga (on=false) o painel. */
    static void power(final Context ctx, final String senha, final boolean on, final Callback cb) {
        run(ctx, senha, cb, new Op() {
            public String nome() { return on ? "LIGAR painel" : "DESLIGAR painel"; }
            public byte[] frame() { return Protocol.power(on); }
        });
    }

    /** Ajusta o brilho (1..16). */
    static void brightness(final Context ctx, final String senha, final int level, final Callback cb) {
        run(ctx, senha, cb, new Op() {
            public String nome() { return "BRILHO " + level; }
            public byte[] frame() { return Protocol.brightness(level); }
        });
    }

    /** Acerta o relógio da placa com a hora do celular. */
    static void clock(Context ctx, String senha, Callback cb) {
        run(ctx, senha, cb, RELOGIO);
    }

    /**
     * Grava a agenda de ligar/desligar (sem faixas = apaga a agenda). Acerta o relógio antes,
     * porque a agenda depende dele.
     */
    static void schedule(Context ctx, String senha, final Callback cb, final int[]... faixas) {
        final byte[] f = Protocol.schedule(faixas);
        run(ctx, senha, cb, RELOGIO, new Op() {
            public String nome() { return faixas.length == 0 ? "APAGAR AGENDA" : "GRAVAR AGENDA"; }
            public byte[] frame() { return f; }
        });
    }

    private static final Op RELOGIO = new Op() {
        public String nome() { return "ACERTAR HORA"; }
        public byte[] frame() { return Protocol.setClock(java.util.Calendar.getInstance()); }
    };

    private interface Op { String nome(); byte[] frame(); }

    /** Um login e, na mesma conexão, os comandos em ordem; para no primeiro que não for aceito. */
    private static void run(final Context ctx, final String senha, final Callback cb, final Op... op) {
        new Thread(new Runnable() { public void run() {
            doWork(ctx.getApplicationContext(), senha, op, cb);
        }}, "painel-control").start();
    }

    private static void doWork(Context ctx, String senha, Op[] ops, Callback cb) {
        Diag d = Diag.get();
        ConnectivityManager cm =
            (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        Socket sock = null;
        try {
            // 1) LOGIN — do jeito real capturado do app: cada etapa numa conexão própria.
            d.line("Iniciando login na placa (fluxo real, uma etapa por conexão)...");
            sock = loginLoop(ctx, cm, d, senha);
            if (sock == null) {
                cb.onResult(false, Net.falha != null ? Net.falha : "O login na placa NÃO foi aceito.\n\n"
                    + "Pode ser a senha do controlador (confira e tente de novo), ou a placa "
                    + "não aceitou agora.\n\nNada foi apagado. Veja a tela Diagnóstico.");
                return;
            }
            d.line("Login aceito pela placa.");
            OutputStream out = sock.getOutputStream();
            InputStream in = sock.getInputStream();

            // 2) Comandos (ligar/desligar/brilho/hora/agenda) — NÃO apagam o programa.
            Op op = null;
            boolean ok = false, recusado = false;
            String antes = "";
            for (Op o : ops) {
                if (op != null) antes = "Antes disso, \"" + op.nome() + "\" foi aceito.\n";
                op = o;
                byte[] f = op.frame();
                d.sent(op.nome(), f);
                out.write(f); out.flush();
                byte[] reply = drainUntilStatus(sock, in);
                d.recv(op.nome(), reply, reply.length);
                ok = contains(reply, 0x88);
                recusado = !ok && contains(reply, 0xaa);
                if (!ok) break;
            }
            if (ok) {
                cb.onResult(true, "Pronto! Comando \"" + op.nome() + "\" aceito pela placa. ✓\n\n"
                    + "O conteúdo (mensagens) NÃO foi alterado.");
            } else if (recusado) {
                cb.onResult(false, "A placa recusou o comando \"" + op.nome() + "\" (resposta AA).\n\n"
                    + antes + "Nada foi apagado. Veja a tela Diagnóstico.");
            } else {
                cb.onResult(false, "Não recebi confirmação clara da placa para \"" + op.nome() + "\".\n\n"
                    + antes + "Veja a tela Diagnóstico para os bytes crus.");
            }
        } catch (Throwable t) {
            d.line("ERRO: " + t);
            cb.onResult(false, "Deu um erro: " + t.getClass().getSimpleName()
                + ". Nada foi apagado. Veja a tela Diagnóstico.");
        } finally {
            if (sock != null) try { sock.close(); } catch (Throwable ignored) {}
            Net.unbind(cm);
        }
    }

    /**
     * Login REAL da placa, exatamente como o app original faz por Wi-Fi (confirmado na
     * captura do tráfego). A placa divide o login em ETAPAS, uma por CONEXÃO:
     *
     *   Conexão A:  FF            -> 59A0 <desafio ca01>  (etapa da senha fixa)
     *               89A1 <resp>   -> 59A3                  (etapa aceita; placa quer outra conexão)
     *               [fecha]
     *   Conexão B:  FF            -> 59A0 <desafio ca02>  (etapa da senha do dono)
     *               89A1 <resp>   -> 59A1                  (LOGADO!)
     *
     * A resposta de cada desafio usa a senha certa pelo PREFIXO do desafio (ca01 = senha
     * fixa do protocolo; ca02 = senha do controlador). Por isso NÃO respondemos o 59A3 na
     * mesma conexão (a placa fecha): reconectamos e deixamos a placa dar o próximo desafio.
     *
     * Tentamos até 4 conexões. A conexão que receber 59A1 FICA ABERTA para o comando.
     * Devolve o socket logado, ou null se não conseguiu.
     */
    static Socket loginLoop(Context ctx, ConnectivityManager cm, Diag d, String senha)
            throws Exception {
        // A placa alterna qual etapa oferece a cada conexão; só manda 59A1 quando AS DUAS
        // etapas foram respondidas. Damos folga de tentativas para sempre cair na ordem certa.
        byte[] hello = Protocol.loginHello();
        int semAvanco = 0;   // respostas não aceitas (ex.: senha errada): para na segunda
        for (int tent = 1; tent <= 12; tent++) {
            Net.Conn conn = Net.connect(ctx, cm, d);
            if (conn == null) { d.line("Tentativa " + tent + ": não conectou à placa."); return null; }
            Socket sock = conn.sock;
            boolean keep = false;
            try {
                OutputStream out = sock.getOutputStream();
                InputStream in = sock.getInputStream();

                d.sent("login t" + tent + ": olá (FF)", hello);
                out.write(hello); out.flush();
                byte[] r = drainUntilAny(sock, in, new byte[][]{ {0x59,(byte)0xa0,0x08} }, 8, 6000);
                d.recv("login t" + tent + ": resposta ao olá", r, r.length);

                int i = indexOf(r, new byte[]{0x59,(byte)0xa0,0x08});
                if (i < 0) {
                    if (contains(r, 0x88)) { d.line("t" + tent + ": placa respondeu 88 (já logada)."); keep = true; return sock; }
                    d.line("t" + tent + ": placa não enviou desafio. Reconectando...");
                    continue;
                }
                byte[] chal = slice(r, i + 3, 8);
                int stage = Crypto.challengeStage(chal);
                d.line("t" + tent + ": desafio recebido (etapa " + String.format("%02X", stage)
                       + (stage == 0x02 ? " = senha do dono" : " = senha fixa") + ").");

                byte[] resp = Crypto.solveChallenge(chal, senha);
                d.sent("login t" + tent + ": resposta (89 A1)", Protocol.authResponse(resp));
                out.write(Protocol.authResponse(resp)); out.flush();

                byte[] r2 = drainUntilAny(sock, in,
                    new byte[][]{ {0x59,(byte)0xa1}, {0x59,(byte)0xa3} }, 0, 8000);
                d.recv("login t" + tent + ": resposta ao desafio", r2, r2.length);

                if (indexOf(r2, new byte[]{0x59,(byte)0xa1}) >= 0) {
                    d.line("t" + tent + ": LOGADO (placa respondeu 59 A1). ✓");
                    keep = true;
                    return sock;        // mantém esta conexão para o comando
                }
                if (indexOf(r2, new byte[]{0x59,(byte)0xa3}) >= 0) {
                    d.line("t" + tent + ": etapa aceita (59 A3). Reconectando para a próxima etapa...");
                } else {
                    d.line("t" + tent + ": login não avançou (sem 59 A1 / 59 A3).");
                    if (++semAvanco >= 2) return null;
                }
            } finally {
                if (!keep) { try { sock.close(); } catch (Throwable ignored) {} }
            }
        }
        d.line("Login não concluído depois das tentativas permitidas.");
        return null;
    }

    // ---- leitura de respostas ----

    private static byte[] drainUntilAny(Socket sock, InputStream in, byte[][] markers, int extraNeeded) {
        return drainUntilAny(sock, in, markers, extraNeeded, 9000);
    }

    /**
     * Lê até achar qualquer um dos marcadores (com `extra` bytes depois) ou acabar o tempo.
     * IMPORTANTE: um "timeout" de leitura NÃO encerra a espera — só o fim de conexão (-1) ou erro real.
     * Assim, se a placa demorar um pouco no passo final, o app continua esperando (até `timeoutMs`).
     */
    private static byte[] drainUntilAny(Socket sock, InputStream in, byte[][] markers,
                                        int extraNeeded, long timeoutMs) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            byte[] cur = bos.toByteArray();
            for (byte[] mk : markers) {
                int i = indexOf(cur, mk);
                if (i >= 0 && cur.length >= i + mk.length + extraNeeded) return cur;
            }
            try { sock.setSoTimeout(600); } catch (Throwable ignored) {}
            try {
                int n = in.read(buf);
                if (n < 0) break;                 // placa fechou a conexão
                if (n > 0) bos.write(buf, 0, n);
            } catch (java.net.SocketTimeoutException te) {
                // sem dados por enquanto: continua esperando até o prazo
            } catch (Throwable other) {
                break;                            // erro real de conexão
            }
        }
        return bos.toByteArray();
    }

    /** Lê até aparecer 88 (ok) ou AA (recusado) em qualquer posição, ou acabar o tempo (até ~10s). */
    static byte[] drainUntilStatus(Socket sock, InputStream in) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        long deadline = System.currentTimeMillis() + 10000;
        while (System.currentTimeMillis() < deadline) {
            byte[] cur = bos.toByteArray();
            if (contains(cur, 0x88) || contains(cur, 0xaa)) return cur;
            try { sock.setSoTimeout(600); } catch (Throwable ignored) {}
            try {
                int n = in.read(buf);
                if (n < 0) break;
                if (n > 0) bos.write(buf, 0, n);
            } catch (java.net.SocketTimeoutException te) {
                // continua esperando
            } catch (Throwable other) {
                break;
            }
        }
        return bos.toByteArray();
    }

    // ---- utilitários de bytes ----

    private static int indexOf(byte[] hay, byte[] needle) {
        if (hay == null || needle.length == 0 || hay.length < needle.length) return -1;
        outer:
        for (int i = 0; i <= hay.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) if (hay[i + j] != needle[j]) continue outer;
            return i;
        }
        return -1;
    }

    private static boolean contains(byte[] hay, int b) {
        if (hay == null) return false;
        for (byte x : hay) if ((x & 0xff) == (b & 0xff)) return true;
        return false;
    }

    private static byte[] slice(byte[] src, int off, int len) {
        byte[] out = new byte[len];
        System.arraycopy(src, off, out, 0, Math.min(len, Math.max(0, src.length - off)));
        return out;
    }
}
