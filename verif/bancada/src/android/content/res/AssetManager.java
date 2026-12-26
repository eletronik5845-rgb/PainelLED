package android.content.res;
/** Lê os arquivos do app direto da pasta. Sem a pasta particular/, a cópia a restaurar é o próprio molde. */
public class AssetManager { public java.io.InputStream open(String n) throws java.io.IOException {
 java.io.File f=new java.io.File("particular/"+n);
 if(!f.exists())f=new java.io.File("app/assets/"+(n.equals("restauracao.bin")?"molde.bin":n));
 return new java.io.FileInputStream(f); } }
