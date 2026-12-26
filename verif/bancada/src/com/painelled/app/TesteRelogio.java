package com.painelled.app;
import java.util.*; import java.nio.file.*;
/** Lê o envio de volta como a placa leria: só segue ponteiros e confere limites. */
class TesteRelogio { static int er=0,n=0; static byte[] m; static boolean[] lido;
 static void ok(String q,boolean b){n++;if(!b){er++;System.out.println("ERRO "+q);}}
 static int g16(int o){lido[o]=lido[o+1]=true;return Programa.u16(m,o);} static int g32(int o){return g16(o)<<16|g16(o+2);}
 static Programa.Faixa rnd(Random r,int w){int st=(w+7)/8;byte[] p=new byte[48*st];for(int y=0;y<48;y++)for(int x=0;x<w;x++)if(r.nextInt(3)==0)p[y*st+x/8]|=(byte)(0x80>>(x&7));return new Programa.Faixa(w,p);}
 public static void main(String[] a) throws Exception {
  byte[] cap=Files.readAllBytes(Paths.get("app/assets/molde.bin")), molde=Arrays.copyOfRange(cap,16,cap.length-12);
  Random r=new Random(7);
  for(int caso=0;caso<200;caso++){
   boolean lado=caso%2==1, hor=r.nextBoolean(); int wd=4+r.nextInt(10), wp=2+r.nextInt(4);
   Programa.Faixa dp=rnd(r,wp); Programa.Faixa[] d=new Programa.Faixa[10]; for(int i=0;i<10;i++)d[i]=rnd(r,wd);
   int c=4*wd+wp, tot=320, x0=(96-c)/2+(lado?224:0);
   Relogio R=new Relogio(d,dp,x0); ok("largura",R.largura()==c);
   Programa.Faixa simples=rnd(r,320); Programa.Msg s0=new Programa.Msg("a","#ff0000",5,simples);
   int vel=1+r.nextInt(8);
   Programa.Msg x=new Programa.Msg("b [hora]","#00ff00",vel,null,R,1,hor?new Programa.Horario(0x1f,480,720):null);
   byte[] e=Programa.montar(molde,Arrays.asList(s0,x,s0),new byte[8]); int N=Programa.u32(e,12); m=new byte[N+2]; System.arraycopy(e,16,m,2,N); lido=new boolean[N+2];
   int q=Programa.u32(m,0x6e+4), fim=Programa.u32(m,0x6e+8), area=Programa.u32(m,q+2);
   ok("horario",m[q+1]==(hor?1:0)&&area==q+25+(hor?15:0)); ok("tipo de área",m[area]==3); int inf=Programa.u32(m,area+13); ok("info",inf==area+30);
   ok("efeito",m[inf]==2&&m[inf+1]==1&&m[inf+2]==0&&Programa.u16(m,inf+3)==0); ok("medidas",Programa.u16(m,inf+5)==c&&Programa.u16(m,inf+7)==16);
   int b=Programa.u32(m,inf+10); ok("bloco",b==inf+14);
   ok("fuso",g16(b)==0); int q2=g16(b+2); ok("peças",q2==5);
   int H=r.nextInt(24),M=r.nextInt(60),st=(tot+7)/8; byte[] tela=new byte[48*st];
   for(int i=0;i<q2;i++){int o=b+4+12*i,px=g16(o),py=g16(o+2),pw=g16(o+4),ph=g16(o+6),pp=g32(o+8);
    ok("zero",g16(pp)==0); ok("na janela visível",px>=(lado?224:0)&&px+pw<=(lado?320:96)); int tipo=g16(pp+2),conj=g32(pp+4),qt=g16(conj); ok("tipo/qtd",tipo==0?qt==1:qt==10&&(tipo==10||tipo==11||tipo==15||tipo==16));
    int v=tipo==0?0:tipo==10?H/10:tipo==11?H%10:tipo==15?M/10:M%10; for(int z=0;z<qt;z++){int im=g32(conj+2+4*z),iw=g16(im),ih=g16(im+2); ok("img",iw==pw&&ih==ph&&g32(im+4)==0&&py==0&&ih==16);
     int s=(iw+7)/8; for(int y=0;y<48;y++)for(int xx=0;xx<s;xx++)lido[im+8+y*s+xx]=true;
     ok("dentro",px+iw<=tot&&im+8+48*s<=fim);
     if(z==v)for(int y=0;y<48;y++)for(int xx=0;xx<iw;xx++)if((m[im+8+y*s+xx/8]&(0x80>>(xx&7)))!=0)tela[y*st+(px+xx)/8]|=(byte)(0x80>>((px+xx)&7));}}
   ok("igual à prévia",Arrays.equals(tela,R.faixa(H,M).pontos));
   boolean todo=true; for(int i=b;i<fim;i++)todo&=lido[i]; ok("sem sobra nem buraco",todo);
   int f=Programa.u32(m,Programa.u32(m,fim+2)+13); ok("mensagem seguinte intacta",Arrays.equals(Arrays.copyOfRange(m,Programa.u32(m,f+10),Programa.u32(m,f+10)+1920),simples.pontos));
   Programa.abrir(Arrays.copyOfRange(m,2,m.length));
  }
  System.out.println("casos="+n+" erros="+er);
 }}
