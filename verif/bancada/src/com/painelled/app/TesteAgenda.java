package com.painelled.app;
import java.util.*;
class TesteAgenda { static int er=0,n=0;
 static void eq(String nome,byte[] f,String q){n++;StringBuilder z=new StringBuilder();for(byte b:f)z.append(String.format("%02X",b));q="AA55AA550000"+q.replace(" ","")+"04";if(!z.toString().equals(q)){er++;System.out.println("ERRO "+nome+" "+z+" != "+q);}}
 static void ruim(String nome,int[]... f){n++;try{Protocol.schedule(f);er++;System.out.println("ERRO aceitou "+nome);}catch(IllegalArgumentException e){System.out.println("recusa "+nome+": "+e.getMessage());}}
 public static void main(String[] a){
  eq("uma",Protocol.schedule(new int[]{480,1080}),"0D 08 00 12 00 FF FF FF FF 08");
  eq("vazia",Protocol.schedule(),"0D FFFFFFFFFFFFFFFFFF");
  eq("duas",Protocol.schedule(new int[]{480,1080},new int[]{1140,1350}),"0D 0800 1200 1300 161E 0A");
  eq("ordem trocada",Protocol.schedule(new int[]{1140,1350},new int[]{480,1080}),"0D 0800 1200 1300 161E 0A");
  eq("meia-noite",Protocol.schedule(new int[]{1080,120}),"0D 0200 1200 FFFFFFFF 04");
  eq("meia-noite+dia",Protocol.schedule(new int[]{1080,120},new int[]{480,720}),"0D 0200 0800 0C00 1200 05");
  ruim("iguais",new int[]{480,480}); ruim("encosta",new int[]{480,720},new int[]{720,1080}); ruim("cruza",new int[]{480,1080},new int[]{600,1200});
  ruim("dentro",new int[]{480,1080},new int[]{600,700}); ruim("repetida",new int[]{480,1080},new int[]{480,1080}); ruim("noite cruza",new int[]{1080,480},new int[]{420,600}); ruim("fora",new int[]{480,1440});
  eq("hora",Protocol.setClock(new GregorianCalendar(2026,11,27,14,5,9)),"07 09 05 0E 1B 0C 00 1A");
  eq("sabado",Protocol.setClock(new GregorianCalendar(2027,0,2,0,0,0)),"07 00 00 00 02 01 06 1B");
  System.out.println("casos="+n+" erros="+er); } }
