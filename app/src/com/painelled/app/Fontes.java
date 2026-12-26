package com.painelled.app;

import android.content.Context;
import android.graphics.Typeface;

/**
 * Tipos de letra. Os arquivos são livres (licenças em assets/fontes). "Normal" é a Roboto de traço
 * fino; "Negrito" é a letra grossa do próprio celular. A lista guarda o número: só acrescentar no fim.
 */
final class Fontes {
    static final String[] NOMES = {"Normal", "Estreita", "Larga", "Forte", "Clássica", "Cursiva", "Digital", "Negrito"};
    private static final String[] ARQ = {"normal", "estreita", "larga", "forte", "classica", "cursiva", "digital", null};
    private static final Typeface[] prontas = new Typeface[ARQ.length];

    static final int NORMAL = 0, NEGRITO = 7;

    private Fontes() {}

    /** Maior maiúscula de cada letra, em pontos: a Normal usa o tamanho que a placa já usava. */
    static int maior(int i) { return i == NORMAL ? 11 : Programa.ALTURA; }

    /** Precisa ser chamado antes de desenhar (cada tela que desenha chama no início). */
    static synchronized void carrega(Context c) {
        for (int i = 0; i < ARQ.length; i++)
            if (prontas[i] == null && ARQ[i] != null)
                prontas[i] = Typeface.createFromAsset(c.getApplicationContext().getAssets(), "fontes/" + ARQ[i] + ".ttf");
    }

    static Typeface get(int i) {
        if (i >= 0 && i < ARQ.length && prontas[i] != null) return prontas[i];
        return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
    }
}
