package com.painelled.app;

import android.app.Activity;
import android.app.ProgressDialog;
import android.app.TimePickerDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TimePicker;

import java.util.ArrayList;
import java.util.List;

/**
 * Relógio e agenda: acerta a hora da placa e grava até dois horários de ligar/desligar.
 * Nenhum destes comandos apaga as mensagens. A senha não é guardada; os horários escolhidos sim.
 */
public class AgendaActivity extends Activity {

    private static final int FAIXAS = 2;
    private static final String[] CHAVE = {"liga", "desliga"}, ROTULO = {"Liga ", "Desliga "};
    private static final int[][] PADRAO = {{8 * 60, 18 * 60}, {19 * 60, 22 * 60}};

    private final CheckBox[] usa = new CheckBox[FAIXAS];
    private final Button[][] botao = new Button[FAIXAS][2];
    private final int[][] hora = new int[FAIXAS][2];     // minutos desde a meia-noite
    private SharedPreferences prefs;
    private EditText senhaField;
    private ProgressDialog espera;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.titulo(this, "Relógio e agenda");
        prefs = Painel.prefs(this, "agenda");
        LinearLayout root = Ui.pagina(this);

        root.addView(Ui.dica(this, "Nada aqui apaga as mensagens da placa. A senha não fica salva."));
        senhaField = Ui.senha(this);
        root.addView(senhaField, Ui.lp(this, 8));

        LinearLayout c = Ui.cartao(this);
        c.addView(Ui.secao(this, "Relógio da placa"));
        c.addView(Ui.dica(this, "Copia a data e a hora deste celular para a placa."), Ui.lp(this, 4));
        c.addView(Ui.botao(this, "Acertar a hora", Ui.PRINCIPAL, new Runnable() { public void run() { acertar(); }}), Ui.lp(this, 12));
        root.addView(c, Ui.lp(this, 16));

        LinearLayout d = Ui.cartao(this);
        d.addView(Ui.secao(this, "Ligar e desligar sozinho"));
        d.addView(Ui.dica(this, "Vale para todos os dias. Marque um ou dois horários."), Ui.lp(this, 4));
        for (int i = 0; i < FAIXAS; i++) d.addView(faixa(i), Ui.lp(this, 10));
        d.addView(Ui.botao(this, "Gravar agenda na placa", Ui.PRINCIPAL, new Runnable() { public void run() { gravar(); }}), Ui.lp(this, 16));
        d.addView(Ui.botao(this, "Apagar agenda da placa", Ui.PERIGO, new Runnable() { public void run() { apagar(); }}), Ui.lp(this, 8));
        root.addView(d, Ui.lp(this, 12));
    }

    // ---- ações ----

    private void acertar() {
        if (!temSenha()) return;
        ocupado("Acertando a hora da placa, aguarde...", "ACERTAR A HORA");
        Control.clock(this, senha(), resposta("Hora da placa acertada."));
    }

    private void gravar() {
        final List<int[]> fs = new ArrayList<int[]>();
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < FAIXAS; i++) if (usa[i].isChecked()) {
            int[] h = hora[i];
            fs.add(h.clone());
            s.append("• liga às ").append(hhmm(h[0])).append(" e desliga às ").append(hhmm(h[1]))
             .append(h[1] < h[0] ? " do dia seguinte" : "").append("\n");
        }
        if (fs.isEmpty()) { Ui.aviso(this, "Atenção", "Marque pelo menos um horário."); return; }
        final int[][] faixas = fs.toArray(new int[0][]);
        try { Protocol.schedule(faixas); }
        catch (IllegalArgumentException e) { Ui.aviso(this, "Atenção", e.getMessage()); return; }
        if (!temSenha()) return;
        Ui.pergunta(this, "Gravar esta agenda?", null, "Todos os dias, o painel:\n\n" + s
            + "\nFora desse horário ele fica apagado. A hora da placa é acertada junto.", "Gravar",
            new Runnable() { public void run() {
                ocupado("Gravando a agenda, aguarde...", "GRAVAR AGENDA");
                Control.schedule(AgendaActivity.this, senha(),
                    resposta("Agenda gravada e hora da placa acertada."), faixas);
            }});
    }

    private void apagar() {
        if (!temSenha()) return;
        Ui.pergunta(this, "Apagar a agenda?", null, "O painel deixa de ligar e desligar sozinho.\n\n"
            + "Se ele estiver apagado, use depois o botão Ligar, em Ligar e brilho.", "Apagar",
            new Runnable() { public void run() {
                ocupado("Apagando a agenda, aguarde...", "APAGAR AGENDA");
                Control.schedule(AgendaActivity.this, senha(), resposta("Agenda apagada da placa."));
            }});
    }

    // ---- partes da tela ----

    private LinearLayout faixa(final int i) {
        LinearLayout l = new LinearLayout(this);
        usa[i] = new CheckBox(this);
        usa[i].setText((i + 1) + "º");
        usa[i].setTextSize(18);
        usa[i].setChecked(prefs.getBoolean("usa" + i, i == 0));
        usa[i].setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean("usa" + i, usa[i].isChecked()).apply();
                pinta(i);
            }
        });
        l.addView(usa[i]);
        for (int k = 0; k < 2; k++) {
            final int q = k;
            hora[i][q] = prefs.getInt(CHAVE[q] + i, PADRAO[i][q]);
            botao[i][q] = Ui.botao(this, "", Ui.COMUM, new Runnable() { public void run() { escolhe(i, q); } });
            l.addView(botao[i][q], Ui.parte(this, 6));
        }
        pinta(i);
        return l;
    }

    private void escolhe(final int i, final int q) {
        new TimePickerDialog(this, new TimePickerDialog.OnTimeSetListener() {
            public void onTimeSet(TimePicker t, int h, int m) {
                hora[i][q] = h * 60 + m;
                prefs.edit().putInt(CHAVE[q] + i, hora[i][q]).apply();
                pinta(i);
            }
        }, hora[i][q] / 60, hora[i][q] % 60, true).show();
    }

    private void pinta(int i) {
        for (int q = 0; q < 2; q++) {
            botao[i][q].setText(ROTULO[q] + hhmm(hora[i][q]));
            Ui.ativa(botao[i][q], usa[i].isChecked());
        }
    }

    private String senha() { return senhaField.getText().toString(); }

    private boolean temSenha() {
        if (!senha().isEmpty()) return true;
        Ui.aviso(this, "Falta a senha", "Digite a senha do controlador primeiro.");
        return false;
    }

    private void ocupado(String msg, String acao) {
        Diag.get().line("---- Usuário tocou em '" + acao + "' ----");
        espera = Ui.espera(this, msg);
    }

    private Control.Callback resposta(final String certo) {
        final ProgressDialog e = espera;
        return new Control.Callback() {
            public void onResult(boolean ok, String resumo) {
                Ui.fim(AgendaActivity.this, e, ok ? "Pronto" : "Não deu certo", ok ? certo : resumo);
            }
        };
    }

    private static String hhmm(int m) { return String.format("%02d:%02d", m / 60, m % 60); }
}
