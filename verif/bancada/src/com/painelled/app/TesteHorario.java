package com.painelled.app;
import java.util.*; import java.nio.file.*;
class TesteHorario { static int er=0,n=0;
 static void ok(String q,boolean b){n++;if(!b){er++;System.out.println("ERRO "+q);}}
 static String hx(byte[] m,int o,int k){StringBuilder z=new StringBuilder();for(int i=0;i<k;i++)z.append(String.format("%02X",m[o+i]));return z.toString();}
 public static void main(String[] a) throws Exception {
  byte[] cap=Files.readAllBytes(Paths.get("app/assets/molde.bin")); byte[] molde=Arrays.copyOfRange(cap,16,cap.length-12);
  int st=40; List<Programa.Msg> l=new ArrayList<>(); String[] esp=new String[4];
  for(int k=0;k<4;k++){byte[] p=new byte[48*st];Arrays.fill(p,(byte)(k+1));
   Programa.Horario h=k==0?null:k==1?new Programa.Horario(0x1f,480,720):k==2?new Programa.Horario(0x60,1080,1440):new Programa.Horario(1,0,1);
   l.add(new Programa.Msg("m"+k,"#ff0000",5,new Programa.Faixa(320,p),k%2==0?1:0x13,h));}
  esp[1]="F8"+"14140101"+"14633 01F".substring(0,0)+"14630C1F"+"080000"+"0B3B3B"; esp[2]="06"+"14140101"+"14630C1F"+"120000"+"173B3B"; esp[3]="80"+"14140101"+"14630C1F"+"000000"+"00003B";
  byte[] e=Programa.montar(molde,l,new byte[8]); int N=Programa.u32(e,12); byte[] m=new byte[N+2]; System.arraycopy(e,16,m,2,N);
  ok("tamanho",e.length==16+N+12&&Programa.u32(m,0x11)==N); ok("qtd",m[0x6d]==4);
  int prox=0x6e+16;
  for(int k=0;k<4;k++){int q=Programa.u32(m,0x6e+4*k); ok("ponteiro "+k,q==prox); int h=k==0?0:15; ok("modo "+k,m[q]==1&&m[q+1]==(h>0?1:0));
   if(h>0){String z=hx(m,q+25,15);ok("horario "+k+" "+z,z.equals(esp[k]));System.out.println("  "+k+": "+z);}
   int ar=Programa.u32(m,q+2); ok("area "+k,ar==q+25+h&&m[ar]==1&&Programa.u16(m,ar+1)==320); int inf=Programa.u32(m,ar+13); ok("info "+k,inf==ar+30&&m[inf]==(k%2==0?1:0x13));
   int pt=Programa.u32(m,inf+10); ok("pontos "+k,pt==inf+14); for(int i=0;i<1920;i++)if(m[pt+i]!=k+1){ok("conteudo "+k,false);break;} prox=pt+1920;}
  ok("ficha ptr",Programa.u32(m,0x21)==prox);
  Programa.Partes p=Programa.abrir(Arrays.copyOfRange(m,2,m.length)); for(String s:p.json.split("\n"))if(s.contains("para")&&s.contains("0-0-0-R)H(X-0-0-0"))System.out.println(s.trim());
  ok("checksum",Programa.aplicaChecksum(p.json).equals(p.json));
  while(true){l.add(l.get(1));try{Programa.montar(molde,l,new byte[8]);}catch(Programa.TextoLongo t){System.out.println("limite: cabem "+(l.size()-1)+" mensagens curtas");break;}}
  for(int[] r:new int[][]{{0,1,2},{1,5,5},{1,-1,5},{1,5,1441},{128,1,2}})try{new Programa.Horario(r[0],r[1],r[2]);ok("aceitou ruim",false);}catch(IllegalArgumentException x){n++;}
  System.out.println("casos="+n+" erros="+er);
 }}
