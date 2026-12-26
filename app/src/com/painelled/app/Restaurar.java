package com.painelled.app;

import android.content.Context;
import android.net.ConnectivityManager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/**
 * RESTAURAR o painel de testes: reenvia, byte a byte, o último envio completo que a
 * placa já aceitou (gravado do tráfego do próprio painel). Nada é montado
 * nem recalculado aqui.
 *
 * ENVIAR mensagens usa o mesmo caminho; molde.bin é um envio de exemplo, usado para conferir
 * o tipo da placa e calcular o espaço. restauracao.bin fica na pasta particular/ e não é publicado.
 *
 * Os dois arquivos têm 16 bytes de cabeçalho + N bytes de imagem
 * (os 4 últimos são uma soma) + 8 bytes + 4 bytes de soma final.
 */
final class Restaurar {

    interface Callback { void onResult(boolean ok, String resumo); }

    private static final int CAB = 16;
    private static final int BLOCO = 1024;
    /** Onde o bloco de configuração (resposta do comando 82) aparece dentro da imagem. */
    private static final int CONFIG_NA_IMAGEM = 0x2b;

    private Restaurar() {}

    static void run(final Context ctx, final String senha, final Callback cb) {
        new Thread(new Runnable() { public void run() {
            fazer(ctx.getApplicationContext(), senha, null, cb);
        }}, "painel-restaurar").start();
    }

    /** Envia mensagens novas (substituem as que estão na placa). */
    static void enviar(final Context ctx, final String senha,
                       final java.util.List<Programa.Msg> msgs, final Callback cb) {
        new Thread(new Runnable() { public void run() {
            fazer(ctx.getApplicationContext(), senha, msgs, cb);
        }}, "painel-enviar").start();
    }

    /** Bytes que estas mensagens ocupam no envio (para comparar com Programa.MAX_N). */
    static int tamanho(Context ctx, java.util.List<Programa.Msg> msgs) throws Exception {
        byte[] c = carregar(ctx, "molde.bin");
        byte[] molde = java.util.Arrays.copyOfRange(c, CAB, c.length - 12);
        return Programa.semLimite(molde, msgs, Programa.dataHoraAgora()).length - CAB - 12;
    }

    /** As mensagens da cópia original: {texto, cor, velocidade} de cada uma. */
    static java.util.List<String[]> originais(Context ctx) throws Exception {
        byte[] c = carregar(ctx, "restauracao.bin");
        String ficha = Programa.abrir(java.util.Arrays.copyOfRange(c, CAB, c.length - 12)).json;
        org.json.JSONArray a = new org.json.JSONObject(ficha).getJSONObject("Screen").getJSONArray("Program");
        java.util.List<String[]> l = new java.util.ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            String[] p = a.getJSONObject(i).getJSONArray("Rect").getJSONObject(0).getJSONArray("Info")
                .getJSONObject(0).getString("para").split(java.util.regex.Pattern.quote(Programa.SEP), -1);
            l.add(new String[] {p[1].trim(), p[5], p[3]});
        }
        return l;
    }

    /** msgs == null: restaura a cópia; senão monta e envia as mensagens. */
    private static void fazer(Context ctx, String senha, java.util.List<Programa.Msg> msgs, Callback cb) {
        final String nome = msgs == null ? "Restaurar" : "Mensagem";
        Diag d = Diag.get();
        ConnectivityManager cm =
            (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        Socket sock = null;
        boolean comecou = false;   // true depois do cabeçalho (a placa já apagou a área)
        try {
            byte[] copia = carregar(ctx, msgs == null ? "restauracao.bin" : "molde.bin"), envio = copia;
            d.line("Restaurar: cópia conferida (" + envio.length + " bytes, somas corretas).");

            // 1) É o mesmo tipo de painel? (só leitura)
            String motivo = conferirPainel(ctx, cm, d, copia, msgs == null);
            if (motivo != null) {
                d.line("Restaurar: parei antes de enviar. " + motivo);
                cb.onResult(false, motivo + "\n\nNada foi enviado.");
                return;
            }

            if (msgs != null) {
                byte[] molde = Backup.readImageForUpload(ctx, cm, d);
                if (molde == null) {
                    cb.onResult(false, "Não consegui ler o conteúdo atual da placa. Nada foi enviado.");
                    return;
                }
                try {
                    envio = Programa.montar(molde, msgs, Programa.dataHoraAgora());
                } catch (Programa.TextoLongo t) {
                    cb.onResult(false, "As mensagens passam do espaço da placa. Encurte um texto ou apague uma mensagem.\n\nNada foi enviado.");
                    return;
                } catch (Exception t) {
                    d.line("Mensagem: parei antes de enviar. " + t.getMessage());
                    cb.onResult(false, "O conteúdo que está na placa não tem o formato que o app conhece, então parei.\n\n"
                        + "Nada foi enviado. Os detalhes estão no Diagnóstico.");
                    return;
                }
            }
            int n = envio.length - CAB - 12;

            // 2) Login
            sock = Control.loginLoop(ctx, cm, d, senha);
            if (sock == null) {
                cb.onResult(false, Net.falha != null ? Net.falha + "\n\nNada foi enviado." : "O login na placa não foi aceito, então nada foi enviado.\n\n"
                    + "Confira a senha. Se ela estiver certa, espere um minuto antes de tentar de novo.");
                return;
            }
            sock.setTcpNoDelay(true);
            OutputStream out = sock.getOutputStream();
            InputStream in = sock.getInputStream();

            // 3) Cabeçalho, e só continua se a placa responder E1 ("pode mandar")
            byte[] cab = new byte[CAB];
            System.arraycopy(envio, 0, cab, 0, CAB);
            d.sent(nome + ": cabeçalho (tam=" + n + ")", cab);
            comecou = true;
            out.write(cab); out.flush();
            byte[] r = esperar(sock, in, 0xE1, 12000);
            d.recv(nome + ": resposta ao cabeçalho", r, r.length);
            if (!contem(r, 0xE1)) {
                cb.onResult(false, "A placa não autorizou o envio (não respondeu E1), então parei.\n\n"
                    + "Olhe se o painel mudou e não repita o envio: "
                    + "os detalhes estão no Diagnóstico.");
                return;
            }

            // 4) Conteúdo, em blocos de 1024 como no envio original
            for (int p = CAB; p < envio.length; p += BLOCO) {
                out.write(envio, p, Math.min(BLOCO, envio.length - p));
                out.flush();
            }
            d.line(nome + ": enviados " + (envio.length - CAB) + " bytes. Esperando a confirmação (88)...");
            r = esperar(sock, in, 0x88, 20000);
            d.recv(nome + ": resposta final", r, r.length);
            boolean ok = contem(r, 0x88);
            try { sock.close(); } catch (Throwable ignored) {}
            sock = null;

            if (!ok) {
                cb.onResult(false, "Enviei tudo, mas a placa não confirmou.\n\n"
                    + "Olhe o painel antes de repetir o envio. Os detalhes estão no Diagnóstico.");
                return;
            }

            // 5) Conferência (só leitura), depois de a placa recarregar
            Thread.sleep(6000);
            byte[] lido = Backup.readImageForUpload(ctx, cm, d);
            int dif = -1;
            if (lido != null && lido.length == n) {
                dif = 0;
                for (int i = 0; i < n; i++) if (lido[i] != envio[CAB + i]) dif++;
            }
            d.line(dif < 0 ? nome + ": não consegui reler para conferir."
                           : nome + ": conferência feita, " + dif + " bytes diferentes de " + n + ".");
            cb.onResult(true, "A placa confirmou o recebimento.\n\n"
                + (dif == 0 ? "Reli a memória dela e está igual ao que foi enviado.\n\n"
                   : dif > 0 ? "Reli a memória dela e " + dif + " de " + n + " bytes estão diferentes do que foi enviado.\n\n"
                   : "Não consegui reler a memória para conferir.\n\n")
                + (msgs == null ? "Olhe o painel: as mensagens originais devem ter voltado."
                                : "Olhe o painel: devem aparecer as mensagens que valem agora."));
        } catch (Throwable t) {
            d.line("ERRO (" + nome + "): " + t);
            cb.onResult(false, "Deu um erro: " + t.getClass().getSimpleName() + ".\n\n"
                + (comecou ? "O envio tinha começado. Olhe o painel antes de repetir. Os detalhes estão no Diagnóstico."
                           : "Nada foi enviado."));
        } finally {
            if (sock != null) try { sock.close(); } catch (Throwable ignored) {}
            Net.unbind(cm);
        }
    }

    /** Lê a cópia embutida no app e confere tamanho e somas. */
    private static byte[] carregar(Context ctx, String nome) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (InputStream is = ctx.getAssets().open(nome)) {
            byte[] b = new byte[4096]; int k;
            while ((k = is.read(b)) > 0) bos.write(b, 0, k);
        }
        byte[] e = bos.toByteArray();
        int n = ((e[14] & 0xff) << 8) | (e[15] & 0xff);
        if (e.length != CAB + n + 12
            || soma(e, CAB, n - 4) != u32(e, CAB + n - 4)
            || soma(e, CAB, n + 8) != u32(e, CAB + n + 8)) {
            throw new Exception("cópia embutida com defeito");
        }
        return e;
    }

    /** Compara tipo da placa e tamanho da tela com a cópia. Devolve null se bater. */
    private static String conferirPainel(Context ctx, ConnectivityManager cm, Diag d, byte[] envio, boolean restaurar)
            throws Exception {
        Net.Conn c = Net.connect(ctx, cm, d);
        if (c == null) return Net.falha;
        try {
            OutputStream out = c.sock.getOutputStream();
            InputStream in = c.sock.getInputStream();
            out.write(Protocol.openSession()); out.flush();
            ler(c.sock, in, 8, 4000);
            out.write(Protocol.config()); out.flush();
            byte[] cfg = ler(c.sock, in, 64, 6000);
            d.recv("Restaurar: configuração da placa", cfg, cfg.length);
            out.write(Protocol.closeSession()); out.flush();
            ler(c.sock, in, 8, 2000);
            if (cfg.length < 9) return "A placa não informou a configuração dela.";
            for (int i = 0; i < 9; i++) {
                if (cfg[i] != envio[CAB + CONFIG_NA_IMAGEM + i])
                    return restaurar
                        ? "Este painel tem configuração diferente da cópia. Ele não parece ser o painel de testes."
                        : "Este painel tem tamanho ou configuração diferente do painel para o qual este app foi feito (RHX8-Q2C, 96 x 16). "
                            + "Por enquanto o app só sabe montar mensagens para painéis iguais a ele.";
            }
            return null;
        } finally {
            try { c.sock.close(); } catch (Throwable ignored) {}
        }
    }

    /** Lê até juntar `quantos` bytes ou acabar o tempo. */
    private static byte[] ler(Socket s, InputStream in, int quantos, long ms) throws Exception {
        return ler(s, in, quantos, -1, ms);
    }

    /** Lê até aparecer o byte `alvo` ou acabar o tempo. */
    private static byte[] esperar(Socket s, InputStream in, int alvo, long ms) throws Exception {
        return ler(s, in, Integer.MAX_VALUE, alvo, ms);
    }

    private static byte[] ler(Socket s, InputStream in, int quantos, int alvo, long ms) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] b = new byte[2048];
        long fim = System.currentTimeMillis() + ms;
        s.setSoTimeout(500);
        while (System.currentTimeMillis() < fim && bos.size() < quantos) {
            if (alvo >= 0 && contem(bos.toByteArray(), alvo)) break;
            try {
                int k = in.read(b);
                if (k < 0) break;
                bos.write(b, 0, k);
            } catch (java.net.SocketTimeoutException te) { /* continua esperando */ }
        }
        return bos.toByteArray();
    }

    private static boolean contem(byte[] a, int v) {
        for (byte x : a) if ((x & 0xff) == v) return true;
        return false;
    }
    private static int soma(byte[] a, int off, int len) {
        int s = 0;
        for (int i = off; i < off + len; i++) s += a[i] & 0xff;
        return s;
    }
    private static int u32(byte[] b, int o) {
        return ((b[o] & 0xff) << 24) | ((b[o+1] & 0xff) << 16) | ((b[o+2] & 0xff) << 8) | (b[o+3] & 0xff);
    }
}
