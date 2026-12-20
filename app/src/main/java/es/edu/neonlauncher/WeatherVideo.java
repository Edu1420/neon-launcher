package es.edu.neonlauncher;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.Surface;
import android.view.TextureView;

/** Fondo de vídeo real según el tiempo. Los vídeos los elige Edu en Ajustes. */
public class WeatherVideo extends TextureView implements TextureView.SurfaceTextureListener {
    static final String[] KEYS = {"despejado", "poco_nuboso", "nublado", "niebla", "lluvia", "lluvia_noche",
            "tormenta", "tormenta_noche", "nieve", "noche", "noche_nubes", "atardecer"};
    static final String[] NAMES = {"\u2600\uFE0F Despejado", "\u26C5 Poco nuboso", "\u2601\uFE0F Muy nublado", "\uD83C\uDF2B Niebla",
            "\uD83C\uDF27 Lluvia", "\uD83C\uDF27 Lluvia de noche", "\u26C8 Tormenta", "\u26C8 Tormenta de noche",
            "\u2744\uFE0F Nieve", "\uD83C\uDF19 Noche despejada", "\u2601\uFE0F Noche nublada", "\uD83C\uDF05 Amanecer / atardecer"};

    /** Desplazamiento vertical (fracción de la altura) para subir un vídeo, p. ej. el sol del atardecer al horizonte. */
    private float shiftY = 0f;
    void setShiftY(float f) { if (f != shiftY) { shiftY = f; crop(); } }

    private MediaPlayer mp;
    private Surface surface;
    private String current;   // uri que está sonando
    private String wanted;
    private int vw, vh;

    public WeatherVideo(Context c) {
        super(c);
        setSurfaceTextureListener(this);
        setOpaque(false);
    }

    /** Pone el vídeo para esa clave (o nada). Primero el que elija Edu en Ajustes; si no, el que viene con la app. */
    boolean show(String key) {
        String uri = null;
        if (key != null) {
            uri = Notifier.prefs(getContext()).getString("vid_" + key, null);
            if (uri == null) {
                int id = getResources().getIdentifier("vid_" + key, "raw", getContext().getPackageName());
                if (id != 0) uri = "android.resource://" + getContext().getPackageName() + "/" + id;
            }
        }
        wanted = uri;
        if (uri == null) { stop(); setVisibility(GONE); return false; }
        setVisibility(VISIBLE);
        if (!uri.equals(current) && surface != null) start();
        return true;
    }

    private void start() {
        stop();
        if (wanted == null || surface == null) return;
        try {
            mp = new MediaPlayer();
            mp.setDataSource(getContext(), Uri.parse(wanted));
            mp.setSurface(surface);
            mp.setLooping(true);
            mp.setVolume(0f, 0f);
            mp.setOnVideoSizeChangedListener(new MediaPlayer.OnVideoSizeChangedListener() {
                @Override public void onVideoSizeChanged(MediaPlayer m, int w, int h) { vw = w; vh = h; crop(); }
            });
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer m) { m.start(); }
            });
            mp.prepareAsync();
            current = wanted;
        } catch (Exception e) { stop(); }
    }

    void stop() {
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; }
        current = null;
    }

    void pause() { stop(); }
    void resume() { if (wanted != null && surface != null) start(); }

    /** Rellena el hueco recortando (como "center crop"). */
    private void crop() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0 || vw == 0 || vh == 0) return;
        float sx = (float) w / vw, sy = (float) h / vh, s = Math.max(sx, sy);
        Matrix m = new Matrix();
        m.setScale(vw * s / w, vh * s / h, w / 2f, h / 2f);
        m.postTranslate(0, -shiftY * h);
        setTransform(m);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); crop(); }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) { surface = new Surface(st); if (wanted != null) start(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { crop(); }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { stop(); if (surface != null) surface.release(); surface = null; return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }
}
