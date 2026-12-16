package com.freefireautoeditor.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.util.Base64;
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

    @Override
    public void load() {
        super.load();
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                JSObject data = new JSObject();
                String type = intent.getStringExtra("type");
                if (type != null) data.put("type", type);
                data.put("progress", intent.getIntExtra("progress", 0));
                String uri = intent.getStringExtra("uri");
                String error = intent.getStringExtra("error");
                if (uri != null) data.put("uri", uri);
                if (error != null) data.put("error", error);
                notifyListeners("exportEvent", data);
            }
        };
        IntentFilter filter = new IntentFilter(getContext().getPackageName() + ".FF_EXPORT_EVENT");
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getContext().registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            getContext().registerReceiver(receiver, filter);
        }
    }

    @PluginMethod
    public void beginUpload(PluginCall call) {
        inputFile = new File(getContext().getCacheDir(), "ff-auto-input.mp4");
        try {
            if (inputFile.exists() && !inputFile.delete()) throw new IOException("No se pudo preparar el archivo.");
            if (!inputFile.createNewFile()) throw new IOException("No se pudo crear el archivo temporal.");
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    @PluginMethod
    public void appendUploadChunk(PluginCall call) {
        if (inputFile == null) { call.reject("Primero prepará el video."); return; }
        String encoded = call.getString("data");
        if (encoded == null) { call.reject("Fragmento vacío."); return; }
        try (FileOutputStream stream = new FileOutputStream(inputFile, true)) {
            stream.write(Base64.decode(encoded, Base64.DEFAULT));
            call.resolve();
        } catch (Exception e) {
            call.reject("No se pudo copiar el video: " + e.getMessage());
        }
    }

    @PluginMethod
    public void startExport(PluginCall call) {
        if (inputFile == null || !inputFile.exists() || inputFile.length() == 0) {
            call.reject("No se recibió el video completo."); return;
        }
        double startMs = call.getDouble("startMs", 0.0);
        double endMs = call.getDouble("endMs", 0.0);
        if (endMs <= startMs) { call.reject("El tramo seleccionado no es válido."); return; }
        Intent intent = new Intent(getContext(), NativeExportService.class);
        intent.putExtra("inputPath", inputFile.getAbsolutePath());
        intent.putExtra("startMs", (long) startMs);
        intent.putExtra("endMs", (long) endMs);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) getContext().startForegroundService(intent);
            else getContext().startService(intent);
            call.resolve();
        } catch (Exception e) {
            call.reject("No se pudo iniciar la exportación: " + e.getMessage());
        }
    }

    @Override
    protected void handleOnDestroy() {
        if (receiver != null) {
            try { getContext().unregisterReceiver(receiver); } catch (Exception ignored) {}
        }
        super.handleOnDestroy();
    }
}
