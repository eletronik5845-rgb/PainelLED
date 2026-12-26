package com.painelled.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;

/** Transforma o texto nos pontos de LED (16 de altura) que a placa vai mostrar. */
final class FaixaTexto {
    /** Espaço apagado entre uma repetição e outra: um terço do painel de 96. */
    private static final int ESPACO = 32;

    static final int CENTRO = -1, EMBAIXO = 99;   // posição; 0 ou mais = linha de cima do texto
    static final int MENOR = 6, MAIOR = Programa.ALTURA;

    final Programa.Faixa faixa;
    final int altLetra;      // altura real da maiúscula, em pontos
    final int altTexto;      // altura do texto todo, contando acentos e pernas
    final int topo;          // primeira linha ocupada (0 = a de cima)

    final Relogio relogio;   // null = só texto; senão `faixa` é a prévia com a hora de agora
    final boolean cabe;      // parado/piscar: o texto cabe inteiro na largura do painel

    private FaixaTexto(Programa.Faixa f, Relogio relogio, int altLetra, int altTexto, int topo, boolean cabe) {
        this.cabe = cabe; this.relogio = relogio;
        this.faixa = f; this.altLetra = altLetra; this.altTexto = altTexto; this.topo = topo;
    }

    static FaixaTexto criar(String texto, int cor, int altura, int posicao, boolean rola, int fonte) {
        final int H = Programa.ALTURA;
        Paint p = pincel(fonte);
        altura = Math.min(altura, Fontes.maior(fonte));
        Rect r = new Rect();
        float tam = ajusta(texto, p, altura);
        int[] h = linhas("H", p), t = linhas(texto, p);
        if (!rola && largura(t) > PAINEL) {
            aperta(texto, p, tam, altura, fonte);
            h = linhas("H", p);
            t = linhas(texto, p);
        }
        int alt = t[1] - t[0] + 1;
        int sobra = Math.max(0, H - alt);
        int topo = posicao < 0 ? sobra / 2 : Math.min(posicao, sobra);   // nunca corta a letra
        int y = BASE - t[0] + topo;
        if (!rola) return parado(texto, cor, p, h, t, y, topo);
        p.getTextBounds(texto, 0, texto.length(), r);

        int periodo = Math.max(1, Math.max(r.right, Math.round(p.measureText(texto)))) + ESPACO;
        int copias = (Programa.LARGURA_TELA + periodo - 1) / periodo;
        int w = periodo * copias, st = (w + 7) / 8;
        Bitmap b = Bitmap.createBitmap(periodo, H, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(texto, Math.max(0, -r.left), y, p);

        byte[] pontos = new byte[3 * H * st];
        for (int k = 0; k < copias; k++) carimba(b, k * periodo, cor, pontos, st);
        b.recycle();
        return new FaixaTexto(new Programa.Faixa(w, pontos), null, h[1] - h[0] + 1, alt, topo, true);
    }

    private static final int PAINEL = PreviaActivity.PANEL_W;

    private static Paint pincel(int fonte) {
        Paint p = new Paint();                 // sem suavização: cada ponto é aceso ou apagado
        p.setAntiAlias(false);
        p.setSubpixelText(false);
        p.setTypeface(Fontes.get(fonte));
        p.setColor(Color.WHITE);
        return p;
    }

    /**
     * Escolhe a maior letra com a altura pedida em que `texto` inteiro ainda cabe nos 16 pontos.
     * Mede os pontos acesos de verdade (getTextBounds conta uma linha a mais).
     */
    private static float ajusta(String texto, Paint p, int altura) {
        float tam = 26;
        int[] h, t;
        do {
            tam -= 0.5f;
            p.setTextSize(tam);
            h = linhas("H", p);
            t = linhas(texto, p);
        } while ((h[1] - h[0] >= altura || t[1] - t[0] >= Programa.ALTURA) && tam > 6);
        return tam;
    }

    /** Largura ocupada, em pontos; `t` são as medidas dadas por linhas(). */
    private static int largura(int[] t) { return t[3] - t[2] + 1; }

    /** Até onde estreitar: em negrito, e com o traço fino (abaixo disso as letras se juntam). */
    private static final float NEGRITO_MIN = 0.7f, FINO_MIN = 0.42f;

    /**
     * Texto parado mais largo que o painel: estreita as letras mantendo a altura. Se em negrito
     * ficarem apertadas demais, usa o traço fino. Só diminui a altura se nem assim couber.
     */
    private static void aperta(String texto, Paint p, float tam, int altura, int fonte) {
        if (estreita(texto, p, fonte == Fontes.NORMAL ? FINO_MIN : NEGRITO_MIN)) return;
        if (fonte == Fontes.NEGRITO) p.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
        float min = fonte == Fontes.NORMAL || fonte == Fontes.NEGRITO ? FINO_MIN : NEGRITO_MIN;     // as outras não têm traço fino
        for (tam += 2; tam > 6; tam -= 0.5f) {
            p.setTextSize(tam);
            p.setTextScaleX(1f);
            int[] h = linhas("H", p), t = linhas(texto, p);
            if (h[1] - h[0] >= altura || t[1] - t[0] >= Programa.ALTURA) continue;
            if (estreita(texto, p, min) || h[1] - h[0] < MENOR) return;
        }
    }

    /** Estreita só o necessário para caber no painel; false se passar do mínimo. */
    private static boolean estreita(String texto, Paint p, float min) {
        int[] t = linhas(texto, p);
        for (float e = Math.min(1f, 1.05f * PAINEL / largura(t)); e >= min; e -= 0.01f) {
            p.setTextScaleX(e);
            t = linhas(texto, p);
            // estreitar pode mudar a altura em um ponto: tem que continuar cabendo nos 16
            if (largura(t) <= PAINEL) return t[1] - t[0] < Programa.ALTURA;
        }
        return false;
    }

    /**
     * Texto parado, centralizado na largura do painel. A tela interna da placa tem 320
     * colunas e o painel só 96; o texto vai nas primeiras 96 e também nas últimas 96, para
     * aparecer certo qualquer que seja a ponta que a placa mostra.
     */
    private static FaixaTexto parado(String texto, int cor, Paint p, int[] h, int[] t, int y, int topo) {
        int larg = t[3] - t[2] + 1, st = Programa.LARGURA_TELA / 8;
        int x0 = Math.max(0, (PAINEL - larg) / 2);
        Bitmap b = Bitmap.createBitmap(PAINEL, Programa.ALTURA, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(texto, x0 - (t[2] - MARGEM), y, p);
        byte[] pontos = new byte[3 * Programa.ALTURA * st];
        carimba(b, 0, cor, pontos, st);
        carimba(b, Programa.LARGURA_TELA - PAINEL, cor, pontos, st);
        b.recycle();
        return new FaixaTexto(new Programa.Faixa(Programa.LARGURA_TELA, pontos), null,
            h[1] - h[0] + 1, t[1] - t[0] + 1, topo, larg <= PAINEL);
    }

    // ---- a hora ----

    private static final String ALGARISMOS = "0123456789";

    /**
     * HH:MM parado e centralizado no painel. Vai em uma ponta só das 320 colunas da placa:
     * nas 96 primeiras ou, com `outroLado`, nas 96 últimas.
     */
    static FaixaTexto hora(int cor, int altura, int posicao, int fonte, boolean outroLado) {
        Paint p = pincel(fonte);
        altura = Math.min(altura, Fontes.maior(fonte));
        String tudo = ALGARISMOS + ":";
        ajusta(tudo, p, altura);
        int[] h = linhas("H", p), t = linhas(tudo, p);
        int alt = t[1] - t[0] + 1, sobra = Math.max(0, Programa.ALTURA - alt);
        int topo = posicao < 0 ? sobra / 2 : Math.min(posicao, sobra), y = BASE - t[0] + topo;

        int la = 0;                            // a placa troca um algarismo pelo outro no lugar
        for (int i = 0; i < 10; i++) la = Math.max(la, casa(ALGARISMOS.substring(i, i + 1), p));
        Programa.Faixa[] d = new Programa.Faixa[10];
        for (int i = 0; i < 10; i++) d[i] = peca(ALGARISMOS.substring(i, i + 1), la, cor, p, y);
        Programa.Faixa dois = peca(":", casa(":", p), cor, p, y);
        int larg = 4 * la + dois.largura;
        int x0 = Math.max(0, (PAINEL - larg) / 2) + (outroLado ? Programa.LARGURA_TELA - PAINEL : 0);
        Relogio r = new Relogio(d, dois, x0);
        java.util.Calendar c = java.util.Calendar.getInstance();
        return new FaixaTexto(r.faixa(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE)),
            r, h[1] - h[0] + 1, alt, topo, larg <= PAINEL);
    }

    private static int casa(String s, Paint p) {
        Rect r = new Rect();
        p.getTextBounds(s, 0, s.length(), r);
        return r.width() + 1;
    }

    private static Programa.Faixa peca(String s, int larg, int cor, Paint p, int y) {
        Rect r = new Rect();
        p.getTextBounds(s, 0, s.length(), r);
        Bitmap b = Bitmap.createBitmap(larg, Programa.ALTURA, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(s, (larg - r.width()) / 2 - r.left, y, p);
        int st = (larg + 7) / 8;
        byte[] pontos = new byte[3 * Programa.ALTURA * st];
        carimba(b, 0, cor, pontos, st);
        b.recycle();
        return new Programa.Faixa(larg, pontos);
    }

    /** Acende em `pontos` o desenho `b`, começando na coluna `x0`. */
    private static void carimba(Bitmap b, int x0, int cor, byte[] pontos, int st) {
        final int H = Programa.ALTURA;
        boolean[] canal = { Color.red(cor) >= 128, Color.green(cor) >= 128, Color.blue(cor) >= 128 };
        for (int l = 0; l < H; l++) for (int x = 0; x < b.getWidth(); x++) {
            if (Color.alpha(b.getPixel(x, l)) < 128) continue;
            int xx = x0 + x;
            for (int c = 0; c < 3; c++)
                if (canal[c]) pontos[(c * H + l) * st + (xx >> 3)] |= (byte) (0x80 >> (xx & 7));
        }
    }

    private static final int BASE = 40, MARGEM = 4;

    /** Linhas {primeira, última} e colunas {primeira, última} acesas, desenhando em (MARGEM, BASE). */
    private static int[] linhas(String s, Paint p) {
        int w = Math.max(1, (int) Math.ceil(p.measureText(s)) + 8), alt = BASE + 24;
        Bitmap b = Bitmap.createBitmap(w, alt, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText(s, MARGEM, BASE, p);
        int[] px = new int[w * alt];
        b.getPixels(px, 0, w, 0, 0, w, alt);
        b.recycle();
        int pri = -1, ult = -1, esq = w, dir = 0;
        for (int i = 0; i < px.length; i++) if (Color.alpha(px[i]) >= 128) {
            if (pri < 0) pri = i / w;
            ult = i / w;
            esq = Math.min(esq, i % w); dir = Math.max(dir, i % w);
        }
        return pri < 0 ? new int[]{BASE, BASE, MARGEM, MARGEM} : new int[]{pri, ult, esq, dir};
    }
}
