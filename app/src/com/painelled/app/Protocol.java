package com.painelled.app;

/**
 * Monta os "envelopes" de comando da placa RHX8 (mesmo formato por Bluetooth ou Wi-Fi).
 *
 * Formato (host -> placa):  AA 55 AA 55 00 00 <cmd> <corpo...> [04]
 *
 * Esta classe SÓ monta comandos de LEITURA e de abrir/fechar sessão de leitura.
 * Nada aqui apaga, grava ou faz login. (Base: protocolo do projeto kpkpkp/rhx-led, licença MIT.)
 */
final class Protocol {
    static final int PORT = 25622;              // porta TCP da placa no modo AP (confirmada no firmware Q2C, ao lado de 192.168.47.1)
    private static final byte[] MAGIC = {(byte)0xAA, 0x55, (byte)0xAA, 0x55};

    private Protocol() {}

    /** Monta AA55AA55 0000 <cmd> <corpo> 04 */
    static byte[] frame(int cmd, byte[] body) {
        int n = MAGIC.length + 2 + 1 + (body == null ? 0 : body.length) + 1;
        byte[] out = new byte[n];
        int i = 0;
        for (byte b : MAGIC) out[i++] = b;
        out[i++] = 0x00; out[i++] = 0x00;
        out[i++] = (byte) cmd;
        if (body != null) for (byte b : body) out[i++] = b;
        out[i++] = 0x04;
        return out;
    }

    static byte[] frame(int cmd) { return frame(cmd, null); }

    // ---- comandos de leitura / sessão (seguros, sem login, não apagam) ----

    static byte[] openSession()  { return frame(0x0e, new byte[]{0x01}); } // abre leitura
    static byte[] closeSession() { return frame(0x0e, new byte[]{0x02}); } // fecha leitura

    static byte[] version()      { return frame(0x83); }                   // versão
    static byte[] config()       { return frame(0x82); }                   // configuração
    static byte[] functions()    { return frame(0xac, new byte[]{0x05}); } // funções suportadas

    /** Lê memória: AC 01 <endereço:4 BE> <tamanho:4 BE> */
    static byte[] readMemory(int addr, int len) {
        byte[] body = new byte[]{
            0x01,
            (byte)(addr >>> 24), (byte)(addr >>> 16), (byte)(addr >>> 8), (byte)addr,
            (byte)(len  >>> 24), (byte)(len  >>> 16), (byte)(len  >>> 8), (byte)len
        };
        return frame(0xac, body);
    }

    // ---- comandos de ESCRITA (exigem login da placa) ----
    // Nota de segurança: o login (78E1 com tamanho 0) NÃO apaga o programa da placa.
    // Só o 78E1 com tamanho != 0 (começo de um envio de imagem) apaga a área do programa.

    /** "Negociação" que o app original faz no início de toda conexão: AE 01 01 F4 01 F4 (SEM o 04 no fim). */
    static byte[] negotiate() {
        byte[] MAGIC2 = {(byte)0xAA, 0x55, (byte)0xAA, 0x55};
        return new byte[]{ MAGIC2[0],MAGIC2[1],MAGIC2[2],MAGIC2[3], 0x00,0x00,
                           (byte)0xAE, 0x01, 0x01, (byte)0xF4, 0x01, (byte)0xF4 };
    }

    /** "Olá" de login do app original (confirmado na captura real do Wi-Fi): AA 55 AA 55 00 00 FF 04.
     *  É só o comando 0xFF, sem corpo. A placa responde com o desafio (59 A0). */
    static byte[] loginHello() {
        return frame(0xff);
    }

    /** Pede o desafio de login / inicia envio: 78 E1 00 00 00 00 00 00 <tam:2 BE>.
     *  Com tam = 0, só faz login e NÃO apaga nada. */
    static byte[] uploadRequest(int size) {
        byte[] body = new byte[]{
            (byte)0xE1, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            (byte)((size >>> 8) & 0xff), (byte)(size & 0xff)
        };
        return frame(0x78, body);
    }

    /**
     * Cabeçalho REAL do envio de imagem (confirmado na captura do Wi-Fi):
     *   AA 55 AA 55 00 00 78 E1 00 00 00 00 00 00 <tam:2 BE>
     * São 16 bytes EXATOS e SEM o 04 no fim — logo em seguida vêm os <tam> bytes
     * crus da imagem (a memória inteira do painel). A placa responde "E1" e, no
     * fim, "88" (OK). tam != 0 reescreve a área do programa — por isso só é usado
     * no envio real, com backup salvo e no painel autorizado.
     */
    static byte[] uploadHeader(int size) {
        return new byte[]{
            (byte)0xAA, 0x55, (byte)0xAA, 0x55, 0x00, 0x00, 0x78, (byte)0xE1,
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            (byte)((size >>> 8) & 0xff), (byte)(size & 0xff)
        };
    }

    /** Resposta ao desafio: 89 A1 10 <16 bytes>. */
    static byte[] authResponse(byte[] resp16) {
        byte[] body = new byte[2 + resp16.length];
        body[0] = (byte)0xA1; body[1] = 0x10;
        System.arraycopy(resp16, 0, body, 2, resp16.length);
        return frame(0x89, body);
    }

    /** Liga (08) ou desliga (09) o painel. Só funciona logado; NÃO apaga o programa. */
    static byte[] power(boolean on) { return frame(on ? 0x08 : 0x09); }

    /** Brilho 1..16: 0A <0xEF + nivel> 04. Só funciona logado; NÃO apaga o programa. */
    static byte[] brightness(int level) { return frame(0x0a, new byte[]{ (byte)(0xef + level) }); }

    /**
     * Acerta o relógio da placa: 07 <seg> <min> <hora> <dia> <mês> <dia da semana, domingo = 0>
     * <ano com 2 dígitos>, em binário puro. NÃO apaga o programa.
     */
    static byte[] setClock(java.util.Calendar c) {
        return frame(0x07, new byte[]{
            (byte) c.get(java.util.Calendar.SECOND), (byte) c.get(java.util.Calendar.MINUTE),
            (byte) c.get(java.util.Calendar.HOUR_OF_DAY), (byte) c.get(java.util.Calendar.DAY_OF_MONTH),
            (byte) (c.get(java.util.Calendar.MONTH) + 1), (byte) (c.get(java.util.Calendar.DAY_OF_WEEK) - 1),
            (byte) (c.get(java.util.Calendar.YEAR) % 100) });
    }

    /**
     * Agenda de ligar/desligar: 0D + 4 horários (hora, minuto) em ordem + 1 byte com o que cada um
     * faz (bit 3 = primeiro horário; 1 liga, 0 desliga). O que sobra fica FF; tudo FF = sem agenda.
     *
     * @param faixas até 2 pares {minuto do dia em que liga, minuto do dia em que desliga}
     * @throws IllegalArgumentException se os horários se cruzam (a placa não saberia o que fazer)
     */
    static byte[] schedule(int[]... faixas) {
        if (faixas.length > 2) throw new IllegalArgumentException("No máximo 2 horários.");
        java.util.TreeMap<Integer, Boolean> ev = new java.util.TreeMap<Integer, Boolean>();
        for (int[] f : faixas) {
            for (int m : f) if (m < 0 || m >= 24 * 60) throw new IllegalArgumentException("Horário inválido.");
            if (ev.put(f[0], true) != null | ev.put(f[1], false) != null)
                throw new IllegalArgumentException("Há dois horários iguais. Mude um deles.");
        }
        byte[] b = new byte[9];
        java.util.Arrays.fill(b, (byte) 0xff);
        int i = 0, bits = 0;
        Boolean antes = ev.isEmpty() ? null : ev.lastEntry().getValue();
        for (java.util.Map.Entry<Integer, Boolean> e : ev.entrySet()) {
            if (e.getValue().equals(antes))
                throw new IllegalArgumentException("Os dois horários se cruzam. Deixe um terminar antes do outro começar.");
            antes = e.getValue();
            b[2 * i] = (byte) (e.getKey() / 60);
            b[2 * i + 1] = (byte) (e.getKey() % 60);
            if (antes) bits |= 1 << (3 - i);
            i++;
        }
        if (i > 0) b[8] = (byte) bits;
        return frame(0x0d, b);
    }

    /** Converte bytes em texto hexadecimal legível ("AA 55 ..."). */
    static String hex(byte[] d, int off, int len) {
        StringBuilder sb = new StringBuilder();
        for (int i = off; i < off + len && i < d.length; i++) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(String.format("%02X", d[i] & 0xff));
        }
        return sb.toString();
    }
    static String hex(byte[] d) { return d == null ? "" : hex(d, 0, d.length); }
}
