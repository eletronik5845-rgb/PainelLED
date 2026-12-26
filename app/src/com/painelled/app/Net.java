package com.painelled.app;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.DhcpInfo;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.LinkedHashSet;

/**
 * Conexão Wi-Fi com a placa (TCP, porta em Protocol.PORT) e LEITURA segura.
 * Não envia login, não grava e não apaga nada.
 */
final class Net {

    interface Callback { void onResult(boolean ok, String resumo); }

    private Net() {}

    static void connectAndRead(final Context ctx, final Callback cb) {
        new Thread(new Runnable() { public void run() { doWork(ctx.getApplicationContext(), cb); } },
                   "painel-net").start();
    }

    /** Resultado de uma conexão: o socket aberto e o endereço usado. */
    static final class Conn {
        final Socket sock; final String host;
        Conn(Socket s, String h) { sock = s; host = h; }
    }

    /** Por que a última conexão não saiu, em palavras para o usuário; null se saiu. */
    static volatile String falha;
    static volatile boolean naFrente;
    private static boolean usando;                       // há uma conversa com a placa em andamento
    private static Network pedida;                       // rede do painel que o app abriu sozinho
    private static String pedidaNome;
    private static ConnectivityManager.NetworkCallback pedido;

    /**
     * Entra na rede do painel escolhido, fixa o processo nela e conecta por TCP.
     * Devolve a conexão aberta, ou null (com o motivo em `falha`). NÃO envia nada.
     * Quem chamar deve fechar o socket e, no fim, desfazer tudo com unbind(cm).
     */
    static Conn connect(Context ctx, ConnectivityManager cm, Diag d) {
        Painel p = Painel.atual(ctx);
        synchronized (Net.class) { usando = true; }
        falha = null;
        Network wifi;
        if (p.automatico()) {
            wifi = redeDoPainel(cm, d, p.rede);
            if (wifi == null) {
                falha = "Não consegui entrar na rede do painel \"" + p.nome + "\" (" + p.rede + ").\n\n"
                    + "Confira se a placa está ligada e perto. Quando o Android perguntar, toque em CONECTAR.\n\n"
                    + "Se continuar assim, abra PAINÉIS, toque em Editar, desmarque \"Entrar na rede sozinho\" "
                    + "e conecte pelas configurações de Wi-Fi.";
                return null;
            }
        } else {
            solta(cm);
            String vista = redeAtual(ctx);
            if (!p.rede.isEmpty() && (vista == null || vista.startsWith("<"))) {      // "<unknown ssid>"
                d.line("Parei: o Android não deixou conferir em que rede o celular está.");
                falha = "Não consegui conferir se o celular está na rede do painel \"" + p.nome + "\", então parei. "
                    + "Todos os painéis têm o mesmo endereço, e sem conferir eu poderia mexer no painel errado.\n\n"
                    + "Conecte o celular na rede " + p.rede + ", deixe a localização ligada e, em Editar painel, "
                    + "toque em \"Procurar painéis por perto\" para dar a permissão.";
                return null;
            }
            if (vista != null && !p.rede.isEmpty() && !vista.equals(p.rede)) {
                d.line("Parei: o celular está em outra rede (" + vista + "), o painel usa " + p.rede + ".");
                falha = "O celular está na rede " + vista + ", mas o painel \"" + p.nome + "\" usa a rede "
                    + p.rede + ".\n\nTroque o Wi-Fi do celular ou escolha o painel certo.";
                return null;
            }
            wifi = findWifi(cm, d);
        }
        if (wifi != null) {
            boolean bound = false;
            try { bound = cm.bindProcessToNetwork(wifi); } catch (Throwable t) { bound = false; }
            d.line(bound ? "Fixei a rede Wi-Fi escolhida para falar com a placa."
                         : "Aviso: não consegui fixar a rede Wi-Fi; vou tentar mesmo assim.");
        } else {
            d.line("Aviso: nenhuma rede Wi-Fi ativa encontrada.");
        }

        // Descobre o endereço da placa.
        LinkedHashSet<String> hosts = new LinkedHashSet<>();
        String gw = gatewayOf(cm, wifi);
        if (gw != null) { hosts.add(gw); d.line("Endereço provável da placa (gateway dessa rede): " + gw); }
        String gw2 = p.automatico() ? null : gatewayIp(ctx);
        if (gw2 != null) { hosts.add(gw2); }
        hosts.add("192.168.47.1");
        hosts.add("192.168.4.1");

        for (String h : hosts) {
            d.line("Tentando conectar em " + h + ":" + Protocol.PORT + " ...");
            try {
                Socket s = (wifi != null) ? wifi.getSocketFactory().createSocket() : new Socket();
                s.connect(new InetSocketAddress(h, Protocol.PORT), 5000);
                s.setTcpNoDelay(true);
                d.line("CONECTADO em " + h + ":" + Protocol.PORT);
                return new Conn(s, h);
            } catch (Throwable t) {
                d.line("Falhou em " + h + ": " + t.getClass().getSimpleName()
                       + (t.getMessage() != null ? " (" + t.getMessage() + ")" : ""));
            }
        }
        falha = p.automatico()
            ? "Entrei na rede do painel, mas a placa não respondeu. Desligue e ligue a placa e tente de novo."
            : "Não consegui falar com a placa.\n\nConfira se ela está ligada e se o Wi-Fi do celular está na rede "
                + (p.rede.isEmpty() ? "do painel (o nome costuma começar com RHX8)." : p.rede + ".");
        return null;
    }

    /** Pede ao Android a rede com este nome exato, sem mudar as configurações do celular. */
    @android.annotation.TargetApi(29)
    private static Network redeDoPainel(final ConnectivityManager cm, final Diag d, final String nome) {
        synchronized (Net.class) { if (pedida != null && nome.equals(pedidaNome)) return pedida; }
        solta(cm);
        d.line("Pedindo ao Android a rede " + nome + " ...");
        final java.util.concurrent.CountDownLatch pronto = new java.util.concurrent.CountDownLatch(1);
        ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) {
                synchronized (Net.class) { if (pedido == this) { pedida = n; pedidaNome = nome; } }
                pronto.countDown();
            }
            @Override public void onUnavailable() { pronto.countDown(); }
            @Override public void onLost(Network n) {
                synchronized (Net.class) { if (n.equals(pedida)) pedida = null; }
                d.line("A rede do painel caiu.");
            }
        };
        try {
            synchronized (Net.class) { pedido = cb; }
            cm.requestNetwork(new android.net.NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(new android.net.wifi.WifiNetworkSpecifier.Builder().setSsid(nome).build())
                .build(), cb, 60000);
            pronto.await(65, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Throwable t) { d.line("O Android não aceitou o pedido da rede: " + t); }
        synchronized (Net.class) {
            if (pedida != null) { d.line("Entrei na rede " + nome + "."); return pedida; }
        }
        d.line("Não entrei na rede " + nome + ".");
        solta(cm);
        return null;
    }

    /** Larga a rede que o app abriu; o celular volta sozinho à rede normal dele. */
    static void solta(ConnectivityManager cm) {
        ConnectivityManager.NetworkCallback cb;
        synchronized (Net.class) { cb = pedido; pedido = null; pedida = null; pedidaNome = null; }
        if (cb != null) try { cm.unregisterNetworkCallback(cb); } catch (Throwable ignored) {}
    }

    static void soltaSeLivre(ConnectivityManager cm) {
        synchronized (Net.class) { if (usando) return; }
        solta(cm);
    }

    /** Nome da rede em uso, se o Android deixar saber (só com a permissão de localização). */
    private static String redeAtual(Context ctx) {
        try {
            String s = ((WifiManager) ctx.getSystemService(Context.WIFI_SERVICE)).getConnectionInfo().getSSID();
            return s != null && s.length() > 2 && s.startsWith("\"") ? s.substring(1, s.length() - 1) : null;
        } catch (Throwable t) { return null; }
    }

    /** Fim de uma operação: desfaz a ligação do app com a rede. */
    static void unbind(ConnectivityManager cm) {
        if (cm == null) return;
        try { cm.bindProcessToNetwork(null); } catch (Throwable ignored) {}
        synchronized (Net.class) { usando = false; }
        if (!naFrente) soltaSeLivre(cm);
    }

    private static void doWork(Context ctx, Callback cb) {
        Diag d = Diag.get();
        ConnectivityManager cm =
            (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        try {
            Conn conn = connect(ctx, cm, d);
            if (conn == null) {
                cb.onResult(false, falha);
                return;
            }
            Socket sock = conn.sock;

            // 4) Sequência de LEITURA (segura).
            ArrayList<byte[]> replies = new ArrayList<>();
            try {
                OutputStream out = sock.getOutputStream();
                InputStream in = sock.getInputStream();

                send(d, sock, out, in, replies, "abrir leitura (0E 01)", Protocol.openSession());
                send(d, sock, out, in, replies, "versão (83)",           Protocol.version());
                send(d, sock, out, in, replies, "configuração (82)",     Protocol.config());
                send(d, sock, out, in, replies, "funções (AC 05)",       Protocol.functions());
                send(d, sock, out, in, replies, "descrição (AC 01 @0D)", Protocol.readMemory(0x0d, 4));
                byte[] progPtr =
                send(d, sock, out, in, replies, "ponteiro do programa (AC 01 @21)", Protocol.readMemory(0x21, 4));

                // Se deu para achar o ponteiro do programa, lê um pedaço do cabeçalho.
                Integer ptr = parsePointer(progPtr, 0x21);
                if (ptr != null && ptr > 0 && ptr < 0x200000) {
                    d.line("Ponteiro do programa = 0x" + Integer.toHexString(ptr)
                           + "; lendo 48 bytes do cabeçalho.");
                    send(d, sock, out, in, replies, "cabeçalho do programa", Protocol.readMemory(ptr, 48));
                }

                send(d, sock, out, in, replies, "fechar leitura (0E 02)", Protocol.closeSession());
            } finally {
                try { sock.close(); } catch (Throwable ignored) {}
            }

            if (replies.isEmpty()) { cb.onResult(false, "Conectei, mas a placa não respondeu. Tente de novo."); return; }
            cb.onResult(true, "O painel respondeu. Nada foi alterado nele.");

        } catch (Throwable t) {
            d.line("ERRO: " + t);
            cb.onResult(false, "Deu um erro: " + t.getClass().getSimpleName()
                + ". Veja a tela Diagnóstico.");
        } finally {
            unbind(cm);
        }
    }

    /** Envia um comando e lê o que a placa responder (até ~900ms de silêncio). Devolve a resposta. */
    private static byte[] send(Diag d, Socket sock, OutputStream out, InputStream in,
                               ArrayList<byte[]> replies, String nome, byte[] cmd) throws Exception {
        d.sent(nome, cmd);
        out.write(cmd); out.flush();
        byte[] reply = drain(sock, in);
        d.recv(nome, reply, reply.length);
        if (reply.length > 0) replies.add(reply);
        return reply;
    }

    /**
     * Espera a resposta: até ~1,8s pela PRIMEIRA chegada (a placa é lenta),
     * depois fecha rápido (~0,5s de silêncio) quando a resposta terminar.
     */
    private static byte[] drain(Socket sock, InputStream in) {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        boolean got = false;
        try {
            while (true) {
                try { sock.setSoTimeout(got ? 500 : 1800); } catch (Throwable ignored) {}
                int n = in.read(buf);
                if (n < 0) break;
                if (n > 0) { bos.write(buf, 0, n); got = true; }
            }
        } catch (Throwable ignored) { /* timeout = fim da resposta */ }
        return bos.toByteArray();
    }

    /** Extrai um u32 (big-endian) do campo de dados de uma resposta de leitura, se possível. */
    private static Integer parsePointer(byte[] reply, int addr) {
        // Resposta de leitura começa com A5 00 5A <addr:4> <len:4> <dados...>
        if (reply == null || reply.length < 15) return null;
        if ((reply[0] & 0xff) != 0xA5 || (reply[1] & 0xff) != 0x00 || (reply[2] & 0xff) != 0x5A) return null;
        int data = 11;
        if (reply.length < data + 4) return null;
        return ((reply[data] & 0xff) << 24) | ((reply[data+1] & 0xff) << 16)
             | ((reply[data+2] & 0xff) << 8) | (reply[data+3] & 0xff);
    }

    /**
     * Escolhe a rede Wi-Fi para falar com a placa. A placa não tem internet, então
     * preferimos a rede Wi-Fi SEM internet validada (é a dela). Se houver só uma Wi-Fi,
     * usamos ela mesmo. Registra no Diagnóstico o que encontrou.
     */
    private static Network findWifi(ConnectivityManager cm, Diag d) {
        if (cm == null) return null;
        Network comInternet = null, semInternet = null, qualquer = null;
        try {
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc == null || !nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue;
                boolean validada = nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                String gw = gatewayOf(cm, n);
                if (d != null) d.line("Rede Wi-Fi vista: " + (validada ? "com internet" : "SEM internet")
                        + (gw != null ? ", gateway " + gw : ""));
                qualquer = n;
                if (validada) comInternet = n; else semInternet = n;
            }
        } catch (Throwable ignored) {}
        Network escolhida = (semInternet != null) ? semInternet
                           : (qualquer != null ? qualquer : comInternet);
        if (d != null && escolhida != null) {
            d.line("Rede escolhida para a placa: "
                    + (escolhida == semInternet ? "a SEM internet (provável placa)." : "a única Wi-Fi ativa."));
        }
        return escolhida;
    }

    /** Gateway (roteador/placa) da rede indicada, via rota padrão. */
    private static String gatewayOf(ConnectivityManager cm, Network n) {
        if (cm == null || n == null) return null;
        try {
            android.net.LinkProperties lp = cm.getLinkProperties(n);
            if (lp == null) return null;
            for (android.net.RouteInfo r : lp.getRoutes()) {
                if (r.isDefaultRoute() && r.getGateway() != null) {
                    String a = r.getGateway().getHostAddress();
                    if (a != null && a.indexOf(':') < 0) return a; // só IPv4
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String gatewayIp(Context ctx) {
        try {
            WifiManager wm = (WifiManager)
                ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            DhcpInfo dhcp = wm.getDhcpInfo();
            int g = dhcp.gateway;
            if (g == 0) return null;
            return (g & 0xff) + "." + ((g >> 8) & 0xff) + "." + ((g >> 16) & 0xff) + "." + ((g >> 24) & 0xff);
        } catch (Throwable t) { return null; }
    }
}
