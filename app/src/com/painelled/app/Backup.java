package com.painelled.app;

import android.content.Context;
import android.net.ConnectivityManager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/**
 * BACKUP (cópia de segurança) do conteúdo atual da placa.
 *
 * TUDO AQUI É SOMENTE LEITURA: abre a sessão de leitura, lê a imagem do
 * programa da memória e fecha. NÃO faz login, NÃO grava e NÃO apaga nada.
 *
 * Cumpre a regra do dono: "Antes do primeiro envio, salve uma cópia do
 * conteúdo atual da placa." O arquivo .bin fica em Download e pode ser
 * guardado para, se um dia precisar, devolver o conteúdo à placa.
 *
 * Formato do arquivo salvo (igual ao que o protocolo espera de volta):
 *   4 bytes de prefixo 00 00 00 FF  +  imagem lida da memória (a partir do endereço 4).
 * Dentro da imagem, o tamanho total está em offset 0x11 (u32 big-endian) e
 * vale (tamanho_do_arquivo - 4).
 */
final class Backup {

    interface Callback { void onResult(boolean ok, String resumo); }

    private Backup() {}

    private static final int HEAD_LEN   = 0x76;       // cabeçalho que contém o tamanho total
    private static final int MAX_TOTAL  = 1024 * 1024;// trava de segurança: no máx. 1 MB

    /** `painel` entra no nome do arquivo. */
    static void run(final Context ctx, final String painel, final Callback cb) {
        new Thread(new Runnable() { public void run() {
            doBackup(ctx.getApplicationContext(), painel, cb);
        } }, "painel-backup").start();
    }

    private static void doBackup(Context ctx, String painel, Callback cb) {
        Diag d = Diag.get();
        ConnectivityManager cm =
            (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        try {
            Net.Conn conn = Net.connect(ctx, cm, d);
            if (conn == null) {
                cb.onResult(false, Net.falha);
                return;
            }

            Socket sock = conn.sock;
            byte[] image;
            try {
                OutputStream out = sock.getOutputStream();
                InputStream in = sock.getInputStream();

                d.line("Backup: abrindo leitura (nada será apagado).");
                writeCmd(d, out, "abrir leitura (0E 01)", Protocol.openSession());
                drainQuiet(sock, in);  // engole o ack de abertura

                // 1) Lê o cabeçalho (endereço 0, 0x76 bytes) para descobrir o tamanho total.
                byte[] head = readRegion(d, sock, out, in, 0, HEAD_LEN);
                if (head == null || head.length < 0x15) {
                    throw new Exception("não consegui ler o cabeçalho da placa");
                }
                int total = u32(head, 0x11);
                d.line("Backup: tamanho total informado pela placa = " + total + " bytes.");
                if (total < HEAD_LEN || total > MAX_TOTAL) {
                    throw new Exception("tamanho total fora do esperado (" + total + ")");
                }

                // 2) Lê a imagem inteira de UMA vez a partir do endereço 4 (é assim que o
                //    protocolo faz; a placa fecha a conexão se pedirmos em vários pedaços).
                //    O arquivo recebe o prefixo 00 00 00 FF que o protocolo espera de volta.
                byte[] body = readRegion(d, sock, out, in, 4, total);
                if (body == null || body.length < total) {
                    throw new Exception("li só " + (body == null ? 0 : body.length)
                        + " de " + total + " bytes");
                }

                d.line("Backup: fechando leitura (0E 02).");
                writeCmd(d, out, "fechar leitura (0E 02)", Protocol.closeSession());
                drainQuiet(sock, in);

                // 3) Monta a imagem final: prefixo 00 00 00 FF + corpo.
                ByteArrayOutputStream full = new ByteArrayOutputStream();
                full.write(new byte[]{0x00, 0x00, 0x00, (byte)0xFF});
                full.write(body);
                image = full.toByteArray();
            } finally {
                try { sock.close(); } catch (Throwable ignored) {}
            }

            // 4) Salva em Download com data/hora no nome.
            String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss")
                    .format(new java.util.Date());
            String name = "backup-" + painel.replaceAll("[^\\p{L}\\p{N}]+", "-") + "-" + stamp + ".bin";
            String where = Report.saveBytesToDownloads(ctx, name,
                    "application/octet-stream", image);

            if (where == null) {
                cb.onResult(false, "Li o conteúdo da placa (" + image.length
                    + " bytes), mas não consegui salvar o arquivo. Veja o Diagnóstico.");
                return;
            }

            d.line("Backup salvo: " + where + " (" + image.length + " bytes).");
            cb.onResult(true,
                "Backup feito!\n\n"
                + "Salvei uma cópia do conteúdo atual da placa (" + image.length + " bytes) em:\n"
                + where + "\n\n"
                + "Guarde esse arquivo. Nada foi alterado na placa — foi só leitura.");

        } catch (Throwable t) {
            d.line("ERRO no backup: " + t);
            cb.onResult(false, "Não consegui concluir o backup: "
                + t.getClass().getSimpleName()
                + (t.getMessage() != null ? " (" + t.getMessage() + ")" : "")
                + ".\nVeja a tela Diagnóstico.");
        } finally {
            Net.unbind(cm);
        }
    }

    /**
     * Lê UMA região da memória: envia AC 01 <addr> <len> e espera a resposta de
     * leitura (A5 00 5A <addr:4> <len:4> <dados> <sum32>). Pula acks intercalados
     * (A5 00 A5 00 ...). Devolve só os <dados> (len bytes), ou null se falhar.
     * Lê a resposta inteira, mesmo que venha em vários pacotes.
     */
    /**
     * Lê a imagem ATUAL da placa já no formato que o envio (78 E1) espera de volta.
     *
     * TUDO SOMENTE LEITURA: abre a sessão, lê o cabeçalho (p/ o tamanho total N) e a
     * imagem, fecha. NÃO faz login, NÃO grava. Devolve EXATAMENTE os N bytes que o
     * app original manda no envio: são os bytes da memória a partir do endereço 2
     * (os 2 primeiros vêm do cabeçalho; o resto é lido a partir do endereço 4).
     *
     * Devolve a imagem (N bytes) ou null se não conseguir ler.
     */
    static byte[] readImageForUpload(Context ctx, ConnectivityManager cm, Diag d) {
        Net.Conn conn = Net.connect(ctx, cm, d);
        if (conn == null) { d.line("Envio: não conectei à placa para ler o conteúdo atual."); return null; }
        Socket sock = conn.sock;
        try {
            OutputStream out = sock.getOutputStream();
            InputStream in = sock.getInputStream();

            d.line("Envio: lendo o conteúdo atual da placa (só leitura).");
            writeCmd(d, out, "abrir leitura (0E 01)", Protocol.openSession());
            drainQuiet(sock, in);

            byte[] head = readRegion(d, sock, out, in, 0, HEAD_LEN);
            if (head == null || head.length < 0x15) { d.line("Envio: não li o cabeçalho."); return null; }
            int total = u32(head, 0x11);                       // N = tamanho da imagem (a partir do addr 2)
            if (total < HEAD_LEN || total > MAX_TOTAL) { d.line("Envio: tamanho total estranho (" + total + ")."); return null; }
            d.line("Envio: tamanho total da imagem = " + total + " bytes.");

            byte[] body = readRegion(d, sock, out, in, 4, total);   // memória a partir do addr 4
            if (body == null) { d.line("Envio: não li o corpo da imagem."); return null; }

            writeCmd(d, out, "fechar leitura (0E 02)", Protocol.closeSession());
            drainQuiet(sock, in);

            // imagem = head[2..3] (memória addr 2 e 3) + corpo (addr 4...), cortada em N bytes.
            byte[] img = new byte[total];
            img[0] = head[2];
            img[1] = head[3];
            int copy = Math.min(body.length, total - 2);
            System.arraycopy(body, 0, img, 2, copy);
            if (copy < total - 2) { d.line("Envio: corpo veio curto (" + body.length + " de " + (total - 2) + ")."); return null; }
            return img;
        } catch (Throwable t) {
            d.line("Envio: erro ao ler imagem atual: " + t);
            return null;
        } finally {
            try { sock.close(); } catch (Throwable ignored) {}
        }
    }

    private static byte[] readRegion(Diag d, Socket sock, OutputStream out, InputStream in,
                                     int addr, int len) throws Exception {
        writeCmd(d, out, "ler memória @0x" + Integer.toHexString(addr) + " (" + len + "B)",
                 Protocol.readMemory(addr, len));

        ByteArrayOutputStream acc = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        boolean got = false;
        // Dá tempo proporcional ao tamanho (placa é lenta): base 6s + 1ms por byte.
        long deadline = System.currentTimeMillis() + 6000 + len;

        while (System.currentTimeMillis() < deadline) {
            try { sock.setSoTimeout(got ? 1500 : 3000); } catch (Throwable ignored) {}
            int n;
            try { n = in.read(buf); }
            catch (java.net.SocketTimeoutException te) {
                if (got) break; else continue;
            }
            if (n < 0) break;
            if (n > 0) { acc.write(buf, 0, n); got = true; }

            byte[] data = extractRead(acc.toByteArray(), addr, len);
            if (data != null) {
                d.recv("dados @0x" + Integer.toHexString(addr), data, Math.min(data.length, 64));
                d.line("Backup: recebidos " + data.length + " bytes de dados.");
                return data;
            }
        }
        // Última tentativa de extrair o que chegou.
        return extractRead(acc.toByteArray(), addr, len);
    }

    /**
     * Procura no buffer uma resposta de leitura (A5 00 5A) cujo endereço bata com
     * o pedido e que já tenha os `want` bytes de dados completos. Devolve os dados.
     */
    private static byte[] extractRead(byte[] s, int wantAddr, int want) {
        int i = 0;
        while (i + 11 <= s.length) {
            if ((s[i] & 0xff) == 0xA5 && (s[i+1] & 0xff) == 0x00 && (s[i+2] & 0xff) == 0x5A) {
                int rAddr = u32(s, i + 3);
                int rLen  = u32(s, i + 7);
                // dados completos disponíveis?
                if (rLen >= 0 && rLen <= want + 16 && i + 11 + rLen <= s.length) {
                    if (rAddr == wantAddr || rLen == want) {
                        byte[] data = new byte[rLen];
                        System.arraycopy(s, i + 11, data, 0, rLen);
                        return data;
                    }
                }
                i += 3;  // continua procurando (pode ser um ack A5 00 A5...)
            } else {
                i++;
            }
        }
        return null;
    }

    /** Envia um comando e registra no Diagnóstico. */
    private static void writeCmd(Diag d, OutputStream out, String nome, byte[] cmd) throws Exception {
        d.sent(nome, cmd);
        out.write(cmd); out.flush();
    }

    /** Lê e descarta o que chegar logo após um comando (acks), sem travar muito. */
    private static void drainQuiet(Socket sock, InputStream in) {
        byte[] buf = new byte[1024];
        try {
            sock.setSoTimeout(800);
            int n = in.read(buf);
            // mais um respiro curto para engolir pipelining
            if (n > 0) { sock.setSoTimeout(300); try { in.read(buf); } catch (Throwable ignored) {} }
        } catch (Throwable ignored) {}
    }

    private static int u32(byte[] b, int off) {
        return ((b[off] & 0xff) << 24) | ((b[off+1] & 0xff) << 16)
             | ((b[off+2] & 0xff) << 8) | (b[off+3] & 0xff);
    }
}
