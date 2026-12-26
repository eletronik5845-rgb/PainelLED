package com.painelled.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Um painel cadastrado. Todas as placas usam o mesmo endereço, então o que distingue um
 * painel do outro é a rede Wi-Fi que ele cria. Mensagens, hora e agenda são de cada painel.
 */
final class Painel {
    /** O primeiro painel: sempre existe e não pode ser removido. */
    static final int PRIMEIRO = 1;

    int id;
    String nome = "", rede = "";
    boolean sozinho = true;      // o app entra na rede do painel sem ir às configurações
    boolean copiado = false;     // já existe cópia do conteúdo original

    /**
     * Nome e rede do painel de testes de quem monta o app (arquivo particular/painel.txt, que
     * não é publicado). null na versão pública: aí não há painel de testes nem o que restaurar.
     */
    private static String[] particular;

    static void prepara(Context c) {
        try (java.io.InputStream is = c.getAssets().open("painel.txt")) {
            byte[] b = new byte[200];
            String[] s = new String(b, 0, Math.max(0, is.read(b)), "UTF-8").split("\r?\n");
            if (s.length >= 2) particular = s;
        } catch (java.io.IOException semParticular) { particular = null; }
    }

    boolean primeiro() { return id == PRIMEIRO; }

    /** É o painel de testes, que tem uma cópia dentro do app e pode ser restaurado? */
    boolean deTestes() { return primeiro() && particular != null; }

    /** O app entra sozinho na rede? (precisa do Android 10 e do nome da rede) */
    boolean automatico() { return sozinho && !rede.isEmpty() && android.os.Build.VERSION.SDK_INT >= 29; }

    /** Guarda separada por painel. O primeiro continua com os nomes antigos: nada a migrar. */
    static SharedPreferences prefs(Context c, String nome) {
        int id = atual(c).id;
        return c.getSharedPreferences(id == PRIMEIRO ? nome : nome + "_" + id, 0);
    }

    static List<Painel> todos(Context c) {
        List<Painel> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(guarda(c).getString("lista", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Painel p = new Painel();
                p.id = o.getInt("id"); p.nome = o.optString("nome"); p.rede = o.optString("rede");
                p.sozinho = o.optBoolean("sozinho", true); p.copiado = o.optBoolean("copiado", false);
                l.add(p);
            }
        } catch (Exception e) { Diag.get().line("Lista de painéis ilegível: " + e); }
        for (Painel p : l) if (p.primeiro()) return l;
        Painel t = new Painel();
        t.id = PRIMEIRO; t.nome = "Meu painel";
        if (particular != null) { t.nome = particular[0]; t.rede = particular[1]; t.copiado = true; }
        l.add(0, t);
        return l;
    }

    static Painel atual(Context c) {
        List<Painel> l = todos(c);
        int id = guarda(c).getInt("atual", PRIMEIRO);
        for (Painel p : l) if (p.id == id) return p;
        return l.get(0);
    }

    static Painel busca(Context c, int id) {
        for (Painel p : todos(c)) if (p.id == id) return p;
        return null;
    }

    static void escolhe(Context c, int id) { guarda(c).edit().putInt("atual", id).apply(); }

    /** Guarda o painel; id 0 = novo (recebe um número que nunca foi usado). */
    void grava(Context c) {
        List<Painel> l = todos(c);
        if (id == 0) {
            id = Math.max(PRIMEIRO, guarda(c).getInt("ultimo", PRIMEIRO)) + 1;
            guarda(c).edit().putInt("ultimo", id).apply();
            l.add(this);
        } else for (int i = 0; i < l.size(); i++) if (l.get(i).id == id) l.set(i, this);
        salva(c, l);
    }

    void apaga(Context c) {
        if (primeiro()) return;
        List<Painel> l = todos(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id == id) l.remove(i);
        salva(c, l);
        c.getSharedPreferences("mensagens_" + id, 0).edit().clear().apply();
        c.getSharedPreferences("agenda_" + id, 0).edit().clear().apply();
    }

    private static void salva(Context c, List<Painel> l) {
        JSONArray a = new JSONArray();
        try {
            for (Painel p : l) a.put(new JSONObject().put("id", p.id).put("nome", p.nome).put("rede", p.rede)
                .put("sozinho", p.sozinho).put("copiado", p.copiado));
        } catch (Exception e) { throw new IllegalStateException(e); }
        guarda(c).edit().putString("lista", a.toString()).apply();
    }

    private static SharedPreferences guarda(Context c) { return c.getSharedPreferences("paineis", 0); }
}
