package com.painelled.app;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Editor de uma mensagem: texto, letra, cor, movimento e horário, com a prévia.
 *
 * A prévia desenha exatamente os pontos que serão enviados (FaixaTexto). Aqui nada vai para
 * a placa: SALVAR guarda na lista do celular, e o envio fica em MensagensActivity.
 *
 * Com o extra "hora", a mesma tela cuida da hora do painel: mostrar ou não, letra, cor e posição.
 */
public class PreviaActivity extends Activity {

    // Tamanho real do painel (medido pelo dono: 96 x 16 pixels).
    // Obs.: o backup da placa guarda "320 x 16" internamente (largura de modelo
    // padrão do software); para a prévia vale o tamanho FÍSICO real.
    static final int PANEL_W = 96;
    static final int PANEL_H = 16;

    private PainelView painel;

    private Mensagem m;            // o que está sendo editado
    private boolean soHora;        // tela da hora, em vez do editor de mensagem
    private boolean ligada, ligadaAntes;
    private LinearLayout corpo;    // tudo que só interessa com a hora ligada
    private final java.util.List<Button> botoesHora = new java.util.ArrayList<>();
    private Button btnSalvar, btnLado;
    private int indice;            // posição na lista; -1 = nova
    private String original;       // para avisar se sair sem salvar
    private final java.util.List<Button> botoesFonte = new java.util.ArrayList<>(), botoesCor = new java.util.ArrayList<>();
    private LinearLayout boxHorario;
    private Button btnIni, btnFim, btnIni2, btnFim2, btnSegundo;
    private LinearLayout horas2;
    private TextView rotQuando, rotTamanho, rotPosicao, rotVelocidade;
    private final java.util.List<Button> botoesMov = new java.util.ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Fontes.carrega(this);
        soHora = getIntent().getBooleanExtra("hora", false);
        indice = getIntent().getIntExtra("indice", -1);
        java.util.List<Mensagem> lista = Mensagem.le(this);
        if (indice >= lista.size()) indice = -1;
        m = soHora ? Mensagem.leHora(this) : indice < 0 ? new Mensagem() : lista.get(indice);
        original = m.json().toString();
        ligada = ligadaAntes = Mensagem.horaLigada(this);
        if (b != null) try { m = Mensagem.de(new org.json.JSONObject(b.getString("m"))); } catch (Exception ignored) {}
        if (b != null) ligada = b.getBoolean("ligada", ligada);
        Ui.titulo(this, soHora ? "Hora no painel" : indice < 0 ? "Nova mensagem" : "Editar mensagem");

        // A prévia fica fixa no alto; o resto rola embaixo dela.
        LinearLayout tela = Ui.coluna(this);
        tela.setBackgroundColor(Ui.FUNDO);
        painel = new PainelView(this);
        tela.addView(painel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(84)));
        LinearLayout root = Ui.coluna(this);
        root.setPadding(dp(16), dp(16), dp(16), dp(28));
        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        tela.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(tela);
        // sem isto a tela abre com o teclado na frente
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
            | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        root.addView(Ui.dica(this, soHora ? "A hora aparece sozinha, parada no meio do painel, e reveza com as mensagens."
            : "Monte a mensagem e toque em Salvar. O envio é feito na lista de mensagens."), lp());

        final LinearLayout tudo = root;
        corpo = Ui.coluna(this);
        if (soHora) {
            root.addView(sectionLabel("Mostrar a hora no painel?"), mt(16));
            LinearLayout sn = new LinearLayout(this);
            opcaoHora(sn, "Sim", true);
            opcaoHora(sn, "Não", false);
            root.addView(sn, mt(6));
        }
        root.addView(corpo, lp());
        root = corpo;

        // ---- Texto ----
        if (!soHora) {
        root.addView(sectionLabel("Texto da mensagem:"), mt(18));
        final EditText txt = new EditText(this);
        txt.setText(m.texto);
        txt.setHint("Escreva aqui");
        txt.setTextSize(18);
        root.addView(txt, lp());
        txt.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                m.texto = s.toString();
                muda();
            }
            public void afterTextChanged(Editable s) {}
        });

        }

        // ---- Letra ----
        root.addView(sectionLabel("Tipo de letra:"), mt(18));
        LinearLayout linha = null;
        for (int i = 0; i < Fontes.NOMES.length; i++) {
            if (i % 4 == 0) { linha = new LinearLayout(this); linha.setBaselineAligned(false); root.addView(linha, mt(6)); }
            final int qual = i;
            Button x = opcao(linha, Fontes.NOMES[i], new Runnable() { public void run() { m.fonte = qual; muda(); } });
            x.setTypeface(Fontes.get(i));
            botoesFonte.add(x);
        }
        while (linha.getChildCount() < 4) opcao(linha, "", null).setVisibility(View.INVISIBLE);

        // ---- Cor ----
        root.addView(sectionLabel(soHora ? "Cor da hora:" : "Cor do texto:"), mt(18));
        LinearLayout cores = new LinearLayout(this);
        cores.setOrientation(LinearLayout.HORIZONTAL);
        addCor(cores, "Vermelho", "#FF0000");
        addCor(cores, "Verde",    "#00FF00");
        addCor(cores, "Azul",     "#0000FF");
        addCor(cores, "Amarelo",  "#FFFF00");
        addCor(cores, "Branco",   "#FFFFFF");
        root.addView(cores, mt(6));

        // ---- Tamanho da letra ----
        rotTamanho = sectionLabel("");
        root.addView(rotTamanho, mt(18));
        SeekBar tam = new SeekBar(this);
        tam.setMax(FaixaTexto.MAIOR - FaixaTexto.MENOR);
        tam.setProgress(m.altura - FaixaTexto.MENOR);
        tam.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) {
                m.altura = FaixaTexto.MENOR + p;
                muda();
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        root.addView(tam, mt(6));

        // ---- Posição na altura do painel ----
        rotPosicao = sectionLabel("");
        root.addView(rotPosicao, mt(18));
        LinearLayout pos = new LinearLayout(this);
        pos.setOrientation(LinearLayout.HORIZONTAL);
        addPos(pos, "Em cima", 0, 0);
        addPos(pos, "Centro", FaixaTexto.CENTRO, 0);
        addPos(pos, "Embaixo", FaixaTexto.EMBAIXO, 0);
        addPos(pos, "Subir", 0, -1);
        addPos(pos, "Descer", 0, 1);
        root.addView(pos, mt(6));

        if (soHora) {
            root.addView(sectionLabel("A hora não apareceu no painel? Troque o lado e envie de novo:"), mt(18));
            LinearLayout lado = new LinearLayout(this);
            btnLado = opcao(lado, "", new Runnable() { public void run() { m.outroLado = !m.outroLado; muda(); } });
            root.addView(lado, mt(6));
        } else montaMovimento(root);

        btnSalvar = Ui.botao(this, "Salvar", Ui.PRINCIPAL, new Runnable() { public void run() { salvar(); } });
        tudo.addView(btnSalvar, mt(20));

        painel.setBrilho(100);
        muda();
    }

    /** Movimento, velocidade, brilho e horário: só para mensagens de texto. */
    private void montaMovimento(LinearLayout root) {
        root.addView(sectionLabel("Movimento:"), mt(18));
        LinearLayout mov = new LinearLayout(this);
        mov.setOrientation(LinearLayout.HORIZONTAL);
        addMov(mov, "Rolar", Programa.ROLAR_ESQUERDA);
        addMov(mov, "Parado", Programa.PARADO);
        addMov(mov, "Piscar", Programa.PISCAR);
        root.addView(mov, mt(6));

        // ---- Velocidade ----
        rotVelocidade = sectionLabel("");
        root.addView(rotVelocidade, mt(18));
        final SeekBar vel = new SeekBar(this);
        vel.setMax(7); vel.setProgress(m.velocidade - 1);   // 0..7 = velocidade 1..8
        vel.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) { m.velocidade = p + 1; muda(); }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        root.addView(vel, lp());

        // ---- Brilho ----
        root.addView(sectionLabel("Brilho (só na prévia; o do painel fica em Ligar e brilho)"), mt(10));
        final SeekBar brilho = new SeekBar(this);
        brilho.setMax(100); brilho.setProgress(100);
        brilho.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) { painel.setBrilho(p); }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        root.addView(brilho, lp());

        // ---- Horário ----
        root.addView(sectionLabel("Quando aparece:"), mt(18));
        final android.widget.CheckBox usa = new android.widget.CheckBox(this);
        usa.setText("Só em certos dias e horários");
        usa.setTextSize(16);
        usa.setChecked(m.temHorario);
        root.addView(usa, lp());
        boxHorario = new LinearLayout(this);
        boxHorario.setOrientation(LinearLayout.VERTICAL);
        root.addView(boxHorario, lp());
        usa.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { m.temHorario = usa.isChecked(); muda(); }
        });
        LinearLayout horas = new LinearLayout(this);
        btnIni = opcao(horas, "", new Runnable() { public void run() { escolheHora(0); } });
        btnFim = opcao(horas, "", new Runnable() { public void run() { escolheHora(1); } });
        boxHorario.addView(horas, lp());
        horas2 = new LinearLayout(this);
        btnIni2 = opcao(horas2, "", new Runnable() { public void run() { escolheHora(2); } });
        btnFim2 = opcao(horas2, "", new Runnable() { public void run() { escolheHora(3); } });
        boxHorario.addView(horas2, mt(6));
        LinearLayout mais = new LinearLayout(this);
        btnSegundo = opcao(mais, "", new Runnable() { public void run() {
            if (m.segundo) m.segundo = false; else m.abreSegundo();
            muda();
        }});
        boxHorario.addView(mais, mt(6));
        LinearLayout dias = new LinearLayout(this);
        for (int i = 0; i < 7; i++) {
            final int bit = 1 << i;
            final android.widget.ToggleButton t = new android.widget.ToggleButton(this);
            t.setTextOn(Mensagem.DIAS[i]); t.setTextOff(Mensagem.DIAS[i]);
            t.setAllCaps(false); t.setPadding(0, 0, 0, 0); t.setTextSize(13); t.setStateListAnimator(null);
            t.setMinWidth(0); t.setMinimumWidth(0);
            t.setChecked((m.dias & bit) != 0);
            pintaDia(t);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { m.dias ^= bit; pintaDia(t); muda(); }
            });
            LinearLayout.LayoutParams p = Ui.parte(this, i == 0 ? 0 : 4);
            dias.addView(t, p);
        }
        boxHorario.addView(dias, mt(6));
        rotQuando = sectionLabel("");
        root.addView(rotQuando, mt(6));

    }

    private void opcaoHora(LinearLayout l, String nome, final boolean valor) {
        Button b = opcao(l, nome, new Runnable() { public void run() { ligada = valor; muda(); } });
        b.setTag(valor ? 1 : 0);
        botoesHora.add(b);
    }

    /** Redesenha a prévia e acerta os botões conforme a mensagem. */
    private void muda() {
        painel.mostra(m);
        for (int i = 0; i < botoesFonte.size(); i++) Ui.marca(botoesFonte.get(i), i == m.fonte);
        for (Button c : botoesCor) c.setText(m.cor.equalsIgnoreCase((String) c.getTag()) ? "✓" : "");
        atualizaRotulos();
        if (soHora) {
            marca(botoesHora, ligada ? 1 : 0);
            corpo.setVisibility(ligada ? View.VISIBLE : View.GONE);
            painel.setVisibility(ligada ? View.VISIBLE : View.GONE);
            btnLado.setText(m.outroLado ? "Lado 2 (tocar volta para o lado 1)" : "Lado 1 (tocar troca para o lado 2)");
            btnSalvar.setText(ligada ? "Salvar e enviar" : "Salvar e tirar do painel");
            return;
        }
        marca(botoesMov, m.efeito);
        rotVelocidade.setText(m.efeito == Programa.PARADO ? "Velocidade (não muda nada no texto parado):"
                                                          : "Velocidade do movimento:");
        boxHorario.setVisibility(m.temHorario ? View.VISIBLE : View.GONE);
        btnIni.setText("Das " + Mensagem.hhmm(m.ini));
        btnFim.setText("Até " + Mensagem.hhmm(m.fim));
        horas2.setVisibility(m.segundo ? View.VISIBLE : View.GONE);
        btnIni2.setText("E das " + Mensagem.hhmm(m.ini2));
        btnFim2.setText("Até " + Mensagem.hhmm(m.fim2));
        btnSegundo.setText(m.segundo ? "Tirar o segundo horário" : "+ Adicionar outro horário (tarde)");
        rotQuando.setText(m.temHorario && m.dias == 0 ? "Marque pelo menos um dia." : m.quando());
    }

    private void escolheHora(final int qual) {
        int h = qual == 0 ? m.ini : qual == 1 ? m.fim : qual == 2 ? m.ini2 : m.fim2;
        new android.app.TimePickerDialog(this, new android.app.TimePickerDialog.OnTimeSetListener() {
            public void onTimeSet(android.widget.TimePicker t, int hora, int min) {
                int v = hora * 60 + min;
                if (qual == 0) m.ini = v; else if (qual == 1) m.fim = v; else if (qual == 2) m.ini2 = v; else m.fim2 = v;
                muda();
            }
        }, h / 60, h % 60, true).show();
    }

    private void salvar() {
        String erro = m.problema();
        if (erro != null) {
            new android.app.AlertDialog.Builder(this).setTitle("Falta corrigir").setMessage(erro)
                .setPositiveButton("OK", null).show();
            return;
        }
        java.util.List<Mensagem> l = Mensagem.le(this);
        if (soHora) {
            Mensagem.gravaHora(this, m, ligada);
            original = m.json().toString();
            ligadaAntes = ligada;
            if (!ligada && l.isEmpty()) {
                new android.app.AlertDialog.Builder(this).setTitle("Hora desligada")
                    .setMessage("Ficou guardado. Para a hora sair do painel é preciso enviar pelo menos uma "
                        + "mensagem: crie uma em Mensagens e envie.").setPositiveButton("OK", null).show();
                return;
            }
            startActivity(new android.content.Intent(this, MensagensActivity.class).putExtra("enviar", true));
            finish();
            return;
        }
        if (indice >= 0 && indice < l.size()) l.set(indice, m); else l.add(m);
        Mensagem.grava(this, l);
        finish();
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("m", m.json().toString());
        b.putBoolean("ligada", ligada);
    }

    @Override public void onBackPressed() {
        if (m.json().toString().equals(original) && ligada == ligadaAntes) { finish(); return; }
        new android.app.AlertDialog.Builder(this).setTitle("Sair sem salvar?")
            .setMessage("O que você mudou nesta tela será perdido.")
            .setPositiveButton("Sair", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) { finish(); }
            }).setNegativeButton("Continuar editando", null).show();
    }

    private Button opcao(LinearLayout row, String nome, final Runnable r) {
        Button b = Ui.botao(this, nome, Ui.COMUM, r);
        b.setSingleLine(true);
        b.setTextSize(14);
        b.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams p = Ui.parte(this, row.getChildCount() == 0 ? 0 : 6);
        row.addView(b, p);
        return b;
    }

    private static void marca(java.util.List<Button> l, int tag) {
        for (Button b : l) Ui.marca(b, ((Integer) b.getTag()) == tag);
    }

    private static void pintaDia(android.widget.ToggleButton t) { Ui.marca(t, t.isChecked()); }

    private void addCor(LinearLayout row, String nome, final String hex) {
        final int cor = Color.parseColor(hex);
        Button b = opcao(row, "", new Runnable() { public void run() {
            m.cor = hex.toLowerCase(java.util.Locale.US); muda();
        }});
        b.setTag(hex); b.setContentDescription(nome);
        b.setTextSize(20);
        b.setTextColor(hex.equals("#FFFF00") || hex.equals("#FFFFFF") || hex.equals("#00FF00") ? Color.BLACK : Color.WHITE);
        b.setBackground(Ui.toque(this, cor, 0xFFAEB6C4, 10));
        botoesCor.add(b);
    }

    /** Botão de posição: passo 0 = vai para `alvo`; senão anda uma fileira. */
    private void addPos(LinearLayout row, String nome, final int alvo, final int passo) {
        Button b = opcao(row, nome, new Runnable() { public void run() {
            if (painel.desenho == null) return;
            m.posicao = passo == 0 ? alvo : Math.max(0, painel.desenho.topo + passo);
            muda();
        }});
        b.setTextSize(13);
    }

    private void addMov(LinearLayout row, String nome, final int efeito) {
        Button b = opcao(row, nome, new Runnable() { public void run() { m.efeito = efeito; muda(); } });
        b.setTag(efeito);
        botoesMov.add(b);
    }

    private void atualizaRotulos() {
        FaixaTexto d = painel.desenho;
        if (d == null) {
            rotTamanho.setText("Tamanho da letra:");
            rotPosicao.setText("Posição:");
            return;
        }
        rotTamanho.setText("Tamanho da letra: " + d.altLetra + " pontos"
            + (!d.cabe ? " (NÃO CABE: encurte o texto ou use Rolar)"
               : d.altLetra >= m.altura ? ""
               : m.fonte == Fontes.NORMAL && d.altLetra == Fontes.maior(m.fonte) ? " (máximo desta letra; para maior, use Negrito)"
               : " (máximo para este texto)"));
        int baixo = PANEL_H - d.altTexto - d.topo;
        rotPosicao.setText(d.altTexto >= PANEL_H
            ? "Posição: ocupa a altura toda (diminua a letra para mover)"
            : "Posição: sobram " + d.topo + " em cima e " + baixo + " embaixo");
    }

    private TextView sectionLabel(String s) {
        return Ui.secao(this, s);
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
    private LinearLayout.LayoutParams lp() {
        return new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
    private LinearLayout.LayoutParams mt(int top) {
        LinearLayout.LayoutParams p = lp(); p.topMargin = dp(top); return p;
    }

    @Override protected void onResume()  { super.onResume();  if (painel != null) painel.start(); }
    @Override protected void onPause()   { super.onPause();   if (painel != null) painel.stop();  }

    // ===================================================================
    /** Desenha os 96x16 LEDs com os mesmos pontos que vão para a placa. */
    static final class PainelView extends View {
        private final Paint tinta = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int velocidade = 5, brilho = 100;
        private float pos = 0;
        private Programa.Faixa faixa;
        FaixaTexto desenho;                       // null quando não há texto
        private int efeito = Programa.ROLAR_ESQUERDA;
        private final Handler h = new Handler(Looper.getMainLooper());
        private boolean rodando = false;
        private int minuto = -1;
        private final Runnable tick = new Runnable() {
            public void run() {
                if (!rodando) return;
                if (desenho != null && desenho.relogio != null) {
                    java.util.Calendar c = java.util.Calendar.getInstance();
                    int hm = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE);
                    if (hm != minuto) { minuto = hm; faixa = desenho.relogio.faixa(hm / 60, hm % 60); }
                }
                pos += 0.3f + velocidade * 0.25f;   // aproximado: a velocidade real é a da placa
                invalidate();
                h.postDelayed(this, 33);
            }
        };

        PainelView(android.content.Context c) { super(c); }

        void mostra(Mensagem m) {
            if (m.efeito != efeito) pos = 0;
            efeito = m.efeito; velocidade = m.velocidade;
            desenho = m.desenha();
            faixa = desenho == null ? null : desenho.faixa;
            invalidate();
        }
        void setBrilho(int b)     { brilho = Math.max(15, b); invalidate(); }
        void start() { if (!rodando) { rodando = true; h.post(tick); } }
        void stop()  { rodando = false; h.removeCallbacks(tick); }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); start(); }
        @Override protected void onDetachedFromWindow() { stop(); super.onDetachedFromWindow(); }

        @Override protected void onDraw(Canvas cv) {
            cv.drawColor(Color.BLACK);
            float e = Math.min(getWidth() / (float) PANEL_W, getHeight() / (float) PANEL_H);
            float ox = (getWidth() - PANEL_W * e) / 2f, oy = (getHeight() - PANEL_H * e) / 2f;
            int v = 255 * brilho / 100, st = faixa == null ? 0 : (faixa.largura + 7) / 8;
            int anda = efeito == Programa.ROLAR_ESQUERDA ? (int) pos : 0;
            if (desenho != null && desenho.relogio != null && desenho.relogio.inicio >= PANEL_W)
                anda = Programa.LARGURA_TELA - PANEL_W;      // a hora foi para a outra ponta
            boolean apagado = efeito == Programa.PISCAR && ((int) (pos / 20)) % 2 == 1;
            for (int y = 0; y < PANEL_H; y++) for (int x = 0; x < PANEL_W; x++) {
                int c = Color.rgb(26, 26, 26);
                if (faixa != null && !apagado) {
                    int px = (x + anda) % faixa.largura, bit = 0x80 >> (px & 7), i = y * st + (px >> 3);
                    boolean r = (faixa.pontos[i] & bit) != 0;
                    boolean g = (faixa.pontos[i + PANEL_H * st] & bit) != 0;
                    boolean b = (faixa.pontos[i + 2 * PANEL_H * st] & bit) != 0;
                    if (r || g || b) c = Color.rgb(r ? v : 0, g ? v : 0, b ? v : 0);
                }
                tinta.setColor(c);
                cv.drawCircle(ox + (x + 0.5f) * e, oy + (y + 0.5f) * e, e * 0.42f, tinta);
            }
        }
    }
}
