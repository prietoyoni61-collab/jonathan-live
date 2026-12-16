package com.freefireautoeditor.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import androidx.media3.effect.Brightness;
import androidx.media3.effect.Contrast;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.RgbAdjustment;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Collections;

public class NativeExportService extends Service {
    private static final String CHANNEL = "ff_auto_export";
    private static final int NOTIFICATION_ID = 7314;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Transformer transformer;
    private ProgressHolder progressHolder;
    private File outputFile;
    private Runnable progressTask;
    private long endMs;

    @Override public void onCreate() {
        super.onCreate();
        createChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        startForeground(NOTIFICATION_ID, notification("Preparando el clip", 0, false));
        String inputPath = intent.getStringExtra("inputPath");
        long startMs = intent.getLongExtra("startMs", 0);
        endMs = intent.getLongExtra("endMs", 0);
        if (inputPath == null || endMs <= startMs) {
            finishWithError("Los datos del video no son válidos.");
            return START_NOT_STICKY;
        }
        File input = new File(inputPath);
        if (!input.exists()) { finishWithError("No se encontró el video de origen."); return START_NOT_STICKY; }
        outputFile = new File(getCacheDir(), "ff-auto-export-" + System.currentTimeMillis() + ".mp4");
        try {
            MediaItem.ClippingConfiguration clipping = new MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(startMs).setEndPositionMs(endMs).build();
            MediaItem media = new MediaItem.Builder().setUri(Uri.fromFile(input))
                .setClippingConfiguration(clipping).build();
            Effects effects = new Effects(Collections.emptyList(), Arrays.<Effect>asList(
                Presentation.createForWidthAndHeight(720, 1280, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP),
                new Brightness(0.025f),
                new Contrast(0.12f),
                new RgbAdjustment.Builder().setRedScale(1.04f).setGreenScale(1.02f).setBlueScale(1.03f).build()
            ));
            EditedMediaItem edited = new EditedMediaItem.Builder(media).setEffects(effects).build();
            transformer = new Transformer.Builder(this)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(new Transformer.Listener() {
                    @Override public void onCompleted(Composition composition, ExportResult result) {
                        publishToGallery();
                    }
                    @Override public void onError(Composition composition, ExportResult result, ExportException exception) {
                        finishWithError(exception.getMessage() == null ? "Falló la exportación del video." : exception.getMessage());
                    }
                }).build();
            progressHolder = new ProgressHolder();
            transformer.start(edited, outputFile.getAbsolutePath());
            updateProgress();
        } catch (Exception e) {
            finishWithError(e.getMessage() == null ? "No se pudo iniciar el procesamiento nativo." : e.getMessage());
        }
        return START_NOT_STICKY;
    }

    private void updateProgress() {
        progressTask = new Runnable() {
            @Override public void run() {
                if (transformer == null || progressHolder == null) return;
                try {
                    int state = transformer.getProgress(progressHolder);
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        int p = Math.max(0, Math.min(99, progressHolder.progress));
                        sendEvent("progress", p, null, null);
                        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(
                            NOTIFICATION_ID, notification("Exportando clip", p, true));
                    }
                    handler.postDelayed(this, 650);
                } catch (Exception ignored) { handler.postDelayed(this, 1000); }
            }
        };
        handler.post(progressTask);
    }

    private void publishToGallery() {
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Video.Media.DISPLAY_NAME, "FF-Auto-Clip-" + System.currentTimeMillis() + ".mp4");
            values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            if (Build.VERSION.SDK_INT >= 29) {
                values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/FF Auto Editor");
                values.put(MediaStore.Video.Media.IS_PENDING, 1);
            }
            Uri collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
            Uri saved = getContentResolver().insert(collection, values);
            if (saved == null) throw new Exception("Android no permitió guardar el video en la galería.");
            try (FileInputStream in = new FileInputStream(outputFile);
                 OutputStream out = getContentResolver().openOutputStream(saved)) {
                if (out == null) throw new Exception("No se pudo abrir el destino de guardado.");
                byte[] buffer = new byte[1024 * 1024];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                out.flush();
            }
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.Video.Media.IS_PENDING, 0);
                getContentResolver().update(saved, ready, null, null);
            }
            sendEvent("completed", 100, saved.toString(), null);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(
                NOTIFICATION_ID, notification("Clip guardado en la galería", 100, false));
            if (outputFile.exists()) outputFile.delete();
            stopForeground(false);
            stopSelf();
        } catch (Exception e) {
            finishWithError(e.getMessage() == null ? "No se pudo guardar el clip." : e.getMessage());
        }
    }

    private void finishWithError(String message) {
        sendEvent("error", 0, null, message);
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(
            NOTIFICATION_ID, notification("No se pudo exportar el clip", 0, false));
        stopForeground(false);
        stopSelf();
    }

    private void sendEvent(String type, int progress, String uri, String error) {
        Intent event = new Intent(getPackageName() + ".FF_EXPORT_EVENT");
        event.setPackage(getPackageName());
        event.putExtra("type", type);
        event.putExtra("progress", progress);
        if (uri != null) event.putExtra("uri", uri);
        if (error != null) event.putExtra("error", error);
        sendBroadcast(event);
    }

    private Notification notification(String text, int progress, boolean ongoing) {
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(getApplicationInfo().icon)
            .setContentTitle("FF Auto Editor")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setPriority(NotificationCompat.PRIORITY_LOW);
        if (ongoing) builder.setProgress(100, progress, false);
        return builder.build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Exportación de videos", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Progreso de exportación de clips");
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }

    @Override public void onDestroy() {
        if (progressTask != null) handler.removeCallbacks(progressTask);
        super.onDestroy();
    }

    @Nullable @Override public IBinder onBind(Intent intent) { return null; }
}
