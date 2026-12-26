package android.content;
public class Context { public static final String CONNECTIVITY_SERVICE="c";
 public Context getApplicationContext(){return this;} public Object getSystemService(String s){return null;}
 public android.content.res.AssetManager getAssets(){return new android.content.res.AssetManager();} }
