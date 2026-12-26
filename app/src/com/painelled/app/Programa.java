package com.painelled.app;

import java.nio.charset.Charset;
import java.util.List;

/**
 * Monta o ENVIO completo de mensagens para a placa (cabeçalho + imagem + somas).
 *
 * A placa não desenha letras: ela mostra os pontos prontos que vão na imagem. O texto
 * em JSON é só a ficha usada para reabrir a mensagem no editor.
 *
 * Imagem (endereço = posição na memória da placa; o envio começa no endereço 2):
 *   0x0D ponteiro do histórico   0x11 tamanho N   0x21 ponteiro da ficha
 *   0x2D..0x6C configuração da tela (copiada da própria placa, nunca alterada)
 *   0x6D quantidade de mensagens, seguida de um ponteiro de 4 bytes para cada uma
 *   blocos das mensagens: 69 bytes de cabeçalho (84 com horário) + 3 camadas de pontos (R, G, B)
 *   ficha: 00 01, tamanho, etiqueta + JSON + \n, soma do JSON
 *   histórico (tamanho + texto) e rodapé, copiados da placa
 *   soma S1, 8 bytes com a data/hora, soma S2
 *
 * Prova (verif/bancada, TesteFormato): com os dados do envio original, o resultado é
 * idêntico byte a byte ao que o app original mandou e a placa aceitou.
 */
final class Programa {

    static final Charset UTF8 = Charset.forName("UTF-8");
    static final String SEP = "-R)H(X-";
    static final int ALTURA = 16, LARGURA_TELA = 320;
    /** Maior envio já aceito por esta placa. */
    static final int PROVADO_N = 27959;
    /** Nosso teto. A placa irmã (Q1C) aceitou 354 KB, segundo o projeto rhx-led; aqui ficamos bem abaixo. */
    static final int MAX_N = 32768;
    /** Efeitos da placa. Rolar: provado aqui. Parado: provado na placa irmã (Q1C). Piscar: só documentado. */
    static final int PISCAR = 0, PARADO = 1, ROLAR_ESQUERDA = 0x13;

    private Programa() {}

    /** Os pontos de uma mensagem: 3 camadas (R, G, B) de 16 linhas, 1 bit por ponto. */
    static final class Faixa {
        final int largura; final byte[] pontos;
        Faixa(int largura, byte[] pontos) {
            if (pontos.length != 3 * ALTURA * ((largura + 7) / 8))
                throw new IllegalArgumentException("tamanho da faixa");
            this.largura = largura; this.pontos = pontos;
        }
    }

    /**
     * Quando a mensagem vale. Na placa são 15 bytes no fim do primeiro trecho do cabeçalho:
     * dias, data inicial, data final (ano em dois bytes, mês, dia), hora inicial e final.
     */
    static final class Horario {
        private static final int[] DE = {2020, 1, 1}, ATE = {2099, 12, 31};   // datas: sem limite na prática
        final int dias, ini, fim;     // dias: bit 0 = segunda ... 6 = domingo; ini e fim em segundos
        /** De `ini` até antes de `fim`, em minutos do dia (fim = 1440 é a meia-noite). */
        Horario(int dias, int ini, int fim) {
            if (dias < 1 || dias > 0x7f || ini < 0 || ini >= fim || fim > 1440)
                throw new IllegalArgumentException("horário");
            this.dias = dias; this.ini = ini * 60; this.fim = fim * 60 - 1;
        }
        /** O período do dia em horários da placa: dois quando passa da meia-noite. fim 0 = meia-noite. */
        static List<Horario> periodo(int dias, int ini, int fim) {
            List<Horario> l = new java.util.ArrayList<>();
            int ate = fim == 0 ? 1440 : fim;
            if (ini < ate) { l.add(new Horario(dias, ini, ate)); return l; }
            l.add(new Horario(dias, ini, 1440));
            l.add(new Horario((dias << 1 | dias >> 6) & 0x7f, 0, ate));   // a madrugada é do dia seguinte
            return l;
        }
        /** Dois períodos do dia têm algum minuto em comum? */
        static boolean misturam(int ini, int fim, int ini2, int fim2) {
            return (ini2 - ini + 1440) % 1440 < dura(ini, fim) || (ini - ini2 + 1440) % 1440 < dura(ini2, fim2);
        }
        private static int dura(int ini, int fim) { int d = (fim - ini + 1440) % 1440; return d == 0 ? 1440 : d; }
        byte[] bytes() {
            byte[] b = new byte[15];
            for (int i = 0; i < 7; i++) if ((dias >> i & 1) != 0) b[0] |= (byte) (0x80 >> i);
            data(b, 1, DE); data(b, 5, ATE); hora(b, 9, ini); hora(b, 12, fim);
            return b;
        }
        private static void data(byte[] b, int o, int[] d) {
            b[o] = (byte) (d[0] / 100); b[o+1] = (byte) (d[0] % 100); b[o+2] = (byte) d[1]; b[o+3] = (byte) d[2];
        }
        private static void hora(byte[] b, int o, int s) {
            b[o] = (byte) (s / 3600); b[o+1] = (byte) (s / 60 % 60); b[o+2] = (byte) (s % 60);
        }
        String ficha() {
            StringBuilder d = new StringBuilder();
            for (int i = 0; i < 7; i++) d.append(dias >> i & 1);
            return String.format(java.util.Locale.US, "%d-%02d-%02d|%d-%02d-%02d|%02d:%02d:%02d|%02d:%02d:%02d|%s",
                DE[0], DE[1], DE[2], ATE[0], ATE[1], ATE[2],
                ini / 3600, ini / 60 % 60, ini % 60, fim / 3600, fim / 60 % 60, fim % 60, d);
        }
    }

    /** Uma mensagem com seu movimento. */
    static final class Msg {
        final String texto, corHex;   // "#rrggbb" minúsculo
        final int velocidade;         // 1..8
        final int efeito;
        final Faixa faixa;
        final Horario horario;        // null = vale sempre
        Msg(String texto, String corHex, int velocidade, Faixa faixa) {
            this(texto, corHex, velocidade, faixa, ROLAR_ESQUERDA);
        }
        Msg(String texto, String corHex, int velocidade, Faixa faixa, int efeito) {
            this(texto, corHex, velocidade, faixa, efeito, null);
        }
        final Relogio relogio;        // null = só texto; senão mostra a hora e `faixa` é null
        Msg(String texto, String corHex, int velocidade, Faixa faixa, int efeito, Horario horario) {
            this(texto, corHex, velocidade, faixa, null, efeito, horario);
        }
        Msg(String texto, String corHex, int velocidade, Faixa faixa, Relogio relogio, int efeito, Horario horario) {
            if ((faixa == null) == (relogio == null)) throw new IllegalArgumentException("texto ou hora");
            if (relogio != null && efeito != PARADO) throw new IllegalArgumentException("a hora fica parada");
            this.relogio = relogio;
            this.horario = horario;
            this.efeito = efeito;
            this.texto = texto; this.corHex = corHex;
            this.velocidade = clamp(velocidade, 1, 8); this.faixa = faixa;
        }
        /** Os pontos do texto, ou o bloco da hora, para gravar no endereço `base`. */
        byte[] conteudo(int base) { return relogio == null ? faixa.pontos : relogio.bytes(base); }
    }

    /** Envio com as mensagens dadas, usando `molde` (os N bytes lidos da placa) como base. */
    static byte[] montar(byte[] molde, List<Msg> msgs, byte[] dataHora) throws Exception {
        byte[] e = semLimite(molde, msgs, dataHora);
        int n = u32(e, 12);
        if (n > MAX_N) throw new TextoLongo();
        return e;
    }

    /** O mesmo que montar, sem recusar o que passa de MAX_N (para calcular o espaço usado). */
    static byte[] semLimite(byte[] molde, List<Msg> msgs, byte[] dataHora) throws Exception {
        if (msgs.isEmpty() || msgs.size() > 255) throw new Exception("quantidade de mensagens");
        Partes p = abrir(molde);
        return juntar(p, rebuild(p.json, msgs), msgs, dataHora);
    }

    static final class TextoLongo extends Exception {
        TextoLongo() { super("texto longo demais"); }
    }

    static final class Partes { byte[] cabeca, etiqueta, historicoERodape; String json; }

    /** Separa a imagem lida da placa e confere cada parte; recusa se algo não bater. */
    static Partes abrir(byte[] img) throws Exception {
        byte[] m = new byte[img.length + 2];                 // m[endereço]
        System.arraycopy(img, 0, m, 2, img.length);
        exige(img.length > 0x80 && u32(m, 0x11) == img.length, "tamanho");
        exige(u32(m, 4) == 0x6d, "tipo de programa");
        exige(u16(m, 8) == LARGURA_TELA && u16(m, 0x0a) == ALTURA, "tamanho da tela");
        exige((soma(m, 0x2f, 0x6c - 0x2f) & 0xff) == (m[0x6c] & 0xff), "configuração");
        exige(soma(m, 2, img.length - 4) == u32(m, m.length - 4), "soma da imagem");
        int ficha = u32(m, 0x21), hist = u32(m, 0x0d);
        exige(ficha > 0x72 && ficha < hist && hist + 8 < m.length, "ponteiros");
        int tam = u32(m, ficha + 2), ini = ficha + 6;
        exige(u16(m, ficha) == 1 && tam > 0 && ini + tam + 4 == hist, "ficha");
        int js = ini;
        while (js < ini + tam && m[js] != '{') js++;
        exige(js < ini + tam && m[ini + tam - 1] == '\n', "texto da ficha");
        exige(soma(m, js, ini + tam - js) == u32(m, hist - 4), "soma da ficha");
        Partes p = new Partes();
        p.cabeca = java.util.Arrays.copyOfRange(m, 0, 0x6d);
        p.etiqueta = java.util.Arrays.copyOfRange(m, ini, js);
        p.json = new String(m, js, ini + tam - 1 - js, UTF8);
        p.historicoERodape = java.util.Arrays.copyOfRange(m, hist, m.length - 4);
        return p;
    }

    /** Junta tudo e recalcula ponteiros, tamanhos e somas. Devolve cabeçalho + N + 12 bytes. */
    static byte[] juntar(Partes p, String json, List<Msg> msgs, byte[] dataHora) throws Exception {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        o.write(p.cabeca);
        o.write(msgs.size());
        int pos = 0x6e + 4 * msgs.size();
        // O mesmo desenho em vários horários é gravado uma vez só, e todos apontam para ele
        // (como os algarismos da hora). null = o desenho vem logo depois da própria mensagem.
        java.util.Map<String, Integer> gravados = new java.util.HashMap<>();
        Integer[] onde = new Integer[msgs.size()];
        for (int i = 0; i < onde.length; i++) {
            Msg x = msgs.get(i);
            o.write(be32(pos));
            pos += 69 + (x.horario == null ? 0 : 15);
            if (x.relogio == null) {
                String chave = java.util.Arrays.toString(x.faixa.pontos);
                onde[i] = gravados.get(chave);
                if (onde[i] == null) gravados.put(chave, pos);
            }
            if (onde[i] == null) pos += x.conteudo(0).length;
        }
        for (int i = 0; i < onde.length; i++) {
            Msg x = msgs.get(i);
            int ini = o.size();
            byte[] c = new byte[69];
            int h = x.horario == null ? 0 : 15;    // o horário empurra tudo que vem depois dele
            int area = ini + 25 + h, info = area + 30, pontos = area + 44;
            c[0] = 1;                              // uma área
            c[1] = (byte) (h > 0 ? 1 : 0);         // 1 = tem horário
            put32(c, 2, area);
            c[14] = 0x0a;
            c[25] = 1;                             // área: 320x16 a partir de 0,0
            put16(c, 26, LARGURA_TELA); put16(c, 28, ALTURA); put16(c, 30, LARGURA_TELA);
            c[34] = 1; c[37] = 5;
            put32(c, 38, info);
            c[55] = (byte) x.efeito;
            c[56] = (byte) (x.velocidade + 1);
            c[59] = 1;                             // um desenho
            put16(c, 60, x.relogio == null ? x.faixa.largura : x.relogio.largura()); put16(c, 62, ALTURA);
            if (x.relogio != null) {               // área do tipo relógio, parada
                c[25] = 3;
                c[55] = 2;
                c[56] = 1;
                c[59] = 0;
            }
            put32(c, 65, onde[i] == null ? pontos : onde[i]);
            o.write(c, 0, 25);
            if (h > 0) o.write(x.horario.bytes());
            o.write(c, 25, 44);
            if (onde[i] == null) o.write(x.conteudo(pontos));
        }
        int ficha = o.size();
        byte[] j = (json + "\n").getBytes(UTF8);
        o.write(new byte[]{0, 1});
        o.write(be32(p.etiqueta.length + j.length));
        o.write(p.etiqueta); o.write(j);
        o.write(be32(soma(j, 0, j.length)));
        int hist = o.size();
        o.write(p.historicoERodape);

        byte[] m = o.toByteArray();                // corpo, com os endereços da memória
        int n = m.length - 2 + 4;                  // sem os 2 primeiros, com S1
        put32(m, 0x0d, hist); put32(m, 0x11, n); put32(m, 0x21, ficha);
        if (n > 0xffff) throw new TextoLongo();

        java.io.ByteArrayOutputStream e = new java.io.ByteArrayOutputStream();
        e.write(Protocol.uploadHeader(n));
        e.write(m, 2, m.length - 2);
        e.write(be32(soma(m, 2, m.length - 2)));   // S1
        e.write(dataHora);
        byte[] parcial = e.toByteArray();
        e.write(be32(soma(parcial, 16, parcial.length - 16)));   // S2
        return e.toByteArray();
    }

    /** Mês, dia, hora, minuto, segundo + 3 bytes fixos observados no envio original. */
    static byte[] dataHoraAgora() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        return new byte[]{ (byte)(c.get(java.util.Calendar.MONTH) + 1),
            (byte)c.get(java.util.Calendar.DAY_OF_MONTH), (byte)c.get(java.util.Calendar.HOUR_OF_DAY),
            (byte)c.get(java.util.Calendar.MINUTE), (byte)c.get(java.util.Calendar.SECOND),
            0x00, (byte)0xF8, (byte)0x85 };
    }

    private static void exige(boolean ok, String oque) throws Exception {
        if (!ok) throw new Exception("conteúdo da placa não confere: " + oque);
    }
    static int u16(byte[] b, int o) { return ((b[o] & 0xff) << 8) | (b[o+1] & 0xff); }
    static int u32(byte[] b, int o) { return (u16(b, o) << 16) | u16(b, o + 2); }
    private static void put16(byte[] b, int o, int v) { b[o] = (byte)(v >> 8); b[o+1] = (byte)v; }
    private static void put32(byte[] b, int o, int v) { put16(b, o, v >>> 16); put16(b, o + 2, v); }
    private static byte[] be32(int v) { byte[] b = new byte[4]; put32(b, 0, v); return b; }
    static int soma(byte[] a, int off, int len) {
        int s = 0; for (int i = off; i < off + len; i++) s += a[i] & 0xff; return s;
    }

    /** Reconstrói o texto do JSON: troca a lista "Program" e recalcula "Checksums". */
    private static String rebuild(String json, List<Msg> msgs) throws Exception {
        // 1) localizar a lista "Program": [ ... ] por contagem de colchetes (respeitando aspas).
        int k = json.indexOf("\"Program\"");
        if (k < 0) throw new Exception("não achei a lista Program no JSON");
        int open = json.indexOf('[', k);
        if (open < 0) throw new Exception("não achei o início da lista Program");
        int close = matchBracket(json, open);
        if (close < 0) throw new Exception("não achei o fim da lista Program");

        StringBuilder itens = new StringBuilder();
        for (int i = 0; i < msgs.size(); i++) {
            // Os outros horários da mesma mensagem não repetem a ficha: ela é só um registro (na cópia
            // original havia 4 fichas e 2 mensagens gravadas); a placa usa a parte binária.
            if (i > 0 && msgs.get(i).faixa != null && msgs.get(i).faixa == msgs.get(i - 1).faixa) continue;
            if (i > 0) itens.append(",\n");
            itens.append(mensagemObjeto(msgs.get(i)));
        }
        String comProgram = json.substring(0, open + 1) + "\n"
                          + itens + "\n        " + json.substring(close);

        // 2) recalcular o Checksums (independe do próprio valor).
        return aplicaChecksum(comProgram);
    }

    /** Objeto JSON de UMA mensagem, no mesmo formato do app original (indentação igual). */
    static String mensagemObjeto(Msg m) {
        // Mesmos campos das mensagens originais; o "19" delas coincide com o efeito (0x13).
        String info = "0" + SEP + escapaJson(limpa(m.texto)) + SEP + m.efeito + SEP
                    + m.velocidade + SEP + "0" + SEP + m.corHex + SEP + "Helvetica"
                    + SEP + "0" + SEP + "0" + SEP + "0" + SEP + "0" + SEP + "0" + SEP + "1"
                    + SEP + "1" + SEP + "0" + SEP + "0" + SEP + "0" + SEP + "0" + SEP + "0"
                    + SEP + "0" + SEP + "random" + SEP + "1";
        String rectPara = "0" + SEP + "0,0,320,16" + SEP + "0-01001004.bmp-1-2" + SEP
                    + "0-0-0" + SEP + "0";
        String msgPara  = (m.horario == null ? "0" + SEP + "60" : "1" + SEP + m.horario.ficha()) + SEP + "0-0-0" + SEP + "0-0-0" + SEP + "";
        return
            "            {\n" +
            "                \"LayoutIndex\": 0,\n" +
            "                \"Rect\": [\n" +
            "                    {\n" +
            "                        \"Info\": [\n" +
            "                            {\n" +
            "                                \"para\": \"" + info + "\"\n" +
            "                            }\n" +
            "                        ],\n" +
            "                        \"para\": \"" + rectPara + "\"\n" +
            "                    }\n" +
            "                ],\n" +
            "                \"Selected\": true,\n" +
            "                \"para\": \"" + msgPara + "\"\n" +
            "            }";
    }

    /**
     * Ajusta "Checksums" = soma de todos os bytes do JSON MENOS a própria linha
     * (indentação + "Checksums": <n> + a vírgula, sem o \n). Confere byte a byte
     * com o que o app original gravou.
     */
    static String aplicaChecksum(String json) throws Exception {
        int k = json.indexOf("\"Checksums\"");
        if (k < 0) throw new Exception("não achei Checksums no JSON");
        int lineStart = k;
        while (lineStart > 0) {
            char c = json.charAt(lineStart - 1);
            if (c == ' ' || c == '\t') lineStart--; else break;
        }
        int colon = json.indexOf(':', k);
        int comma = json.indexOf(',', colon);
        if (colon < 0 || comma < 0) throw new Exception("linha Checksums malformada");

        String slice = json.substring(lineStart, comma + 1);      // "    \"Checksums\": 123,"
        int ck = sum(json.getBytes(UTF8)) - sum(slice.getBytes(UTF8));

        return json.substring(0, colon + 1) + " " + ck + json.substring(comma);
    }

    // ---------- utilitários ----------

    private static int sum(byte[] b) { int s = 0; for (byte x : b) s += (x & 0xff); return s; }

    private static int clamp(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }

    /** Remove quebras de linha e o separador interno, que confundiriam a ficha. */
    private static String limpa(String s) {
        if (s == null) return "";
        s = s.replace("\r", " ").replace("\n", " ");
        s = s.replace(SEP, " ");       // não deixa o usuário quebrar os campos
        return s;
    }

    /** Escapa o que o JSON exige dentro de uma string. */
    private static String escapaJson(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':  sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\t': sb.append("\\t");  break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Casa o colchete [ em `open` com seu ] correspondente, pulando conteúdo de strings. */
    private static int matchBracket(String s, int open) {
        int depth = 0; boolean inStr = false, esc = false;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inStr) {
                if (esc) esc = false;
                else if (c == '\\') esc = true;
                else if (c == '"') inStr = false;
            } else {
                if (c == '"') inStr = true;
                else if (c == '[') depth++;
                else if (c == ']') { depth--; if (depth == 0) return i; }
            }
        }
        return -1;
    }
}
