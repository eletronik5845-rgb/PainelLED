package com.painelled.app;
import java.io.*; import java.net.*; import java.util.*;
class Teste { static int porta; static String modo; static byte[] cap, mem=new byte[65536], recebido; static int cabecalhos, stage;
 static byte[] h(String s){s=s.replace(" ","");byte[] o=new byte[s.length()/2];for(int i=0;i<o.length;i++)o[i]=(byte)Integer.parseInt(s.substring(2*i,2*i+2),16);return o;}
 static void placa(Socket s){ try{ DataInputStream in=new DataInputStream(s.getInputStream()); OutputStream o=s.getOutputStream();
  while(true){ byte[] p=new byte[7]; in.readFully(p); int c=p[6]&255;
   if(c==0xff){in.readFully(new byte[1]); o.write(h("aa55aa55000059a00853a89301e7ae730a04"));}
   else if(c==0x89){in.readFully(new byte[19]); if(modo.equals("senha"))o.write(h("aa55aa55000059aa04")); else if(++stage%6!=0){o.write(h("aa55aa55000059a304"));} else o.write(h("aa55aa55000059a108bb9a66914fe265ea04"));}
   else if(c==0x0e){byte[] q=new byte[2];in.readFully(q);o.write(h("a500a5000e0"+q[0]+"8800"));}
   else if(c==0x82){in.readFully(new byte[1]);byte[] r=Arrays.copyOfRange(cap,16+0x2b,16+0x2b+64); if(modo.equals("outro"))r[6]=(byte)0x80; o.write(r);}
   else if(c==0xac){byte[] q=new byte[10];in.readFully(q);int a=new DataInputStream(new ByteArrayInputStream(q,1,4)).readInt(),l=new DataInputStream(new ByteArrayInputStream(q,5,4)).readInt();
     ByteArrayOutputStream b=new ByteArrayOutputStream();b.write(h("a5005a"));b.write(q,1,8);b.write(mem,a,l);b.write(new byte[4]);b.write(h("a500a500ac018800"));o.write(b.toByteArray());}
   else if(c==0x78){byte[] q=new byte[9];in.readFully(q);cabecalhos++; int n=((q[7]&255)<<8)|(q[8]&255); if(modo.equals("semE1"))continue; Thread.sleep(1200);o.write(0xe1);
     recebido=new byte[n+12];in.readFully(recebido);System.arraycopy(recebido,0,mem,2,n);o.write(0x88);}
   else if(c==0x07||c==0x0d){byte[] q=new byte[c==7?8:10];in.readFully(q); StringBuilder z=new StringBuilder(); for(byte x:q)z.append(String.format("%02X ",x)); System.out.println("  placa recebeu "+String.format("%02X",c)+" "+z);
     boolean nao=modo.equals(c==7?"horanao":"agendanao"); if(modo.equals("agendamuda")&&c==0x0d)continue; o.write(h("a500a500"+(c==7?"07":"0d")+"01"+(nao?"aa":"88")+"00"));}
   else System.out.println("  comando inesperado "+c);
   o.flush(); } }catch(EOFException e){}catch(Exception e){System.out.println("  placa: "+e);} finally{try{s.close();}catch(Exception e){}} }
 public static void main(String[] a) throws Exception{ cap=java.nio.file.Files.readAllBytes(new File(new File("particular/restauracao.bin").exists()?"particular/restauracao.bin":"app/assets/molde.bin").toPath());
  ServerSocket ss=new ServerSocket(0);porta=ss.getLocalPort(); Thread t=new Thread(()->{while(true)try{Socket s=ss.accept();new Thread(()->placa(s)).start();}catch(Exception e){}});t.setDaemon(true);t.start();
  for(String m:a){ modo=m;recebido=null;cabecalhos=0;stage=0; System.out.println("== "+m);
   var l=new java.util.concurrent.CountDownLatch(1); Restaurar.Callback cb=(ok,r)->{System.out.println("RESULTADO "+ok+": "+r.replace("\n"," "));l.countDown();};
   Control.Callback cc=(ok,r)->{System.out.println("RESULTADO "+ok+": "+r.replace("\n"," "));l.countDown();}; var cx=new android.content.Context(); System.setProperty("x","1");
   if(modo.startsWith("hora")||modo.equals("senhahora")){Control.clock(cx,"teste",cc);l.await();continue;}
   if(modo.startsWith("agenda")){Control.schedule(cx,"teste",cc,new int[][]{{19*60,22*60+30},{8*60,18*60}});l.await();continue;}
   if(modo.equals("apagar")){Control.schedule(cx,"teste",cc);l.await();continue;}
   if(modo.startsWith("msg")){ System.arraycopy(cap,16,mem,2,cap.length-28); int w=modo.equals("msglonga")?3000:320; if(modo.equals("msgruim"))mem[1000]^=1; byte[] px=new byte[48*((w+7)/8)]; Arrays.fill(px,0,40,(byte)0xA5);
     Restaurar.enviar(new android.content.Context(),"teste",List.of(new Programa.Msg("Promoção \"à vista\"","#00ff00",3,new Programa.Faixa(w,px),modo.equals("msgpisca")?0:modo.equals("msgparado")?1:19)),cb);} else Restaurar.run(new android.content.Context(),"teste",cb); l.await();
   if(recebido!=null){ java.nio.file.Files.write(java.nio.file.Paths.get("verif/bancada/"+m+".bin"),recebido); }
   System.out.println("cabecalhos="+cabecalhos+" identico="+(recebido!=null&&Arrays.equals(recebido,Arrays.copyOfRange(cap,16,cap.length)))); }
  System.exit(0);} }
