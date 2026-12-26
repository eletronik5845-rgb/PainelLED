package com.painelled.app;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.net.ConnectivityManager;
import android.os.Bundle;

/** Quando o app sai da frente, devolve o Wi-Fi do celular à rede normal. */
public class App extends Application implements Application.ActivityLifecycleCallbacks {
    private int abertas;

    @Override public void onCreate() { super.onCreate(); Painel.prepara(this); registerActivityLifecycleCallbacks(this); }

    public void onActivityStarted(Activity a) { abertas++; Net.naFrente = true; }
    public void onActivityStopped(Activity a) {
        if (--abertas > 0) return;
        Net.naFrente = false;
        Net.soltaSeLivre((ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE));
    }
    public void onActivityCreated(Activity a, Bundle b) {}
    public void onActivityResumed(Activity a) {}
    public void onActivityPaused(Activity a) {}
    public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    public void onActivityDestroyed(Activity a) {}
}
