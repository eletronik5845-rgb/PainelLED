package com.painelled.app;
import java.util.*; import java.nio.file.*;
class TestePeriodo { static int er=0,n=0;
 static void ok(String q,boolean b){n++;if(!b){er++;if(er<9)System.out.println("ERRO "+q);}}
 /** o que a placa faz com os horários: minuto da semana -> quantas cópias valem */
 static int[] semana(List<Programa.Horario> l){int[] s=new int[10080];for(Programa.Horario h:l){byte[] b=h.bytes();
  for(int d=0;d<7;d++)if((b[0]&(0x80>>d))!=0)for(int t=(b[9]*60+b[10]);t<=b[12]*60+b[13];t++)s[d*1440+t]++;}return s;}
 static int[] esperado(int dias,int[]... ps){int[] s=new int[10080];for(int[] p:ps){int dur=((p[1]-p[0]+1440)%1440);if(dur==0)dur=1440;
  for(int d=0;d<7;d++)if((dias>>d&1)!=0)for(int k=0;k<dur;k++)s[(d*1440+p[0]+k)%10080]++;}return s;}
 public static void main(String[] a) throws Exception {
  int[][] c={{0x1f,480,720,810,1080},{0x7f,480,720,720,1080},{0x20,480,720,1320,120},{0x40,1080,0,60,300},{1,0,1,1439,0}};
  for(int[] x:c){List<Programa.Horario> l=Programa.Horario.periodo(x[0],x[1],x[2]);l.addAll(Programa.Horario.periodo(x[0],x[3],x[4]));
   ok("semana "+Arrays.toString(x),Arrays.equals(semana(l),esperado(x[0],new int[]{x[1],x[2]},new int[]{x[3],x[4]})));
   ok("separados "+Arrays.toString(x),!Programa.Horario.misturam(x[1],x[2],x[3],x[4]));}
  Random r=new Random(7);
  for(int k=0;k<3000;k++){int[] p={r.nextInt(1440),r.nextInt(1440)},q={r.nextInt(1440),r.nextInt(1440)};if(p[0]==p[1]||q[0]==q[1])continue;
   int m=0;for(int v:esperado(0x7f,p,q))m=Math.max(m,v); ok("mistura",Programa.Horario.misturam(p[0],p[1],q[0],q[1])==(m>1));
   int dd=1+r.nextInt(127);ok("aleat",Arrays.equals(semana(Programa.Horario.periodo(dd,p[0],p[1])),esperado(dd,p)));}
  // manhã+tarde "ABERTO" e almoço "FECHADO": envio completo, relido da imagem
  byte[] cap=Files.readAllBytes(Paths.get("app/assets/molde.bin")); byte[] molde=Arrays.copyOfRange(cap,16,cap.length-12);
  List<Programa.Msg> l=new ArrayList<>(); byte[] A=new byte[1920],F=new byte[1920];Arrays.fill(A,(byte)0x11);Arrays.fill(F,(byte)0x22);
  for(int[] p:new int[][]{{480,720},{810,1080}})for(Programa.Horario h:Programa.Horario.periodo(0x1f,p[0],p[1]))l.add(new Programa.Msg("ABERTO","#00ff00",5,new Programa.Faixa(320,A),0x13,h));
  for(Programa.Horario h:Programa.Horario.periodo(0x1f,720,810))l.add(new Programa.Msg("FECHADO","#ff0000",5,new Programa.Faixa(320,F),0x13,h));
  byte[] e=Programa.montar(molde,l,new byte[8]);int N=Programa.u32(e,12);byte[] m=new byte[N+2];System.arraycopy(e,16,m,2,N);
  Programa.abrir(Arrays.copyOfRange(m,2,m.length)); ok("3 no envio",m[0x6d]==3);
  for(int[] t:new int[][]{{479,0},{480,0x11},{719,0x11},{720,0x22},{809,0x22},{810,0x11},{1079,0x11},{1080,0}}){int v=0;
   for(int k=0;k<3;k++){int q=Programa.u32(m,0x6e+4*k),h=q+25;int i=m[h+9]*60+m[h+10],f=m[h+12]*60+m[h+13];int pt=Programa.u32(m,Programa.u32(m,Programa.u32(m,q+2)+13)+10);if(t[0]>=i&&t[0]<=f)v+=m[pt];}
   ok("às "+t[0]+" -> "+v,v==t[1]);}
  System.out.println("periodo casos="+n+" erros="+er);
 }}
