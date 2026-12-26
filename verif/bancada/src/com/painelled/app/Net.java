package com.painelled.app;
class Net { static volatile String falha; static class Conn{java.net.Socket sock;String host;}
 static Conn connect(android.content.Context c,android.net.ConnectivityManager m,Diag d){ try{Conn x=new Conn();x.sock=new java.net.Socket("127.0.0.1",Teste.porta);return x;}catch(Exception e){return null;} }
 static void unbind(android.net.ConnectivityManager m){} }
