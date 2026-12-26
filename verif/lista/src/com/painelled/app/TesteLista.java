package com.painelled.app;
import org.json.*;
/** Roda no celular (app_process): ida e volta do arquivo e recusa de arquivos ruins. */
public class TesteLista {
    static int ok, ruim;
    static void ve(String n, boolean b) { if (b) ok++; else { ruim++; System.out.println("FALHA " + n); } }
    static String tenta(String s) throws Exception { return tenta(s.getBytes("UTF-8")); }
    static String tenta(byte[] b) { try { Lista.abre(b); return null; } catch (Lista.Recusa e) { return e.getMessage(); } }
    public static void main(String[] a) throws Exception {
        java.util.Random r = new java.util.Random(7);
        int[] ef = {0, 1, 19};
        for (int k = 0; k < 500; k++) {
            Lista l = new Lista(); l.painel = "Loja \"ação\" 😀"; l.hora = new Mensagem(); l.hora.hora = true; l.horaLigada = r.nextBoolean();
            for (int i = r.nextInt(15); i > 0; i--) {
                Mensagem m = new Mensagem();
                m.texto = "HORÁRIO \\ \"ç\" \n" + r.nextInt(); m.cor = String.format("#%06x", r.nextInt(1 << 24));
                m.altura = 6 + r.nextInt(11); m.posicao = r.nextInt(101) - 1; m.efeito = ef[r.nextInt(3)];
                m.velocidade = 1 + r.nextInt(8); m.fonte = r.nextInt(8); m.envia = r.nextBoolean(); m.temHorario = r.nextBoolean();
                m.segundo = r.nextBoolean(); m.dias = r.nextInt(128); m.ini = r.nextInt(1440); m.fim = r.nextInt(1440);
                m.ini2 = r.nextInt(1440); m.fim2 = r.nextInt(1440); m.outroLado = r.nextBoolean();
                l.mensagens.add(m);
            }
            byte[] b = l.arquivo();
            ve("ida e volta " + k, java.util.Arrays.equals(b, Lista.abre(b).arquivo()));
            if (k < 40) for (int c = 0; c < b.length - 1; c += 97) ve("cortado", tenta(java.util.Arrays.copyOf(b, c)) != null);
        }
        Lista l = new Lista(); l.hora = new Mensagem(); l.mensagens.add(new Mensagem());
        String bom = new String(l.arquivo(), "UTF-8");
        ve("bom", tenta(bom) == null); ve("BOM", tenta("\uFEFF" + bom) == null);
        ve("vazio", tenta("") != null); ve("texto", tenta("oi") != null); ve("outro json", tenta("{}") != null);
        ve("versão nova", tenta(new JSONObject(bom).put("versao", 2).toString()).contains("mais nova"));
        Object[][] mau = {{"altura", 0}, {"altura", 17}, {"efeito", 7}, {"cor", "verde"}, {"fonte", 99}, {"fonte", -1}, {"vel", 0}, {"vel", 9},
            {"dias", 128}, {"ini", -1}, {"fim", 1440}, {"ini2", 9999}, {"fim2", -5}, {"posicao", -2}, {"hora", true}, {"texto", new String(new char[2001])}};
        for (Object[] m : mau) {
            JSONObject o = new JSONObject(bom); o.getJSONArray("mensagens").getJSONObject(0).put((String) m[0], m[1]);
            ve(m[0] + "=" + m[1], tenta(o.toString()) != null);
        }
        byte[] lixo = new byte[5000]; r.nextBytes(lixo); ve("lixo", tenta(lixo) != null);
        System.out.println("ok " + ok + " falhas " + ruim);
    }
}
