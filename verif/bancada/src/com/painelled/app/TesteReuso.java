package com.painelled.app;
import java.util.*; import java.nio.file.*;
/** Segue os endereços como a placa: cada mensagem tem que chegar ao próprio desenho, com ou sem reuso. */
class TesteReuso { public static void main(String[] a) throws Exception {
 byte[] cap=Files.readAllBytes(Paths.get("app/assets/molde.bin")), molde=Arrays.copyOfRange(cap,16,cap.length-12);
 Random r=new Random(3); int er=0,n=0,reusos=0;
 for(int k=0;k<1500;k++){ byte[][] des=new byte[1+r.nextInt(3)][]; int[] larg=new int[des.length];
  for(int i=0;i<des.length;i++){larg[i]=8*(1+r.nextInt(30));des[i]=new byte[48*larg[i]/8];r.nextBytes(des[i]);}
  List<Programa.Msg> l=new ArrayList<>(); Programa.Faixa[] fx=new Programa.Faixa[des.length]; for(int i=0;i<fx.length;i++)fx[i]=new Programa.Faixa(larg[i],des[i]); int q=1+r.nextInt(8); int[] qual=new int[q];
  for(int i=0;i<q;i++){int d=qual[i]=r.nextInt(des.length);
   if(r.nextInt(6)==0){qual[i]=-1;Programa.Faixa[] g=new Programa.Faixa[10];for(int j=0;j<10;j++)g[j]=new Programa.Faixa(8,new byte[48]);
    l.add(new Programa.Msg("[hora]","#ff0000",5,null,new Relogio(g,new Programa.Faixa(8,new byte[48]),224),Programa.PARADO,null));continue;}
   l.add(new Programa.Msg("m"+d,"#ff0000",5,r.nextBoolean()?fx[d]:new Programa.Faixa(larg[d],des[d].clone()),19,r.nextBoolean()?null:new Programa.Horario(1+r.nextInt(127),60,600)));}
  byte[] e=Programa.semLimite(molde,l,new byte[8]); int N=Programa.u32(e,12); byte[] m=new byte[N+2]; System.arraycopy(e,16,m,2,N);
  Programa.Partes P=Programa.abrir(Arrays.copyOfRange(m,2,m.length)); int fich=P.json.split("\"LayoutIndex\"",-1).length-1,espF=0; for(int i=0;i<q;i++)if(i==0||l.get(i).faixa==null||l.get(i).faixa!=l.get(i-1).faixa)espF++; if(fich!=espF||!Programa.aplicaChecksum(P.json).equals(P.json)){er++;System.out.println("fichas "+fich+" "+espF);}
  Set<Integer> v=new HashSet<>(); boolean ok=m[0x6d]==q;
  for(int i=0;i<q;i++){int p=Programa.u32(m,0x6e+4*i),area=Programa.u32(m,p+2),inf=Programa.u32(m,area+13),pt=Programa.u32(m,inf+10);
   ok&=(m[p+1]==1)==(l.get(i).horario!=null)&&m[p]==1;
   if(qual[i]<0){ok&=m[area]==3&&Arrays.equals(Arrays.copyOfRange(m,pt,pt+l.get(i).conteudo(pt).length),l.get(i).conteudo(pt));continue;}
   byte[] d=des[qual[i]]; if(!v.add(pt))reusos++; ok&=Programa.u16(m,inf+5)==larg[qual[i]]&&Arrays.equals(Arrays.copyOfRange(m,pt,pt+d.length),d);}
  n++; if(!ok)er++; }
 System.out.println("reuso casos="+n+" reusos="+reusos+" erros="+er); } }
