package es.edu.neonlauncher;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.Arrays;

/** Prueba: ¿deja la radio ver la cámara de aparcamiento desde otra app? Toca para pasar a la siguiente cámara. */
public class CameraTestActivity extends Activity implements TextureView.SurfaceTextureListener {
    private TextureView tv;
    private TextView info;
    private CameraManager cm;
    private CameraDevice dev;
    private String[] ids = new String[0];
    private int idx = 0;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        tv = new TextureView(this);
        tv.setSurfaceTextureListener(this);
        root.addView(tv, new FrameLayout.LayoutParams(-1, -1));
        info = new TextView(this);
        info.setTextColor(0xFFFFFFFF); info.setTextSize(18); info.setBackgroundColor(0x99000000);
        info.setPadding(24, 16, 24, 16);
        root.addView(info, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        root.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (ids.length > 0) { idx = (idx + 1) % ids.length; open(); } }
        });
        setContentView(root);
        cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        try { ids = cm.getCameraIdList(); } catch (Exception e) { ids = new String[0]; }
        if (ids.length == 0) info.setText("La radio no ofrece ninguna cámara a otras apps.\nLa de aparcamiento solo se verá al dar marcha atrás.");
        else info.setText("Cámaras encontradas: " + Arrays.toString(ids) + "\nToca la pantalla para cambiar de cámara.");
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 5);
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) { open(); }

    private void open() {
        if (ids.length == 0 || !tv.isAvailable()) return;
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        close();
        final String id = ids[idx];
        String facing = "";
        try {
            Integer f = cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            facing = f == null ? "" : (f == CameraCharacteristics.LENS_FACING_BACK ? " (trasera)" : f == CameraCharacteristics.LENS_FACING_FRONT ? " (delantera)" : " (externa)");
        } catch (Exception ignored) { }
        info.setText("Cámara " + id + facing + " de " + ids.length + " · toca para cambiar");
        try {
            cm.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) {
                    dev = d;
                    try {
                        SurfaceTexture st = tv.getSurfaceTexture();
                        st.setDefaultBufferSize(1280, 720);
                        final Surface s = new Surface(st);
                        final CaptureRequest.Builder rb = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                        rb.addTarget(s);
                        d.createCaptureSession(Arrays.asList(s), new CameraCaptureSession.StateCallback() {
                            @Override public void onConfigured(CameraCaptureSession cs) {
                                try { cs.setRepeatingRequest(rb.build(), null, h); } catch (Exception e) { err(e); }
                            }
                            @Override public void onConfigureFailed(CameraCaptureSession cs) { info.setText("No se pudo mostrar la cámara " + id); }
                        }, h);
                    } catch (Exception e) { err(e); }
                }
                @Override public void onDisconnected(CameraDevice d) { d.close(); }
                @Override public void onError(CameraDevice d, int e) { d.close(); info.setText("La radio no deja abrir la cámara " + id + " (error " + e + ")"); }
            }, h);
        } catch (Exception e) { err(e); }
    }

    private void err(Exception e) { info.setText("Error: " + e.getMessage()); }
    private void close() { if (dev != null) { try { dev.close(); } catch (Exception ignored) { } dev = null; } }

    @Override protected void onPause() { close(); super.onPause(); }
    @Override protected void onResume() { super.onResume(); if (tv.isAvailable()) open(); }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int hh) { open(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int hh) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { close(); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }
}
