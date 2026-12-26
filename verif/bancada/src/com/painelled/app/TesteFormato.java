package com.painelled.app;
import java.util.*; import java.nio.file.*;
class TesteFormato { public static void main(String[] a) throws Exception {
 byte[] cap=Files.readAllBytes(Paths.get("particular/restauracao.bin")); int n=cap.length-28;
 byte[] img=Arrays.copyOfRange(cap,16,16+n), m=new byte[n+2]; System.arraycopy(img,0,m,2,n);
 Programa.Partes p=Programa.abrir(img); List<Programa.Msg> l=new ArrayList<>();
 for(int k=0;k<m[0x6d];k++){int q=Programa.u32(m,0x6e+4*k),w=Programa.u16(m,q+60),b=Programa.u32(m,q+65);
  l.add(new Programa.Msg("","",m[q+56]-1,new Programa.Faixa(w,Arrays.copyOfRange(m,b,b+48*((w+7)/8)))));}
 byte[] e=Programa.juntar(p,p.json,l,Arrays.copyOfRange(cap,16+n,24+n));
 System.out.println("envio original refeito identico: "+Arrays.equals(e,cap)+" ("+e.length+" bytes)");
 System.out.println("checksum da ficha identico: "+Programa.aplicaChecksum(p.json).equals(p.json));
 System.out.println("ficha da mensagem identica: "+p.json.contains(Programa.mensagemObjeto(new Programa.Msg("FECHADO! ","#ff0000",5,l.get(1).faixa))));
 for(int cut:new int[]{100,5000}){byte[] r=img.clone();r[cut]^=1;try{Programa.abrir(r);System.out.println("ERRO: aceitou corrompido");}catch(Exception x){System.out.println("corrompido recusado: "+x.getMessage());}}
}}
