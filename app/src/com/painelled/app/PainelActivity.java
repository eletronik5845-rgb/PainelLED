package com.painelled.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.util.TreeSet;

/** Cadastro de um painel: nome e rede Wi-Fi dele. */
public class PainelActivity extends Activity {

    private Painel p;
    private EditText nome, rede;
    private CheckBox sozinho;
    private BroadcastReceiver ouvinte;
    private ProgressDialog espera;
    private final Handler relogio = new Handler();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Painel.busca(this, getIntent().getIntExtra("id", 0));
        final boolean novo = p == null;
        if (novo) p = new Painel();
        setTitle(novo ? "Novo painel" : "Editar painel");
        LinearLayout root = Ui.pagina(this);

        root.addView(Ui.secao(this, "Nome do painel"));
        nome = Ui.campo(this, "Ex.: Padaria Central", p.nome);
        nome.setId(1);          // com id, o Android guarda o que foi digitado se a tela for recriada
        root.addView(nome, Ui.lp(this, 0));

        root.addView(Ui.secao(this, "Rede Wi-Fi do painel"), Ui.lp(this, 20));
        root.addView(Ui.dica(this, "É a rede que a própria placa cria. O nome costuma começar com RHX8."));
        rede = Ui.campo(this, "Nome da rede", p.rede);
        rede.setId(2);
        root.addView(rede, Ui.lp(this, 4));
        root.addView(Ui.botao(this, "Procurar painéis por perto", Ui.COMUM, new Runnable() { public void run() { procurar(); } }), Ui.lp(this, 8));

        sozinho = new CheckBox(this);
        sozinho.setId(3);
        sozinho.setText("Entrar na rede sozinho");
        sozinho.setTextSize(16);
        sozinho.setChecked(p.sozinho);
        root.addView(sozinho, Ui.lp(this, 20));
        root.addView(Ui.dica(this, Build.VERSION.SDK_INT >= 29
            ? "O app entra na rede certa na hora de usar. O Android pergunta: toque em CONECTAR.\n\n"
                + "Desmarque se a rede do painel tiver senha. Nesse caso, conecte antes pelo Wi-Fi do celular."
            : "Este celular é anterior ao Android 10: conecte antes pelo Wi-Fi do celular."));
        if (Build.VERSION.SDK_INT < 29) { sozinho.setChecked(false); sozinho.setEnabled(false); }
        root.addView(Ui.botao(this, "Abrir o Wi-Fi do celular", Ui.COMUM, new Runnable() { public void run() {
            startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
        }}), Ui.lp(this, 10));

        root.addView(Ui.botao(this, "Salvar", Ui.PRINCIPAL, new Runnable() { public void run() { salvar(novo); } }), Ui.lp(this, 28));
        if (!novo && !p.primeiro()) root.addView(Ui.botao(this, "Remover este painel", Ui.PERIGO, new Runnable() { public void run() {
            Ui.pergunta(PainelActivity.this, "Remover \"" + p.nome + "\"?", null,
                "As mensagens deste painel saem do celular. O painel em si não muda.", "Remover",
                new Runnable() { public void run() { p.apaga(PainelActivity.this); finish(); } });
        }}), Ui.lp(this, 10));
    }

    private void salvar(boolean novo) {
        String n = nome.getText().toString().trim(), r = rede.getText().toString().trim();
        if (n.isEmpty()) { Ui.aviso(this, "Falta o nome", "Escreva um nome para reconhecer o painel."); return; }
        if (sozinho.isChecked() && r.isEmpty()) {
            Ui.aviso(this, "Falta a rede", "Informe a rede do painel ou desmarque \"Entrar na rede sozinho\".");
            return;
        }
        if (r.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 32) {
            Ui.aviso(this, "Rede inválida", "O nome de uma rede Wi-Fi tem no máximo 32 letras."); return;
        }
        for (Painel o : Painel.todos(this)) if (o.id != p.id) {
            if (o.nome.equalsIgnoreCase(n)) { Ui.aviso(this, "Nome repetido", "Já existe um painel com esse nome."); return; }
            if (!r.isEmpty() && o.rede.equals(r)) {
                Ui.aviso(this, "Rede repetida", "Essa rede já é do painel \"" + o.nome + "\"."); return;
            }
        }
        if (!r.equals(p.rede) && !p.deTestes()) p.copiado = false;     // outra placa: copiar de novo antes de enviar
        p.nome = n; p.rede = r;
        if (Build.VERSION.SDK_INT >= 29) p.sozinho = sozinho.isChecked();
        p.grava(this);
        if (novo) Painel.escolhe(this, p.id);
        finish();
    }

    // ---- procurar redes ----

    private void procurar() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Ui.pergunta(this, "Permissão do Android", null, "Para mostrar as redes Wi-Fi por perto, o Android exige a "
                + "permissão de localização. O app não usa nem guarda onde você está.\n\n"
                + "Se preferir, cancele e digite o nome da rede.", "Continuar", new Runnable() { public void run() {
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
                }});
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 28 && !lm.isLocationEnabled()) {
            Ui.pergunta(this, "Ligue a localização", null, "Com a localização do celular desligada, o Android não mostra as redes.",
                "Abrir ajustes", new Runnable() { public void run() {
                    startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                }});
            return;
        }
        if (ouvinte != null) return;
        final WifiManager w = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (!w.isWifiEnabled()) { Ui.aviso(this, "Wi-Fi desligado", "Ligue o Wi-Fi do celular e procure de novo."); return; }
        espera = new ProgressDialog(this);
        espera.setMessage("Procurando redes...");
        espera.setCancelable(false);
        espera.show();
        ouvinte = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { mostrar(w); } };
        registerReceiver(ouvinte, new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION));
        // o Android limita as buscas: se ele não responder, vale a última lista que ele tem
        w.startScan();
        relogio.postDelayed(new Runnable() { public void run() { mostrar(w); } }, 8000);
    }

    private void para() {
        relogio.removeCallbacksAndMessages(null);
        if (ouvinte != null) { unregisterReceiver(ouvinte); ouvinte = null; }
        if (espera != null) { espera.dismiss(); espera = null; }
    }

    private void mostrar(WifiManager w) {
        if (ouvinte == null) return;
        para();
        TreeSet<String> paineis = new TreeSet<>(), outras = new TreeSet<>();
        try {
            for (ScanResult s : w.getScanResults()) if (s.SSID != null && !s.SSID.isEmpty())
                (s.SSID.toUpperCase(java.util.Locale.US).startsWith("RHX") ? paineis : outras).add(s.SSID);
        } catch (SecurityException e) { Diag.get().line("Sem permissão para ver as redes: " + e.getMessage()); }
        if (paineis.isEmpty() && outras.isEmpty()) {
            Ui.aviso(this, "Nenhuma rede encontrada", "Chegue mais perto do painel e tente de novo, ou digite o nome da rede.");
            return;
        }
        final String[] nomes = (paineis.isEmpty() ? outras : paineis).toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(paineis.isEmpty() ? "Não achei painéis. Outras redes:" : "Painéis por perto")
            .setItems(nomes, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int i) { rede.setText(nomes[i]); }
            }).setNegativeButton("Cancelar", null).show();
    }

    @Override public void onRequestPermissionsResult(int c, String[] q, int[] r) {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) procurar();
        else Ui.aviso(this, "Sem a permissão", "Tudo bem: digite o nome da rede. Ele aparece na lista de Wi-Fi do celular.");
    }

    @Override protected void onDestroy() { para(); super.onDestroy(); }
}
