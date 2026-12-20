package es.edu.neonlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Velocímetro con varios temas. Velocidad por GPS; el resto son datos del viaje. */
public class SpeedoView extends View {
    static final String[] THEMES = {"SPORT", "CLÁSICO", "CYBERPUNK", "VICE CITY", "LCD RETRO", "F1", "MINIMAL", "TRON", "HOLOGRAMA", "QUANTUM", "CLIMA + MAPA"};

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Typeface bold = Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC);
    private final Typeface boldUp = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    private final Typeface thin = Typeface.create("sans-serif-thin", Typeface.NORMAL);
    private final Typeface mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);

    int theme = 0;
    float target = 0f, shown = 0f, heading = 0f, shownHeading = 0f;
    float km = 0f; long ms = 0; int max = 0;
    long themeChangedAt = 0;

    public SpeedoView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null); // para los brillos (shadowLayer)
    }

    void setSpeed(float kmh) { target = kmh; }
    void setHeading(float deg) { heading = deg; }
    void setTrip(float km, long ms, int max) { this.km = km; this.ms = ms; this.max = max; }
    // tiempo real (Open-Meteo)
    int wCode = -1; boolean wDay = true; float wTemp = Float.NaN, wWind = 0f;
    void setWeather(int code, boolean day, float temp, float wind) { wCode = code; wDay = day; wTemp = temp; wWind = wind; }
    static final int CLIMA = 10;

    void setTheme(int th) { theme = (th % THEMES.length + THEMES.length) % THEMES.length; themeChangedAt = System.currentTimeMillis(); invalidate(); }

    private String avg() {
        double h = ms / 3600000.0;
        return h > 0.01 ? String.valueOf(Math.round(km / h)) : "0";
    }
    private String time() { return new SimpleDateFormat("HH:mm", Locale.US).format(new Date()); }
    private String drive() { long m = ms / 60000; return String.format(Locale.US, "%d:%02d", m / 60, m % 60); }
    private String kmS() { return String.format(new Locale("es", "ES"), "%.1f", km); }

    @Override protected void onDraw(Canvas c) {
        // animación suave de la aguja / número
        shown += (target - shown) * 0.18f;
        if (Math.abs(target - shown) < 0.05f) shown = target;
        float dh = ((heading - shownHeading + 540f) % 360f) - 180f;
        shownHeading = (shownHeading + dh * 0.15f + 360f) % 360f;

        int w = getWidth(), h = getHeight();
        switch (theme) {
            case 0: sport(c, w, h); break;
            case 1: classic(c, w, h); break;
            case 2: cyber(c, w, h); break;
            case 3: vice(c, w, h); break;
            case 4: lcd(c, w, h); break;
            case 5: f1(c, w, h); break;
            case 6: minimal(c, w, h); break;
            case 7: tron(c, w, h); break;
            case 8: holo(c, w, h); break;
            case 9: quantum(c, w, h); break;
            default: weather(c, w, h); break;
        }
        // nombre del tema al cambiar
        long since = System.currentTimeMillis() - themeChangedAt;
        if (since < 1800) {
            int a = (int) (255 * Math.min(1f, (1800 - since) / 600f));
            t.reset(); t.setAntiAlias(true);
            t.setTypeface(boldUp); t.setTextAlign(Paint.Align.CENTER); t.setTextSize(h * 0.05f);
            t.setColor(0xFFFFFF); t.setAlpha(a);
            c.drawText("TEMA · " + THEMES[theme], w / 2f, h * 0.95f, t);
        }
        postInvalidateOnAnimation();
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, Typeface tf, Paint.Align al, float glow) {
        t.reset(); t.setAntiAlias(true);
        t.setTypeface(tf); t.setTextAlign(al); t.setTextSize(size); t.setColor(color);
        if (glow > 0) t.setShadowLayer(glow, 0, 0, color);
        c.drawText(s, x, y, t);
    }

    private void bottomLine(Canvas c, int w, int h, int color, Typeface tf) {
        float y = h * 0.88f, s = h * 0.045f;
        p.reset(); p.setColor(color); p.setAlpha(90); p.setStrokeWidth(2);
        c.drawLine(w * 0.08f, y - s * 1.6f, w * 0.92f, y - s * 1.6f, p);
        text(c, "VIAJE " + kmS() + " km", w * 0.08f, y, s, color, tf, Paint.Align.LEFT, 0);
        text(c, "MEDIA " + avg() + " km/h", w * 0.40f, y, s, color, tf, Paint.Align.LEFT, 0);
        text(c, time(), w * 0.92f, y, s, color, tf, Paint.Align.RIGHT, 0);
    }

    // ---------------- 0 SPORT ----------------
    private void sport(Canvas c, int w, int h) {
        c.drawColor(0xFF0A0806);
        int amber = 0xFFF2B33D;
        int n = 36; float x0 = w * 0.08f, x1 = w * 0.86f, gap = (x1 - x0) / n, y0 = h * 0.12f, sh = h * 0.08f;
        int lit = Math.round(Math.min(1f, shown / 200f) * n);
        for (int i = 0; i < n; i++) {
            p.reset(); p.setAntiAlias(true);
            p.setColor(i < lit ? amber : 0xFF2A2520);
            rf.set(x0 + i * gap, y0, x0 + i * gap + gap * 0.62f, y0 + sh);
            c.drawRoundRect(rf, 4, 4, p);
        }
        text(c, String.valueOf(Math.round(shown)), w * 0.08f, h * 0.68f, h * 0.48f, 0xFFF7F3EC, boldUp, Paint.Align.LEFT, 0);
        t.setTypeface(boldUp); t.setTextSize(h * 0.48f);
        float nw = t.measureText(String.valueOf(Math.round(shown)));
        text(c, "km/h", w * 0.09f + nw, h * 0.66f, h * 0.06f, amber, boldUp, Paint.Align.LEFT, 0);
        // caja MÁX (en lugar de la marcha)
        p.reset(); p.setAntiAlias(true); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); p.setColor(amber);
        rf.set(w * 0.70f, h * 0.30f, w * 0.86f, h * 0.70f);
        c.drawRoundRect(rf, 18, 18, p);
        text(c, "MÁX", w * 0.78f, h * 0.38f, h * 0.045f, 0xFFAAA49A, boldUp, Paint.Align.CENTER, 0);
        text(c, String.valueOf(max), w * 0.78f, h * 0.62f, h * 0.2f, amber, boldUp, Paint.Align.CENTER, 0);
        // barra lateral
        p.reset(); p.setShader(new LinearGradient(0, 0, 0, h, 0xFFF2B33D, 0xFF7A4B10, Shader.TileMode.CLAMP));
        c.drawRect(w * 0.91f, h * 0.10f, w * 0.925f, h * 0.80f, p);
        bottomLine(c, w, h, 0xFFCFC8BC, boldUp);
    }

    // ---------------- 1 CLÁSICO ----------------
    private void dial(Canvas c, float cx, float cy, float r, float frac, int arcColor, String[] labels, String big, String small, int needle) {
        float start = 135f, sweep = 270f;
        p.reset(); p.setAntiAlias(true); p.setStyle(Paint.Style.STROKE);
        p.setColor(0xFF1C2128); p.setStrokeWidth(r * 0.06f);
        rf.set(cx - r, cy - r, cx + r, cy + r);
        c.drawArc(rf, start, sweep, false, p);
        p.setColor(arcColor); p.setStrokeCap(Paint.Cap.ROUND);
        c.drawArc(rf, start, sweep * Math.max(0.001f, frac), false, p);
        // marcas
        p.setStrokeCap(Paint.Cap.BUTT); p.setColor(0xFFDDE3EA);
        int ticks = (labels.length - 1) * 2;
        for (int i = 0; i <= ticks; i++) {
            double a = Math.toRadians(start + sweep * i / ticks);
            float r0 = i % 2 == 0 ? r * 0.80f : r * 0.86f;
            p.setStrokeWidth(i % 2 == 0 ? r * 0.02f : r * 0.01f);
            c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0,
                    cx + (float) Math.cos(a) * r * 0.92f, cy + (float) Math.sin(a) * r * 0.92f, p);
        }
        for (int i = 0; i < labels.length; i++) {
            double a = Math.toRadians(start + sweep * i / (labels.length - 1));
            text(c, labels[i], cx + (float) Math.cos(a) * r * 0.66f, cy + (float) Math.sin(a) * r * 0.66f + r * 0.05f,
                    r * 0.11f, 0xFFDDE3EA, boldUp, Paint.Align.CENTER, 0);
        }
        // aguja
        double a = Math.toRadians(start + sweep * frac);
        p.setColor(needle); p.setStrokeWidth(r * 0.03f); p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(cx, cy, cx + (float) Math.cos(a) * r * 0.85f, cy + (float) Math.sin(a) * r * 0.85f, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * 0.03f);
        c.drawCircle(cx, cy, r * 0.07f, p);
        text(c, big, cx, cy + r * 0.48f, r * 0.24f, 0xFFFFFFFF, boldUp, Paint.Align.CENTER, 0);
        text(c, small, cx, cy + r * 0.64f, r * 0.09f, 0xFF9AA4B0, boldUp, Paint.Align.CENTER, 0);
    }

    private void classic(Canvas c, int w, int h) {
        c.drawColor(0xFF07090D);
        float r = Math.min(w * 0.22f, h * 0.40f);
        dial(c, w * 0.29f, h * 0.48f, r, Math.min(1f, shown / 240f), 0xFF4CC35B,
                new String[]{"0", "40", "80", "120", "160", "200", "240"}, String.valueOf(Math.round(shown)), "km/h", 0xFFE5533C);
        compass(c, w * 0.71f, h * 0.48f, r);
        text(c, "D", w * 0.5f, h * 0.48f, h * 0.12f, 0xFF4CC35B, boldUp, Paint.Align.CENTER, 0);
        text(c, "MÁX " + max, w * 0.5f, h * 0.56f, h * 0.04f, 0xFF9AA4B0, boldUp, Paint.Align.CENTER, 0);
        text(c, "ECO", w * 0.5f, h * 0.68f, h * 0.04f, 0xFF4CC35B, boldUp, Paint.Align.CENTER, 0);
        bottomLine(c, w, h, 0xFF9AA4B0, boldUp);
    }

    /** Rosa de los vientos que gira con el rumbo; la flecha de arriba marca hacia dónde vas. */
    private void compass(Canvas c, float cx, float cy, float r) {
        p.reset(); p.setAntiAlias(true);
        p.setColor(0xFF10151C); c.drawCircle(cx, cy, r, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * 0.05f); p.setColor(0xFFF0A030);
        c.drawCircle(cx, cy, r * 0.97f, p);
        c.save();
        c.rotate(-shownHeading, cx, cy);
        for (int d = 0; d < 360; d += 10) {
            boolean major = d % 90 == 0, mid = d % 30 == 0;
            p.setStrokeWidth(major ? r * 0.03f : r * 0.012f);
            p.setColor(major ? 0xFFFFFFFF : 0xFF8A96A6);
            float r0 = major ? r * 0.74f : (mid ? r * 0.80f : r * 0.85f);
            double a = Math.toRadians(d - 90);
            c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0,
                    cx + (float) Math.cos(a) * r * 0.92f, cy + (float) Math.sin(a) * r * 0.92f, p);
        }
        String[] lab = {"N", "E", "S", "O"};
        for (int i = 0; i < 4; i++) {
            c.save();
            c.rotate(i * 90, cx, cy);
            text(c, lab[i], cx, cy - r * 0.52f, r * 0.17f, i == 0 ? 0xFFE5533C : 0xFFFFFFFF, boldUp, Paint.Align.CENTER, 0);
            c.restore();
        }
        // estrella central de la rosa
        Path rose = new Path();
        rose.moveTo(cx, cy - r * 0.40f); rose.lineTo(cx + r * 0.08f, cy); rose.lineTo(cx, cy + r * 0.40f);
        rose.lineTo(cx - r * 0.08f, cy); rose.close();
        p.reset(); p.setAntiAlias(true); p.setColor(0x33FFFFFF); c.drawPath(rose, p);
        c.restore();
        // flecha fija arriba
        Path tri = new Path();
        tri.moveTo(cx, cy - r * 1.02f); tri.lineTo(cx - r * 0.09f, cy - r * 1.18f); tri.lineTo(cx + r * 0.09f, cy - r * 1.18f); tri.close();
        p.reset(); p.setAntiAlias(true); p.setColor(0xFFE5533C); c.drawPath(tri, p);
        String[] card = {"N", "NE", "E", "SE", "S", "SO", "O", "NO"};
        String dir = card[Math.round(shownHeading / 45f) % 8];
        p.setColor(0xDD07090D); c.drawCircle(cx, cy, r * 0.30f, p);
        text(c, dir, cx, cy + r * 0.02f, r * 0.20f, 0xFFF0A030, boldUp, Paint.Align.CENTER, 0);
        text(c, Math.round(shownHeading) + "°", cx, cy + r * 0.20f, r * 0.10f, 0xFFDDE3EA, boldUp, Paint.Align.CENTER, 0);
        text(c, "BRÚJULA", cx, cy + r * 1.22f, r * 0.10f, 0xFF9AA4B0, boldUp, Paint.Align.CENTER, 0);
    }

    // ---------------- 2 CYBERPUNK ----------------
    private void cyber(Canvas c, int w, int h) {
        c.drawColor(0xFF0C0F24);
        int yel = 0xFFF5E642, cyan = 0xFF31E8F0, mag = 0xFFFF2BD6;
        // retícula
        p.reset(); p.setColor(0x2231E8F0); p.setStrokeWidth(1);
        for (int x = 0; x < w; x += w / 24) c.drawLine(x, 0, x, h, p);
        for (int y = 0; y < h; y += h / 14) c.drawLine(0, y, w, y, p);
        // líneas HUD
        p.setColor(yel); p.setStrokeWidth(h * 0.012f);
        c.drawLine(w * 0.08f, h * 0.18f, w * 0.30f, h * 0.18f, p);
        p.setStrokeWidth(2); p.setColor(cyan);
        Path pa = new Path();
        pa.moveTo(w * 0.30f, h * 0.18f); pa.lineTo(w * 0.34f, h * 0.13f); pa.lineTo(w * 0.92f, h * 0.13f);
        p.setStyle(Paint.Style.STROKE); c.drawPath(pa, p);
        text(c, "SYS//NEON-DRIVE  v9", w * 0.92f, h * 0.10f, h * 0.03f, cyan, mono, Paint.Align.RIGHT, 0);
        // número con "glitch"
        String s = String.valueOf(Math.round(shown));
        float sz = h * 0.42f, x = w * 0.50f, y = h * 0.62f;
        long ph = (System.currentTimeMillis() / 90) % 23;
        float jx = ph == 0 ? h * 0.02f : 0f;
        text(c, s, x - h * 0.012f + jx, y, sz, mag & 0x99FFFFFF, bold, Paint.Align.CENTER, 0);
        text(c, s, x + h * 0.012f - jx, y, sz, cyan & 0x99FFFFFF, bold, Paint.Align.CENTER, 0);
        text(c, s, x, y, sz, yel, bold, Paint.Align.CENTER, h * 0.03f);
        // datos laterales
        text(c, "KM/H", w * 0.80f, h * 0.42f, h * 0.05f, cyan, mono, Paint.Align.LEFT, h * 0.01f);
        text(c, "MAX " + max, w * 0.80f, h * 0.50f, h * 0.04f, yel, mono, Paint.Align.LEFT, 0);
        text(c, "HDG " + Math.round(shownHeading), w * 0.80f, h * 0.57f, h * 0.04f, yel, mono, Paint.Align.LEFT, 0);
        int bars = 20, lit = Math.round(Math.min(1f, shown / 180f) * bars);
        for (int i = 0; i < bars; i++) {
            p.reset(); p.setColor(i < lit ? yel : 0x33F5E642);
            c.drawRect(w * 0.80f + i * w * 0.0062f, h * 0.61f, w * 0.80f + i * w * 0.0062f + w * 0.004f, h * 0.65f, p);
        }
        text(c, "TRIP " + kmS() + "KM  AVG " + avg() + "  T+" + drive(), w * 0.08f, h * 0.80f, h * 0.035f, cyan, mono, Paint.Align.LEFT, 0);
        text(c, time(), w * 0.08f, h * 0.30f, h * 0.06f, mag, mono, Paint.Align.LEFT, h * 0.01f);
        // scanlines
        p.reset(); p.setColor(0x16000000);
        for (int yy = 0; yy < h; yy += 4) c.drawRect(0, yy, w, yy + 2, p);
    }

    // ---------------- 3 VICE CITY ----------------
    private void vice(Canvas c, int w, int h) {
        // degradado atardecer
        p.reset();
        p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF1A0B3A, 0xFF5A1C6E, 0xFFE0507F, 0xFFFFA66B},
                new float[]{0f, 0.45f, 0.82f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        // rejilla
        float hz = h * 0.78f;
        p.reset(); p.setColor(0xFF1A0833); c.drawRect(0, hz, w, h, p);
        p.setColor(0xFFFF3CA0); p.setStrokeWidth(2);
        float off = (System.currentTimeMillis() % 1200) / 1200f;
        for (int i = -12; i <= 12; i++) c.drawLine(w / 2f + i * w * 0.02f, hz, w / 2f + i * w * 0.2f, h, p);
        for (int k = 0; k < 8; k++) { float tt = (k + off) / 8f; float y = hz + (h - hz) * tt * tt; c.drawLine(0, y, w, y, p); }
        p.setColor(0xFF2DE2E6); p.setStrokeWidth(3); c.drawLine(0, hz, w, hz, p);
        // palmeras sencillas
        palm(c, w * 0.06f, h, h * 0.75f, w * 0.04f);
        palm(c, w * 0.95f, h, h * 0.70f, -w * 0.05f);
        // arco de neón
        float cx = w / 2f, cy = h * 0.72f, r = h * 0.55f;
        rf.set(cx - r, cy - r, cx + r, cy + r);
        p.reset(); p.setAntiAlias(true); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(h * 0.035f); p.setColor(0x55FFFFFF);
        c.drawArc(rf, 180, 180, false, p);
        p.setColor(0xFFFF2D95); p.setShadowLayer(h * 0.04f, 0, 0, 0xFFFF2D95);
        c.drawArc(rf, 180, 180 * Math.min(1f, shown / 200f), false, p);
        text(c, String.valueOf(Math.round(shown)), cx, cy - r * 0.15f, h * 0.36f, 0xFFFFFFFF, bold, Paint.Align.CENTER, h * 0.03f);
        text(c, "KM/H", cx, cy - r * 0.0f + h * 0.02f, h * 0.06f, 0xFF2DE2E6, bold, Paint.Align.CENTER, h * 0.015f);
        // estrellas de búsqueda
        int stars = Math.min(5, Math.round(shown) / 30);
        for (int i = 0; i < 5; i++) star(c, cx - h * 0.2f + i * h * 0.1f, h * 0.12f, h * 0.035f, i < stars);
        text(c, kmS() + " km · máx " + max + " · " + time(), cx, h * 0.93f, h * 0.045f, 0xFFFFFFFF, bold, Paint.Align.CENTER, h * 0.01f);
    }

    private void star(Canvas c, float cx, float cy, float R, boolean on) {
        Path s = new Path();
        for (int k = 0; k < 10; k++) {
            double a = -Math.PI / 2 + k * Math.PI / 5; float rr = k % 2 == 0 ? R : R * 0.45f;
            float x = cx + (float) (rr * Math.cos(a)), y = cy + (float) (rr * Math.sin(a));
            if (k == 0) s.moveTo(x, y); else s.lineTo(x, y);
        }
        s.close();
        p.reset(); p.setAntiAlias(true); p.setColor(0xFFFFFFFF);
        p.setStyle(on ? Paint.Style.FILL : Paint.Style.STROKE); p.setStrokeWidth(R * 0.15f);
        if (on) p.setShadowLayer(R * 0.6f, 0, 0, 0xFFFFFFFF);
        c.drawPath(s, p);
    }

    private void palm(Canvas c, float bx, float by, float ht, float lean) {
        p.reset(); p.setAntiAlias(true); p.setColor(0xEE2A0F3F); p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(ht * 0.03f); p.setStrokeCap(Paint.Cap.ROUND);
        Path tr = new Path(); tr.moveTo(bx, by); tr.quadTo(bx + lean * 0.1f, by - ht * 0.5f, bx + lean, by - ht);
        c.drawPath(tr, p);
        p.setStyle(Paint.Style.FILL);
        float tx = bx + lean, ty = by - ht;
        float[][] fr = {{-170, 0.5f}, {-140, 0.55f}, {-110, 0.4f}, {-70, 0.4f}, {-40, 0.55f}, {-10, 0.5f}, {20, 0.35f}, {160, 0.35f}};
        for (float[] f : fr) {
            double a = Math.toRadians(f[0]); float L = ht * f[1];
            Path leaf = new Path();
            leaf.moveTo(tx, ty);
            float ex = tx + (float) Math.cos(a) * L, ey = ty + (float) Math.sin(a) * L + L * 0.35f;
            float mx = tx + (float) Math.cos(a) * L * 0.5f, my = ty + (float) Math.sin(a) * L * 0.5f;
            leaf.quadTo(mx - (float) Math.sin(a) * L * 0.12f, my - L * 0.1f, ex, ey);
            leaf.quadTo(mx + (float) Math.sin(a) * L * 0.05f, my + L * 0.05f, tx, ty);
            c.drawPath(leaf, p);
        }
    }

    // ---------------- 4 LCD RETRO ----------------
    private static final int[] SEG = {0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F};

    private void digit(Canvas c, int d, float x, float y, float dw, float dh, int on, int off) {
        float th = dw * 0.16f, sk = dw * 0.12f; // grosor e inclinación
        float[][] seg = {
                {x + th, y, x + dw - th, y + th},                       // a
                {x + dw - th, y + th, x + dw, y + dh / 2 - th / 2},     // b
                {x + dw - th, y + dh / 2 + th / 2, x + dw, y + dh - th},// c
                {x + th, y + dh - th, x + dw - th, y + dh},             // d
                {x, y + dh / 2 + th / 2, x + th, y + dh - th},          // e
                {x, y + th, x + th, y + dh / 2 - th / 2},               // f
                {x + th, y + dh / 2 - th / 2, x + dw - th, y + dh / 2 + th / 2} // g
        };
        int mask = d < 0 ? 0 : SEG[d];
        for (int i = 0; i < 7; i++) {
            p.reset(); p.setAntiAlias(true);
            boolean lit = (mask >> i & 1) == 1;
            p.setColor(lit ? on : off);
            if (lit) p.setShadowLayer(dw * 0.08f, 0, 0, on);
            float[] s = seg[i];
            float k1 = sk * (1 - (s[1] - y) / dh), k2 = sk * (1 - (s[3] - y) / dh);
            Path q = new Path();
            q.moveTo(s[0] + k1, s[1]); q.lineTo(s[2] + k1, s[1]); q.lineTo(s[2] + k2, s[3]); q.lineTo(s[0] + k2, s[3]); q.close();
            c.drawPath(q, p);
        }
    }

    private void lcd(Canvas c, int w, int h) {
        c.drawColor(0xFF071008);
        int on = 0xFF7CFF6B, off = 0x1A7CFF6B;
        int v = Math.min(999, Math.round(shown));
        float dw = w * 0.15f, dh = h * 0.48f, x0 = w * 0.16f, y0 = h * 0.16f;
        int[] ds = {v / 100, (v / 10) % 10, v % 10};
        for (int i = 0; i < 3; i++) {
            int d = ds[i];
            if (i == 0 && v < 100) d = -1;
            if (i == 1 && v < 10) d = -1;
            digit(c, d, x0 + i * dw * 1.25f, y0, dw, dh, on, off);
        }
        text(c, "KM/H", x0 + 3 * dw * 1.25f, y0 + dh, h * 0.06f, on, mono, Paint.Align.LEFT, h * 0.01f);
        // barra
        int n = 30, lit = Math.round(Math.min(1f, shown / 180f) * n);
        for (int i = 0; i < n; i++) {
            p.reset(); p.setColor(i < lit ? on : off);
            float bx = w * 0.16f + i * w * 0.022f;
            c.drawRect(bx, h * 0.72f, bx + w * 0.015f, h * 0.76f, p);
        }
        text(c, "TRIP " + kmS() + "  AVG " + avg() + "  MAX " + max + "  " + time(), w * 0.16f, h * 0.86f, h * 0.045f, on, mono, Paint.Align.LEFT, 0);
    }

    // ---------------- 5 F1 ----------------
    private void f1(Canvas c, int w, int h) {
        c.drawColor(0xFF050505);
        // luces de cambio según velocidad
        int n = 15; float frac = Math.min(1f, shown / 160f); int lit = Math.round(frac * n);
        boolean flash = frac >= 0.98f && (System.currentTimeMillis() / 120) % 2 == 0;
        for (int i = 0; i < n; i++) {
            int col = i < 5 ? 0xFF2BE04A : (i < 10 ? 0xFFFF2E2E : 0xFF3D7BFF);
            boolean on = i < lit && !flash;
            p.reset(); p.setAntiAlias(true); p.setColor(on ? col : 0xFF1A1A1A);
            if (on) p.setShadowLayer(h * 0.025f, 0, 0, col);
            c.drawCircle(w * 0.18f + i * w * 0.045f, h * 0.12f, h * 0.03f, p);
        }
        // panel central
        p.reset(); p.setAntiAlias(true); p.setColor(0xFF111418);
        rf.set(w * 0.30f, h * 0.22f, w * 0.70f, h * 0.76f); c.drawRoundRect(rf, 24, 24, p);
        text(c, String.valueOf(Math.round(shown)), w * 0.5f, h * 0.60f, h * 0.34f, 0xFFFFFFFF, boldUp, Paint.Align.CENTER, 0);
        text(c, "KM/H", w * 0.5f, h * 0.70f, h * 0.05f, 0xFFFF2E2E, boldUp, Paint.Align.CENTER, 0);
        // laterales
        text(c, "TIEMPO", w * 0.15f, h * 0.36f, h * 0.04f, 0xFF888888, boldUp, Paint.Align.CENTER, 0);
        text(c, drive(), w * 0.15f, h * 0.48f, h * 0.09f, 0xFFFFD23F, boldUp, Paint.Align.CENTER, 0);
        text(c, "VIAJE", w * 0.15f, h * 0.60f, h * 0.04f, 0xFF888888, boldUp, Paint.Align.CENTER, 0);
        text(c, kmS(), w * 0.15f, h * 0.72f, h * 0.09f, 0xFFFFFFFF, boldUp, Paint.Align.CENTER, 0);
        text(c, "MÁX", w * 0.85f, h * 0.36f, h * 0.04f, 0xFF888888, boldUp, Paint.Align.CENTER, 0);
        text(c, String.valueOf(max), w * 0.85f, h * 0.48f, h * 0.09f, 0xFFFF2E2E, boldUp, Paint.Align.CENTER, 0);
        text(c, "MEDIA", w * 0.85f, h * 0.60f, h * 0.04f, 0xFF888888, boldUp, Paint.Align.CENTER, 0);
        text(c, avg(), w * 0.85f, h * 0.72f, h * 0.09f, 0xFF2BE04A, boldUp, Paint.Align.CENTER, 0);
        text(c, time(), w * 0.5f, h * 0.88f, h * 0.05f, 0xFF888888, boldUp, Paint.Align.CENTER, 0);
    }

    // ---------------- 6 MINIMAL ----------------
    private void minimal(Canvas c, int w, int h) {
        c.drawColor(0xFF000000);
        text(c, String.valueOf(Math.round(shown)), w / 2f, h * 0.66f, h * 0.55f, 0xFFFFFFFF, thin, Paint.Align.CENTER, 0);
        p.reset(); p.setColor(0x55FFFFFF); p.setStrokeWidth(2);
        float lw = w * 0.3f * Math.min(1f, shown / 160f);
        c.drawLine(w / 2f - lw, h * 0.74f, w / 2f + lw, h * 0.74f, p);
        text(c, "km/h", w / 2f, h * 0.82f, h * 0.045f, 0x99FFFFFF, thin, Paint.Align.CENTER, 0);
        text(c, time(), w / 2f, h * 0.12f, h * 0.05f, 0x77FFFFFF, thin, Paint.Align.CENTER, 0);
    }

    // ---------------- 7 TRON ----------------
    private void tron(Canvas c, int w, int h) {
        c.drawColor(0xFF000306);
        int cyan = 0xFF19E6FF, orange = 0xFFFF8A1F;
        float hz = h * 0.55f, cx = w / 2f;
        // carretera en perspectiva que avanza
        p.reset(); p.setAntiAlias(true); p.setColor(cyan); p.setStrokeWidth(2);
        p.setShadowLayer(h * 0.01f, 0, 0, cyan);
        float speedF = Math.max(0.2f, shown / 60f);
        float off = (System.currentTimeMillis() * speedF % 1000) / 1000f;
        for (int i = -10; i <= 10; i++) { p.setAlpha(i == 0 ? 0 : 140); c.drawLine(cx + i * w * 0.01f, hz, cx + i * w * 0.18f, h, p); }
        for (int k = 0; k < 10; k++) { float tt = (k + off) / 10f; float y = hz + (h - hz) * tt * tt; p.setAlpha((int) (40 + 200 * tt)); c.drawLine(0, y, w, y, p); }
        p.setAlpha(255); p.setStrokeWidth(3); c.drawLine(0, hz, w, hz, p);
        // anillo segmentado
        float cy = h * 0.36f, r = h * 0.28f;
        int segs = 48, lit = Math.round(Math.min(1f, shown / 200f) * segs);
        for (int i = 0; i < segs; i++) {
            double a0 = Math.toRadians(135 + 270.0 * i / segs), a1 = Math.toRadians(135 + 270.0 * (i + 0.7) / segs);
            Path seg = new Path();
            seg.moveTo(cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r);
            seg.lineTo(cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r);
            seg.lineTo(cx + (float) Math.cos(a1) * r * 0.86f, cy + (float) Math.sin(a1) * r * 0.86f);
            seg.lineTo(cx + (float) Math.cos(a0) * r * 0.86f, cy + (float) Math.sin(a0) * r * 0.86f);
            seg.close();
            int col = i < lit ? (i > segs * 0.75f ? orange : cyan) : 0xFF0C2A33;
            p.reset(); p.setAntiAlias(true); p.setColor(col);
            if (i < lit) p.setShadowLayer(h * 0.015f, 0, 0, col);
            c.drawPath(seg, p);
        }
        // número en contorno
        t.reset(); t.setAntiAlias(true); t.setTypeface(boldUp); t.setTextAlign(Paint.Align.CENTER);
        t.setTextSize(h * 0.26f); t.setStyle(Paint.Style.STROKE); t.setStrokeWidth(h * 0.006f);
        t.setColor(cyan); t.setShadowLayer(h * 0.025f, 0, 0, cyan);
        c.drawText(String.valueOf(Math.round(shown)), cx, cy + h * 0.09f, t);
        text(c, "KM/H", cx, cy + h * 0.17f, h * 0.04f, orange, boldUp, Paint.Align.CENTER, h * 0.01f);
        text(c, "VIAJE " + kmS() + " KM", w * 0.06f, h * 0.12f, h * 0.04f, cyan, mono, Paint.Align.LEFT, h * 0.008f);
        text(c, "MÁX " + max, w * 0.06f, h * 0.19f, h * 0.04f, orange, mono, Paint.Align.LEFT, h * 0.008f);
        text(c, time(), w * 0.94f, h * 0.12f, h * 0.05f, cyan, mono, Paint.Align.RIGHT, h * 0.008f);
        text(c, "MEDIA " + avg(), w * 0.94f, h * 0.19f, h * 0.04f, cyan, mono, Paint.Align.RIGHT, h * 0.008f);
    }

    // ---------------- 8 HOLOGRAMA ----------------
    private void holo(Canvas c, int w, int h) {
        c.drawColor(0xFF02121A);
        int cy1 = 0xFF6FF7FF, dim = 0x556FF7FF;
        float cx = w / 2f, cy = h * 0.48f;
        // rejilla hexagonal tenue
        p.reset(); p.setAntiAlias(true); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1); p.setColor(0x146FF7FF);
        float hs = h * 0.06f;
        for (float y = 0; y < h + hs; y += hs * 1.5f) for (float x = 0; x < w + hs; x += hs * 1.732f) {
            float ox = ((int) (y / (hs * 1.5f)) % 2 == 0) ? 0 : hs * 0.866f;
            Path hx = new Path();
            for (int k = 0; k < 6; k++) { double a = Math.toRadians(60 * k + 30); float px = x + ox + (float) Math.cos(a) * hs * 0.5f, py = y + (float) Math.sin(a) * hs * 0.5f; if (k == 0) hx.moveTo(px, py); else hx.lineTo(px, py); }
            hx.close(); c.drawPath(hx, p);
        }
        long now = System.currentTimeMillis();
        // anillos que giran (más rápido cuanto más corres)
        float spin = (now / 20f) * (0.2f + shown / 100f);
        float[] radii = {0.40f, 0.33f, 0.26f};
        for (int i = 0; i < radii.length; i++) {
            float r = h * radii[i];
            c.save(); c.rotate((i % 2 == 0 ? 1 : -1) * spin * (1 + i * 0.5f) % 360, cx, cy);
            p.setColor(i == 0 ? cy1 : dim); p.setStrokeWidth(i == 0 ? 3 : 2);
            p.setPathEffect(new android.graphics.DashPathEffect(new float[]{r * 0.2f, r * 0.08f}, 0));
            p.setShadowLayer(h * 0.01f, 0, 0, cy1);
            c.drawCircle(cx, cy, r, p);
            p.setPathEffect(null);
            c.restore();
        }
        // arco de velocidad
        rf.set(cx - h * 0.44f, cy - h * 0.44f, cx + h * 0.44f, cy + h * 0.44f);
        p.setStrokeWidth(h * 0.02f); p.setColor(cy1); p.setStrokeCap(Paint.Cap.ROUND);
        c.drawArc(rf, 140, 260 * Math.min(1f, shown / 200f), false, p);
        text(c, String.valueOf(Math.round(shown)), cx, cy + h * 0.08f, h * 0.24f, 0xFFE8FFFF, thin, Paint.Align.CENTER, h * 0.03f);
        text(c, "km/h", cx, cy + h * 0.15f, h * 0.04f, cy1, thin, Paint.Align.CENTER, 0);
        // paneles laterales con barras
        String[] lbl = {"VIAJE", "MEDIA", "MÁX", "RUMBO"};
        String[] val = {kmS() + " km", avg() + " km/h", max + " km/h", Math.round(shownHeading) + "°"};
        float[] fr = {Math.min(1f, km / 100f), Math.min(1f, Float.parseFloat(avg()) / 120f), Math.min(1f, max / 200f), shownHeading / 360f};
        for (int i = 0; i < 4; i++) {
            float x = i < 2 ? w * 0.06f : w * 0.74f, y = h * (0.30f + (i % 2) * 0.22f);
            text(c, lbl[i], x, y, h * 0.035f, dim | 0xFF000000, mono, Paint.Align.LEFT, 0);
            text(c, val[i], x, y + h * 0.06f, h * 0.05f, cy1, mono, Paint.Align.LEFT, h * 0.008f);
            p.reset(); p.setColor(0x336FF7FF); c.drawRect(x, y + h * 0.08f, x + w * 0.2f, y + h * 0.09f, p);
            p.setColor(cy1); c.drawRect(x, y + h * 0.08f, x + w * 0.2f * fr[i], y + h * 0.09f, p);
        }
        text(c, time(), cx, h * 0.93f, h * 0.045f, cy1, thin, Paint.Align.CENTER, 0);
        // parpadeo de holograma
        if ((now / 70) % 37 == 0) { p.reset(); p.setColor(0x226FF7FF); c.drawRect(0, 0, w, h, p); }
    }

    // ---------------- 9 QUANTUM ----------------
    private void quantum(Canvas c, int w, int h) {
        c.drawColor(0xFF04020A);
        float cx = w / 2f, cy = h * 0.5f, r = h * 0.40f;
        int segs = 72, lit = Math.round(Math.min(1f, shown / 200f) * segs);
        for (int i = 0; i < segs; i++) {
            double a = Math.toRadians(-90 + 360.0 * i / segs);
            float f = i / (float) segs;
            int col = lerp(0xFFFF2BD6, 0xFF31E8F0, f);
            boolean on = i < lit;
            p.reset(); p.setAntiAlias(true); p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(h * 0.012f); p.setColor(on ? col : 0xFF1A1426);
            if (on) p.setShadowLayer(h * 0.015f, 0, 0, col);
            float r0 = r * (on ? 0.82f : 0.86f);
            c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0, cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r, p);
        }
        // partícula en órbita
        long now = System.currentTimeMillis();
        double oa = Math.toRadians((now / 8f * (0.15f + shown / 80f)) % 360);
        p.reset(); p.setAntiAlias(true); p.setColor(0xFFFFFFFF); p.setShadowLayer(h * 0.03f, 0, 0, 0xFF31E8F0);
        c.drawCircle(cx + (float) Math.cos(oa) * r * 0.70f, cy + (float) Math.sin(oa) * r * 0.70f, h * 0.012f, p);
        p.reset(); p.setAntiAlias(true); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1); p.setColor(0x4431E8F0);
        c.drawCircle(cx, cy, r * 0.70f, p);
        text(c, String.valueOf(Math.round(shown)), cx, cy + h * 0.08f, h * 0.26f, 0xFFFFFFFF, mono, Paint.Align.CENTER, h * 0.02f);
        text(c, "KM/H", cx, cy + h * 0.16f, h * 0.035f, 0xFF31E8F0, mono, Paint.Align.CENTER, 0);
        text(c, "Δ " + kmS() + " KM", w * 0.06f, h * 0.88f, h * 0.04f, 0xFFFF2BD6, mono, Paint.Align.LEFT, h * 0.008f);
        text(c, "MAX " + max + "  AVG " + avg(), w * 0.94f, h * 0.88f, h * 0.04f, 0xFF31E8F0, mono, Paint.Align.RIGHT, h * 0.008f);
        text(c, time(), w * 0.06f, h * 0.12f, h * 0.05f, 0xFFFFFFFF, mono, Paint.Align.LEFT, 0);
    }

    private static int lerp(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    // ---------------- 10 CLIMA ----------------
    private final java.util.Random rnd = new java.util.Random(3);
    private float[] stx, sty, sts;
    private float[] dx, dy;      // gotas / copos
    private float[] cx0, cy0, cw0; // nubes
    private long lastFrame = 0, flashUntil = 0;

    private String wDesc() {
        int c = wCode;
        if (c < 0) return "…";
        if (c == 0) return wDay ? "Despejado" : "Noche despejada";
        if (c <= 2) return "Poco nuboso";
        if (c == 3) return "Nublado";
        if (c == 45 || c == 48) return "Niebla";
        if (c >= 51 && c <= 57) return "Llovizna";
        if (c >= 61 && c <= 67) return "Lluvia";
        if (c >= 71 && c <= 77) return "Nieve";
        if (c >= 80 && c <= 82) return "Chubascos";
        if (c == 85 || c == 86) return "Nevadas";
        if (c >= 95) return "Tormenta";
        return "";
    }

    private void weather(Canvas c, int w, int h) {
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int code = wCode;
        boolean rain = (code >= 51 && code <= 67) || (code >= 80 && code <= 82) || code >= 95;
        boolean snow = (code >= 71 && code <= 77) || code == 85 || code == 86;
        boolean fog = code == 45 || code == 48;
        boolean storm = code >= 95;
        int clouds = code < 0 ? 0 : (code == 0 ? 0 : (code == 1 ? 2 : (code == 2 ? 4 : 7)));
        if (rain || snow || storm) clouds = 8;
        float heavy = (code == 65 || code == 67 || code == 82 || storm) ? 1f : ((code == 63 || code == 81) ? 0.6f : 0.3f);

        // cielo
        int top, bot;
        if (wDay) { top = clouds > 5 ? 0xFF4A5566 : 0xFF2E6FD8; bot = clouds > 5 ? 0xFF8A93A3 : 0xFF9CC8F5; }
        else { top = 0xFF02030F; bot = clouds > 5 ? 0xFF1B1F2E : 0xFF14123A; }
        p.reset(); p.setShader(new LinearGradient(0, 0, 0, h, top, bot, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // estrellas y luna (noche) / sol (día)
        if (!wDay && clouds < 6) {
            if (stx == null) { stx = new float[140]; sty = new float[140]; sts = new float[140];
                for (int i = 0; i < 140; i++) { stx[i] = rnd.nextFloat(); sty[i] = rnd.nextFloat() * 0.8f; sts[i] = rnd.nextFloat() * 6.28f; } }
            p.reset(); p.setAntiAlias(true); p.setColor(0xFFFFFFFF);
            for (int i = 0; i < stx.length; i++) {
                float tw = 0.5f + 0.5f * (float) Math.sin(now / 600.0 + sts[i]);
                p.setAlpha((int) (60 + 195 * tw * (1f - clouds / 8f)));
                c.drawCircle(stx[i] * w, sty[i] * h, 1f + (i % 3) * 0.7f, p);
            }
            p.setAlpha(255); p.setColor(0xFFF4F1E6); p.setShadowLayer(h * 0.05f, 0, 0, 0xFFCFC8FF);
            c.drawCircle(w * 0.80f, h * 0.18f, h * 0.06f, p);
            p.clearShadowLayer(); p.setColor(top);
            c.drawCircle(w * 0.80f + h * 0.025f, h * 0.18f - h * 0.015f, h * 0.05f, p); // luna creciente
        } else if (wDay && clouds < 7) {
            p.reset(); p.setAntiAlias(true); p.setColor(0xFFFFE27A); p.setShadowLayer(h * 0.08f, 0, 0, 0xFFFFC23D);
            float sx = w * 0.80f, sy = h * 0.20f;
            c.drawCircle(sx, sy, h * 0.07f, p);
            p.clearShadowLayer(); p.setStrokeWidth(h * 0.008f); p.setColor(0x88FFE27A);
            for (int k = 0; k < 12; k++) { double a = k * Math.PI / 6 + now / 4000.0;
                c.drawLine(sx + (float) Math.cos(a) * h * 0.10f, sy + (float) Math.sin(a) * h * 0.10f,
                        sx + (float) Math.cos(a) * h * 0.14f, sy + (float) Math.sin(a) * h * 0.14f, p); }
        }

        // nubes que se desplazan
        if (clouds > 0) {
            if (cx0 == null || cx0.length != clouds) { cx0 = new float[clouds]; cy0 = new float[clouds]; cw0 = new float[clouds];
                for (int i = 0; i < clouds; i++) { cx0[i] = rnd.nextFloat(); cy0[i] = 0.05f + rnd.nextFloat() * 0.35f; cw0[i] = 0.18f + rnd.nextFloat() * 0.2f; } }
            float drift = (0.01f + wWind / 3000f) * dt;
            p.reset(); p.setAntiAlias(true);
            p.setColor(wDay ? (clouds > 5 ? 0xCC9AA3B2 : 0xEEFFFFFF) : 0xAA2A2F44);
            for (int i = 0; i < clouds; i++) {
                cx0[i] += drift; if (cx0[i] > 1.2f) cx0[i] = -0.3f;
                float x = cx0[i] * w, y = cy0[i] * h, cw = cw0[i] * w;
                rf.set(x, y, x + cw, y + cw * 0.28f); c.drawOval(rf, p);
                c.drawCircle(x + cw * 0.35f, y + cw * 0.05f, cw * 0.17f, p);
                c.drawCircle(x + cw * 0.62f, y + cw * 0.08f, cw * 0.13f, p);
            }
        }

        // lluvia o nieve
        if (rain || snow) {
            int n = (int) ((snow ? 160 : 260) * heavy) + 40;
            if (dx == null || dx.length != n) { dx = new float[n]; dy = new float[n];
                for (int i = 0; i < n; i++) { dx[i] = rnd.nextFloat(); dy[i] = rnd.nextFloat(); } }
            p.reset(); p.setAntiAlias(true);
            float wind = 0.15f + wWind / 60f;
            for (int i = 0; i < n; i++) {
                if (snow) { dy[i] += dt * (0.08f + (i % 5) * 0.02f); dx[i] += dt * 0.03f * (float) Math.sin(now / 700.0 + i); }
                else { dy[i] += dt * (1.1f + (i % 4) * 0.25f) * (0.7f + heavy * 0.6f); dx[i] += dt * wind * 0.3f; }
                if (dy[i] > 1f) { dy[i] -= 1f; dx[i] = rnd.nextFloat(); }
                if (dx[i] > 1f) dx[i] -= 1f;
                float x = dx[i] * w, y = dy[i] * h;
                if (snow) { p.setColor(0xDDFFFFFF); c.drawCircle(x, y, 1.5f + (i % 3), p); }
                else { p.setColor(0x99BFD9FF); p.setStrokeWidth(1.6f); c.drawLine(x, y, x - wind * h * 0.015f, y - h * 0.035f, p); }
            }
        }
        if (fog) { p.reset(); p.setColor(0x66C8CCD4); c.drawRect(0, h * 0.35f, w, h, p); }
        if (storm) {
            if (now > flashUntil + 4000 && rnd.nextFloat() < 0.01f) flashUntil = now + 120;
            if (now < flashUntil) { p.reset(); p.setColor(0x99FFFFFF); c.drawRect(0, 0, w, h, p); }
        }

        // velocidad y datos
        int fg = 0xFFFFFFFF;
        text(c, String.valueOf(Math.round(shown)), w * 0.5f, h * 0.66f, h * 0.40f, fg, boldUp, Paint.Align.CENTER, h * 0.03f);
        text(c, "km/h", w * 0.5f, h * 0.76f, h * 0.055f, 0xDDFFFFFF, boldUp, Paint.Align.CENTER, h * 0.01f);
        String temp = Float.isNaN(wTemp) ? "--" : Math.round(wTemp) + "°";
        text(c, temp, w * 0.06f, h * 0.16f, h * 0.10f, fg, boldUp, Paint.Align.LEFT, h * 0.015f);
        text(c, wDesc(), w * 0.06f, h * 0.23f, h * 0.045f, 0xDDFFFFFF, boldUp, Paint.Align.LEFT, h * 0.01f);
        text(c, time(), w * 0.94f, h * 0.93f, h * 0.05f, fg, boldUp, Paint.Align.RIGHT, h * 0.01f);
        text(c, kmS() + " km · máx " + max, w * 0.06f, h * 0.93f, h * 0.045f, fg, boldUp, Paint.Align.LEFT, h * 0.01f);
    }
}
