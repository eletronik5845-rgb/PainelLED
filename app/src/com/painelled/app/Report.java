package com.painelled.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Salva o relatório como arquivo de texto para o usuário compartilhar/enviar. */
final class Report {
    private Report() {}

    /** Grava em Downloads (Android 10 ou mais novo). Devolve o endereço para compartilhar, ou null. */
    static Uri salva(Context ctx, String name, String mime, byte[] data) {
        ContentResolver cr = ctx.getContentResolver();
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
        cv.put(MediaStore.Downloads.MIME_TYPE, mime);
        Uri uri = null;
        try {
            uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            try (OutputStream os = cr.openOutputStream(uri)) { os.write(data); }
            return uri;
        } catch (Throwable t) {
            Diag.get().line("Não consegui salvar em Downloads: " + t);
            if (uri != null) try { cr.delete(uri, null, null); } catch (Throwable ignored) {}
            return null;
        }
    }

    /** Salva bytes (ex.: backup do painel) em Downloads. Devolve o caminho/urizinha mostrável, ou null. */
    static String saveBytesToDownloads(Context ctx, String name, String mime, byte[] data) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                if (salva(ctx, name, mime, data) != null) return "Download/" + name;
            } else {
                File dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (dir != null) {
                    File f = new File(dir, name);
                    FileOutputStream fos = new FileOutputStream(f);
                    fos.write(data); fos.close();
                    return f.getAbsolutePath();
                }
            }
        } catch (Throwable t) {
            Diag.get().line("Não consegui salvar o backup: " + t);
        }
        return null;
    }

    static Uri saveToDownloads(Context ctx, String text) {
        String name = "painelled-relatorio-"
            + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".txt";
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver cr = ctx.getContentResolver();
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                cv.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
                Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    OutputStream os = cr.openOutputStream(uri);
                    if (os != null) { os.write(text.getBytes("UTF-8")); os.close(); }
                    return uri;
                }
            } else {
                File dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (dir != null) {
                    File f = new File(dir, name);
                    FileOutputStream fos = new FileOutputStream(f);
                    fos.write(text.getBytes("UTF-8")); fos.close();
                    Diag.get().line("Relatório salvo em: " + f.getAbsolutePath());
                }
            }
        } catch (Throwable t) {
            Diag.get().line("Não consegui salvar o arquivo do relatório: " + t);
        }
        return null;
    }
}
