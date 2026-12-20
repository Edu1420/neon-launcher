package es.edu.neonlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Pantalla principal premium: se dibuja entera en un lienzo de 1280×720 que se escala a la radio. */
public class HomeOverlay extends View {
    interface Actions { void onDock(int i, boolean longPress); void onTrip(); void onClockLong(); }

    static final String[] DOCK = {"CarPlay", "Mapa", "Velo + GPS", "Radio", "LEDs", "Ajustes", "Apps"};
    static final int ICE = 0xFF8FDBFF;
    private static final Locale ES = new Locale("es", "ES");

    private final Actions actions;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface light = Typeface.create("sans-serif-light", Typeface.NORMAL),
            reg = Typeface.create("sans-serif", Typeface.NORMAL), med = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Bitmap car;
    private final RectF rf = new RectF();
    private final GestureDetector gd;
    private float s = 1, ox = 0, oy = 0;

    float tripKm = 0, weekKm = 0; long tripMs = 0; int tripMax = 0;
    String greeting = "Hola, Edu";
    String videoKey = "poco_nuboso";

    public HomeOverlay(Context c, Actions a) {
        super(c);
        actions = a;
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        car = BitmapFactory.decodeResource(getResources(), R.drawable.car_side, o);
        gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) { return hit(e, false); }
            @Override public void onLongPress(MotionEvent e) { hit(e, true); }
        });
    }

    @Override public boolean onTouchEvent(MotionEvent e) { return gd.onTouchEvent(e); }

    private boolean hit(MotionEvent e, boolean longPress) {
        float x = (e.getX() - ox) / s, y = (e.getY() - oy) / s;
        if (y >= 570 && y <= 694 && x >= 40 && x <= 1240) {
            int i = (int) ((x - 40) / (1200f / DOCK.length));
            actions.onDock(Math.max(0, Math.min(DOCK.length - 1, i)), longPress);
            return true;
        }
        if (x >= 950 && x <= 1250 && y >= 300 && y <= 500) { actions.onTrip(); return true; }
        if (longPress && x < 400 && y < 250) { actions.onClockLong(); return true; }
        return false;
    }

    // ---------- dibujo ----------
    private void txt(Canvas c, String str, float x, float y, float size, int col, Typeface tf, Paint.Align al) {
        t.setTypeface(tf); t.setTextSize(size); t.setColor(col); t.setTextAlign(al);
        t.setShadowLayer(3, 0, 1, 0x66000000);
        c.drawText(str, x, y, t);
    }

    private String fit(String str, float size, Typeface tf, float maxW) {
        t.setTypeface(tf); t.setTextSize(size);
        if (t.measureText(str) <= maxW) return str;
        while (str.length() > 1 && t.measureText(str + "…") > maxW) str = str.substring(0, str.length() - 1);
        return str + "…";
    }

    private void glass(Canvas c, float x, float y, float w, float h, float r) {
        rf.set(x, y, x + w, y + h);
        p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(0x66101A26);
        c.drawRoundRect(rf, r, r, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f); p.setColor(0x2EFFFFFF);
        c.drawRoundRect(rf, r, r, p);
        p.setStyle(Paint.Style.FILL);
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        s = Math.min(w / 1280f, h / 720f);
        ox = (w - 1280 * s) / 2f; oy = (h - 720 * s) / 2f;
        boolean night = Wx.isNight();
        boolean rain = videoKey.startsWith("lluvia") || videoKey.startsWith("tormenta");

        // velo para que se lea sobre el vídeo
        p.setShader(null); p.setStyle(Paint.Style.FILL);
        p.setColor(Wx.lightBackground(videoKey) ? 0x47000000 : 0x1F000000);
        c.drawRect(0, 0, w, h, p);
        p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x40000000, 0x00000000, 0x73000000}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        c.save();
        c.translate(ox, oy);
        c.scale(s, s);

        // reloj y saludo
        Date now = new Date();
        txt(c, new SimpleDateFormat("HH:mm", ES).format(now), 40, 165, 120, 0xFFFFFFFF, light, Paint.Align.LEFT);
        String d = new SimpleDateFormat("EEEE, d 'de' MMMM", ES).format(now);
        txt(c, d.substring(0, 1).toUpperCase(ES) + d.substring(1), 44, 205, 24, 0xFFFFFFFF, reg, Paint.Align.LEFT);
        txt(c, greeting, 44, 240, 20, 0xFFE6ECF2, reg, Paint.Align.LEFT);

        // capota
        String[] cap = Wx.capota();
        glass(c, 40, 268, 345, 78, 22);
        txt(c, cap[0], 62, 302, 24, 0xFFFFFFFF, reg, Paint.Align.LEFT);
        txt(c, fit(cap[1], 19, reg, 270), 100, 300, 19, 0xFFFFFFFF, reg, Paint.Align.LEFT);
        txt(c, fit(cap[2], 14, reg, 270), 100, 326, 14, 0xFFDDE6EE, reg, Paint.Align.LEFT);

        // tráfico
        glass(c, 40, 360, 250, 150, 22);
        txt(c, "TRÁFICO · DGT", 60, 388, 13, 0xFFDDE6EE, med, Paint.Align.LEFT);
        if (Traffic.list.isEmpty()) {
            txt(c, Traffic.status.equals("Sin incidencias") ? "\u2713" : "\u2022", 60, 422, 20, 0xFFFFFFFF, reg, Paint.Align.LEFT);
            txt(c, Traffic.status, 92, 418, 16, 0xFFFFFFFF, reg, Paint.Align.LEFT);
            txt(c, Traffic.status.equals("Sin incidencias") ? "en 15 km a la redonda" : "Necesita conexión (SIM)", 92, 438, 13, 0xFFC9D2DC, reg, Paint.Align.LEFT);
        } else {
            for (int i = 0; i < Math.min(2, Traffic.list.size()); i++) {
                Traffic.Inc inc = Traffic.list.get(i);
                float y = 418 + i * 48;
                txt(c, inc.icon, 60, y + 4, 20, 0xFFFFD36B, reg, Paint.Align.LEFT);
                String l1 = inc.road + (inc.km != null ? " km " + inc.km : "");
                txt(c, fit(l1, 16, reg, 180), 92, y, 16, 0xFFFFFFFF, reg, Paint.Align.LEFT);
                txt(c, fit(inc.label + String.format(ES, " · a %.0f km", inc.dist), 13, reg, 180), 92, y + 20, 13, 0xFFC9D2DC, reg, Paint.Align.LEFT);
            }
        }

        // tiempo estilo iPhone
        glass(c, 850, 60, 400, 215, 26);
        int code = Wx.codeNow();
        txt(c, Float.isNaN(Wx.temp) || code < 0 ? "--°" : Math.round(Wx.temp) + "°", 878, 150, 78, 0xFFFFFFFF, light, Paint.Align.LEFT);
        txt(c, Wx.desc(code), 1020, 112, 24, 0xFFFFFFFF, reg, Paint.Align.LEFT);
        if (!Float.isNaN(Wx.tmax) && code >= 0)
            txt(c, "Máx. " + Math.round(Wx.tmax) + "°  Mín. " + Math.round(Wx.tmin) + "°", 1020, 145, 18, 0xFFDDE6EE, reg, Paint.Align.LEFT);
        for (int i = 0; i < 4; i++) {
            if (Wx.hLabel[i] == null || code < 0) break;
            float cx = 895 + i * 78;
            txt(c, Wx.hLabel[i], cx, 195, 15, 0xFFDDE6EE, reg, Paint.Align.CENTER);
            int sc = Wx.hCode[i];
            txt(c, Wx.symbol(sc, Wx.hNight[i]), cx, 228, 22, sc <= 1 && !Wx.hNight[i] ? 0xFFFFD36B : 0xFFFFFFFF, reg, Paint.Align.CENTER);
            txt(c, Wx.hTemp[i] + "°", cx, 258, 17, 0xFFFFFFFF, reg, Paint.Align.CENTER);
        }

        // coche
        drawCar(c, night, rain);

        // viaje de hoy (toque: velocímetro)
        glass(c, 950, 300, 300, 200, 24);
        long min = tripMs / 60000;
        txt(c, "HOY", 974, 335, 15, 0xFFDDE6EE, med, Paint.Align.LEFT);
        txt(c, String.format(ES, "%.1f km", tripKm), 974, 378, 38, 0xFFFFFFFF, light, Paint.Align.LEFT);
        txt(c, String.format(ES, "%d:%02d h al volante", min / 60, min % 60), 974, 410, 17, 0xFFDDE6EE, reg, Paint.Align.LEFT);
        int avg = tripMs > 60000 ? Math.round(tripKm / (tripMs / 3600000f)) : 0;
        txt(c, String.format(ES, "Máx. %d km/h  ·  media %d", tripMax, avg), 974, 440, 17, 0xFFDDE6EE, reg, Paint.Align.LEFT);
        txt(c, String.format(ES, "Esta semana: %.0f km", weekKm), 974, 475, 15, 0xFFB9C3CE, reg, Paint.Align.LEFT);

        // dock
        glass(c, 40, 570, 1200, 124, 30);
        float step = 1200f / DOCK.length;
        for (int i = 0; i < DOCK.length; i++) {
            float cx = 40 + step * (i + .5f);
            if (i == 0) {
                rf.set(cx - step * .44f, 580, cx + step * .44f, 684);
                p.setColor(0x2E8FDBFF); c.drawRoundRect(rf, 22, 22, p);
            }
            icon(c, i, cx, 620, 52);
            txt(c, DOCK[i], cx, 674, 15, 0xFFFFFFFF, reg, Paint.Align.CENTER);
        }
        c.restore();
    }

    private void drawCar(Canvas c, boolean night, boolean rain) {
        if (car == null) return;
        float cw = 470, sc = cw / car.getWidth(), ch = car.getHeight() * sc;
        float cx = 560, cy = 440, left = cx - cw / 2, top = cy - ch / 2, bottom = top + ch;
        // sombra
        c.save();
        c.scale(1, 0.09f, cx, bottom - 4);
        p.setShader(new RadialGradient(cx, bottom - 4, cw * .5f, 0xBF000000, 0x00000000, Shader.TileMode.CLAMP));
        c.drawCircle(cx, bottom - 4, cw * .5f, p);
        p.setShader(null);
        c.restore();
        // reflejo en suelo mojado
        if (rain) {
            int layer = c.saveLayer(left - 20, bottom, left + cw + 20, bottom + ch * .7f, null);
            Matrix m = new Matrix();
            m.setScale(sc, -sc * .9f);
            m.postTranslate(left, bottom + ch * .9f);
            Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(car, m, bp);
            Paint mask = new Paint();
            mask.setShader(new LinearGradient(0, bottom, 0, bottom + ch * .6f, 0x73000000, 0x00000000, Shader.TileMode.CLAMP));
            mask.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
            c.drawRect(left - 20, bottom, left + cw + 20, bottom + ch * .7f, mask);
            c.restoreToCount(layer);
            p.setColor(0x1AFFFFFF); p.setStrokeWidth(1);
            for (int k = 0; k < 6; k++) { float yy = bottom + 8 + k * 9; c.drawLine(cx - cw * .45f + k * 7, yy, cx + cw * .45f - k * 7, yy, p); }
        }
        rf.set(left, top, left + cw, bottom);
        c.drawBitmap(car, null, rf, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        // faros y pilotos de noche (o con lluvia)
        if (night || rain) {
            float fx = left + cw * .935f, fy = top + ch * .42f;
            Path beam = new Path();
            beam.moveTo(fx, fy - 6); beam.lineTo(fx + 150, fy - 35); beam.lineTo(fx + 150, fy + 45); beam.lineTo(fx, fy + 8); beam.close();
            p.setShader(new LinearGradient(fx, fy, fx + 150, fy, 0x8CFFF8D9, 0x00FFF8D9, Shader.TileMode.CLAMP));
            c.drawPath(beam, p);
            p.setShader(new RadialGradient(fx, fy, 40, 0xFFFFFFF2, 0x00FFFFF2, Shader.TileMode.CLAMP));
            c.drawCircle(fx, fy, 40, p);
            float tx = left + cw * .065f, ty = top + ch * .30f;
            p.setShader(new RadialGradient(tx, ty, 45, 0xF2FF1A1A, 0x00FF0000, Shader.TileMode.CLAMP));
            c.drawCircle(tx, ty, 45, p);
            p.setShader(null);
        }
    }

    private void icon(Canvas c, int i, float cx, float cy, float sz) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(sz * .08f); p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(i == 0 || i == 2 ? ICE : 0xFFFFFFFF);
        switch (i) {
            case 0: { // coche
                float s2 = sz * .9f;
                rf.set(cx - s2 * .6f, cy - s2 * .05f, cx + s2 * .6f, cy + s2 * .4f); c.drawRoundRect(rf, s2 * .12f, s2 * .12f, p);
                Path pa = new Path(); pa.moveTo(cx - s2 * .42f, cy - s2 * .05f); pa.lineTo(cx - s2 * .28f, cy - s2 * .35f); pa.lineTo(cx + s2 * .28f, cy - s2 * .35f); pa.lineTo(cx + s2 * .42f, cy - s2 * .05f);
                c.drawPath(pa, p);
                c.drawCircle(cx - s2 * .33f, cy + s2 * .17f, s2 * .09f, p); c.drawCircle(cx + s2 * .33f, cy + s2 * .17f, s2 * .09f, p);
                break;
            }
            case 1: { // mapa
                p.setStyle(Paint.Style.FILL); p.setColor(0xFFF2A93B);
                rf.set(cx - sz * .4f, cy - sz * .4f, cx + sz * .4f, cy + sz * .4f); c.drawRoundRect(rf, sz * .18f, sz * .18f, p);
                p.setStyle(Paint.Style.STROKE); p.setColor(0xFFFFFFFF); c.drawCircle(cx, cy, sz * .18f, p);
                break;
            }
            case 2: // pantalla dividida
                c.drawRect(cx - sz * .42f, cy - sz * .3f, cx + sz * .42f, cy + sz * .3f, p);
                c.drawLine(cx, cy - sz * .3f, cx, cy + sz * .3f, p);
                break;
            case 3: // radio
                rf.set(cx - sz * .4f, cy - sz * .2f, cx + sz * .4f, cy + sz * .3f); c.drawRoundRect(rf, sz * .08f, sz * .08f, p);
                c.drawCircle(cx - sz * .16f, cy + sz * .05f, sz * .12f, p);
                c.drawLine(cx + sz * .06f, cy - sz * .04f, cx + sz * .28f, cy - sz * .04f, p);
                c.drawLine(cx + sz * .06f, cy + sz * .12f, cx + sz * .28f, cy + sz * .12f, p);
                c.drawLine(cx - sz * .26f, cy - sz * .2f, cx + sz * .16f, cy - sz * .42f, p);
                break;
            case 4: { // LEDs
                p.setStrokeWidth(sz * .1f);
                int[] cols = {0xFFFF0080, 0xFFFF6000, 0xFF00FF00, 0xFF0080FF};
                rf.set(cx - sz * .32f, cy - sz * .32f, cx + sz * .32f, cy + sz * .32f);
                for (int k = 0; k < 4; k++) { p.setColor(cols[k]); c.drawArc(rf, k * 90, 80, false, p); }
                break;
            }
            case 5: { // engranaje
                p.setStrokeWidth(sz * .09f);
                c.drawCircle(cx, cy, sz * .22f, p);
                for (int k = 0; k < 8; k++) {
                    double a = Math.toRadians(k * 45);
                    c.drawLine(cx + (float) Math.cos(a) * sz * .27f, cy + (float) Math.sin(a) * sz * .27f,
                            cx + (float) Math.cos(a) * sz * .40f, cy + (float) Math.sin(a) * sz * .40f, p);
                }
                break;
            }
            default: { // apps
                p.setStyle(Paint.Style.FILL);
                for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++)
                    c.drawRect(cx - sz * .36f + a * sz * .26f, cy - sz * .36f + b * sz * .26f,
                            cx - sz * .16f + a * sz * .26f, cy - sz * .16f + b * sz * .26f, p);
            }
        }
        p.setStyle(Paint.Style.FILL);
    }
}
