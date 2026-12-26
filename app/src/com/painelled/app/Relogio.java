package com.painelled.app;

import java.io.ByteArrayOutputStream;

/**
 * A hora HH:MM no painel. A placa recebe os desenhos dos algarismos e troca sozinha, pelo
 * relógio dela. A hora vai UMA vez só, parada: o app original também nunca a repete.
 *
 * Formato (endereços da memória da placa, números com o byte alto na frente):
 *   00 00 (sem fuso), quantidade de peças
 *   por peça, 12 bytes: x, y, largura, altura, endereço da peça
 *   peça: 00 00, tipo, endereço dos desenhos
 *   desenhos: 00, quantidade, um endereço por desenho; depois cada desenho:
 *             largura, altura, 4 zeros, pontos (3 camadas)
 * Tipos: 0 = desenho fixo; 10 e 11 = hora; 15 e 16 = minuto. Os algarismos são gravados uma
 * vez só e todas as peças apontam para eles.
 */
final class Relogio {
    private static final int[] TIPOS = {10, 11, 0, 15, 16};

    final Programa.Faixa[] algarismos;   // 0 a 9, todos da mesma largura
    final Programa.Faixa doisPontos;
    final int inicio;                    // coluna onde começa

    Relogio(Programa.Faixa[] algarismos, Programa.Faixa doisPontos, int inicio) {
        if (algarismos.length != 10) throw new IllegalArgumentException("algarismos");
        for (Programa.Faixa f : algarismos)
            if (f.largura != algarismos[0].largura) throw new IllegalArgumentException("algarismos diferentes");
        this.algarismos = algarismos; this.doisPontos = doisPontos; this.inicio = inicio;
        if (inicio < 0 || inicio + largura() > Programa.LARGURA_TELA)
            throw new IllegalArgumentException("hora fora da tela");
    }

    /** Largura de HH:MM, em pontos. */
    int largura() { return 4 * algarismos[0].largura + doisPontos.largura; }

    /** O bloco pronto, para ser gravado a partir do endereço `base`. */
    byte[] bytes(int base) {
        int n = TIPOS.length, pos = base + 4 + 12 * n, conjunto = 0, x = inicio;
        ByteArrayOutputStream tabela = new ByteArrayOutputStream(), dados = new ByteArrayOutputStream();
        p16(tabela, 0); p16(tabela, n);
        for (int tipo : TIPOS) {
            int aqui = pos + dados.size();
            Programa.Faixa f = tipo == 0 ? doisPontos : algarismos[0];
            p16(tabela, x); p16(tabela, 0); p16(tabela, f.largura); p16(tabela, Programa.ALTURA);
            p32(tabela, aqui);
            p16(dados, 0); p16(dados, tipo);
            if (tipo == 0) {
                p32(dados, aqui + 8);
                desenhos(dados, aqui + 8, new Programa.Faixa[]{f});
            } else if (conjunto == 0) {
                conjunto = aqui + 8;
                p32(dados, conjunto);
                desenhos(dados, conjunto, algarismos);
            } else p32(dados, conjunto);
            x += f.largura;
        }
        byte[] t = tabela.toByteArray(), d = dados.toByteArray(), r = new byte[t.length + d.length];
        System.arraycopy(t, 0, r, 0, t.length);
        System.arraycopy(d, 0, r, t.length, d.length);
        return r;
    }

    private static void desenhos(ByteArrayOutputStream o, int base, Programa.Faixa[] l) {
        p16(o, l.length);
        int pos = base + 2 + 4 * l.length;
        for (Programa.Faixa f : l) { p32(o, pos); pos += 8 + f.pontos.length; }
        for (Programa.Faixa f : l) {
            p16(o, f.largura); p16(o, Programa.ALTURA); p32(o, 0);
            o.write(f.pontos, 0, f.pontos.length);
        }
    }

    /** A tela inteira da placa (320 colunas) na hora dada, para a prévia. */
    Programa.Faixa faixa(int hora, int minuto) {
        int st = Programa.LARGURA_TELA / 8, x = inicio;
        byte[] p = new byte[3 * Programa.ALTURA * st];
        Programa.Faixa[] l = {algarismos[hora / 10], algarismos[hora % 10], doisPontos,
            algarismos[minuto / 10], algarismos[minuto % 10]};
        for (Programa.Faixa f : l) {
            int s = (f.largura + 7) / 8;
            for (int y = 0; y < 3 * Programa.ALTURA; y++) for (int i = 0; i < f.largura; i++)
                if ((f.pontos[y * s + (i >> 3)] & (0x80 >> (i & 7))) != 0)
                    p[y * st + ((x + i) >> 3)] |= (byte) (0x80 >> ((x + i) & 7));
            x += f.largura;
        }
        return new Programa.Faixa(Programa.LARGURA_TELA, p);
    }

    private static void p16(ByteArrayOutputStream o, int v) { o.write(v >> 8); o.write(v); }
    private static void p32(ByteArrayOutputStream o, int v) { p16(o, v >>> 16); p16(o, v); }
}
