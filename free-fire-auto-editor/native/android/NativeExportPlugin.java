package com.freefireautoeditor.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.util.Base64;
import android.media.MediaMetadataRetriever;
import android.graphics.Bitmap;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

@CapacitorPlugin(name = "NativeExport")
public class NativeExportPlugin extends Plugin {
    private File inputFile;
    private BroadcastReceiver receiver;
    @Override public void load() {
        super.load();
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                JSObject data = new JSObject();
                String type = intent.getStringExtra("type");
                if (type != null) data.put("type", type);
                data.put("progress", intent.getIntExtra("progress", 0));
                String uri = intent.getStringExtra("uri"), error = intent.getStringExtra("error");
                if (uri != null) data.put("uri", uri); if (error != null) data.put("error", error);
                notifyListeners("exportEvent", data);
            }
        };
        IntentFilter filter = new IntentFilter(getContext().getPackageName() + ".FF_EXPORT_EVENT");
        if (android.os.Build.VERSION.SDK_INT >= 33) getContext().registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else getContext().registerReceiver(receiver, filter);
    }
    @PluginMethod public void beginUpload(PluginCall call) {
        inputFile = new File(getContext().getCacheDir(), "ff-auto-input.mp4");
        try {
            if (inputFile.exists() && !inputFile.delete()) throw new IOException("No se pudo preparar el archivo.");
            if (!inputFile.createNewFile()) throw new IOException("No se pudo crear el archivo temporal.");
            call.resolve();
        } catch (Exception e) { call.reject(e.getMessage()); }
    }
    @PluginMethod public void appendUploadChunk(PluginCall call) {
        if (inputFile == null) { call.reject("Primero prepará el video."); return; }
        String encoded = call.getString("data");
        if (encoded == null) { call.reject("Fragmento vacío."); return; }
        try (FileOutputStream stream = new FileOutputStream(inputFile, true)) {
            stream.write(Base64.decode(encoded, Base64.DEFAULT)); call.resolve();
        } catch (Exception e) { call.reject("No se pudo copiar el video: " + e.getMessage()); }
    }
    @PluginMethod public void scanVideo(PluginCall call) {
        if (inputFile == null || !inputFile.exists() || inputFile.length() == 0) { call.reject("No se recibió el video completo."); return; }
        ExecutorService worker = Executors.newSingleThreadExecutor();
        worker.execute(() -> {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            JSONArray events = new JSONArray();
            try {
                retriever.setDataSource(inputFile.getAbsolutePath());
                String raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                long durationMs = raw == null ? 0 : Long.parseLong(raw);
                long stepMs = 750;
                long lastEvent = -10000;
                for (long t = 0; t < durationMs; t += stepMs) {
                    // Decode directly at analysis size on modern Android. Scaling after
                    // getFrameAtTime wastes memory and CPU on full-resolution screenshots.
                    Bitmap frame;
                    if (android.os.Build.VERSION.SDK_INT >= 27) {
                        frame = retriever.getScaledFrameAtTime(t * 1000,
                            MediaMetadataRetriever.OPTION_CLOSEST, 480, 270);
                    } else {
                        frame = retriever.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST);
                    }
                    if (frame == null) continue;
                    // Keep the kill-notice region only; this bitmap is already small on API 27+.
                    int fw = frame.getWidth(), fh = frame.getHeight();
                    int left = Math.max(0, (int)(fw * 0.06f));
                    int top = Math.max(0, (int)(fh * 0.34f));
                    int cropW = Math.min(fw - left, (int)(fw * 0.88f));
                    int cropH = Math.min(fh - top, (int)(fh * 0.54f));
                    Bitmap small = Bitmap.createBitmap(frame, left, top, cropW, cropH);
                    frame.recycle();
                    Text result = Tasks.await(recognizer.process(InputImage.fromBitmap(small, 0)));
                    small.recycle();
                    String text = result.getText().toLowerCase(java.util.Locale.ROOT)
                        .replace('á','a').replace('é','e').replace('í','i').replace('ó','o').replace('ú','u');
                    boolean down = text.contains("derribado") || text.contains("derrib");
                    boolean eliminated = text.contains("equipo exterminado") || text.contains("eliminado") || text.contains("exterminado");
                    if ((down || eliminated) && t - lastEvent > 1800) {
                        JSONObject event = new JSONObject();
                        event.put("timeMs", t);
                        event.put("kind", eliminated ? "eliminacion" : "derribo");
                        events.put(event);
                        lastEvent = t;
                    }
                }
                JSObject out = new JSObject();
                out.put("events", events);
                call.resolve(out);
            } catch (Exception e) {
                call.reject("No se pudo analizar el texto del juego: " + e.getMessage());
            } finally {
                try { retriever.release(); } catch (Exception ignored) {}
                recognizer.close();
                worker.shutdown();
            }
        });
    }
    @PluginMethod public void startMontage(PluginCall call) {
        if (inputFile == null || !inputFile.exists() || inputFile.length() == 0) { call.reject("No se recibió el video completo."); return; }
        String clipsJson = call.getString("clipsJson");
        if (clipsJson == null || clipsJson.trim().isEmpty()) { call.reject("No se recibieron los recortes."); return; }
        Intent intent = new Intent(getContext(), NativeExportService.class);
        intent.putExtra("inputPath", inputFile.getAbsolutePath()); intent.putExtra("clipsJson", clipsJson);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) getContext().startForegroundService(intent);
            else getContext().startService(intent);
            call.resolve();
        } catch (Exception e) { call.reject("No se pudo iniciar el montaje: " + e.getMessage()); }
    }
    @Override protected void handleOnDestroy() {
        if (receiver != null) { try { getContext().unregisterReceiver(receiver); } catch (Exception ignored) {} }
        super.handleOnDestroy();
    }
}