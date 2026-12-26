package com.painelled.app;
class Diag { static Diag I=new Diag(); static Diag get(){return I;} void line(String s){System.out.println("  "+s);} void sent(String w,byte[] b){} void recv(String w,byte[] b,int n){ if(n<20) System.out.println("  <- "+w+": "+Protocol.hex(b)); } }
