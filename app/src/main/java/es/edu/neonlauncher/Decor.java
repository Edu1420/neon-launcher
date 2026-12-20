package es.edu.neonlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Detalles de videojuego: estrellas de búsqueda, mira y munición. */
final class Decor {
    private Decor() {}

    static void glow(Paint p, float r, int color) {
        p.setShadowLayer(r, 0, 0, color);
    }

    /** 5 estrellas: se encienden según la velocidad (una cada 30 km/h). */
    static class StarsView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int lit = 0;

        StarsView(Context c) {
            super(c);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        void setSpeed(int kmh) {
            int n = Math.min(5, kmh / 30);
            if (n != lit) { lit = n; invalidate(); }
        }

        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), R = h * 0.42f, step = R * 2.6f;
            for (int k = 0; k < 5; k++) {
                Path s = star(R * 1.1f + k * step, h / 2f, R);
                if (k < lit) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFFFFFFFF);
                } else {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(R * 0.16f);
                    p.setColor(0x99FFFFFF);
                }
                glow(p, R * 0.6f, 0xFFFFFFFF);
                c.drawPath(s, p);
            }
        }

        private static Path star(float cx, float cy, float R) {
            Path p = new Path();
            for (int k = 0; k < 10; k++) {
                double ang = -Math.PI / 2 + k * Math.PI / 5;
                float rr = (k % 2 == 0) ? R : R * 0.45f;
                float x = cx + (float) (rr * Math.cos(ang)), y = cy + (float) (rr * Math.sin(ang));
                if (k == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
            p.close();
            return p;
        }
    }

    /** Mira de punto de mira alrededor del velocímetro. */
    static class CrosshairView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int color = 0xFFFF2D95;
        private String text = "0";
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);

        void setColor(int c) { if (c != color) { color = c; invalidate(); } }
        void setText(String t) {
            if (!t.equals(text)) {
                text = t;
                try { frac = Math.min(1f, Integer.parseInt(t) / 200f); } catch (Exception e) { frac = 0f; }
                invalidate();
            }
        }

        private final boolean premium;
        private float frac = 0f;

        CrosshairView(Context c) {
            super(c);
            premium = MainActivity.isPremium(c);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            p.setStyle(Paint.Style.STROKE);
        }

        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy) * 0.80f;
            if (premium) {
                android.graphics.RectF rf = new android.graphics.RectF(cx - r, cy - r, cx + r, cy + r);
                p.setShader(null); p.clearShadowLayer();
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(r * 0.05f); p.setColor(0x1FFFFFFF);
                c.drawArc(rf, 135, 270, false, p);
                p.setColor(color); p.setShadowLayer(r * 0.08f, 0, 0, color);
                c.drawArc(rf, 135, Math.max(0.5f, 270 * frac), false, p);
                p.clearShadowLayer();
                tp.setTypeface(android.graphics.Typeface.create("sans-serif-thin", android.graphics.Typeface.NORMAL));
                tp.setTextAlign(Paint.Align.CENTER); tp.setColor(0xFFFFFFFF); tp.clearShadowLayer();
                tp.setTextSize(r * 0.80f);
                Paint.FontMetrics fm = tp.getFontMetrics();
                c.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f - r * 0.05f, tp);
                tp.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
                tp.setTextSize(r * 0.16f); tp.setColor(0xFF8E99A6);
                c.drawText("km/h", cx, cy + r * 0.55f, tp);
                return;
            }
            p.setColor(color);
            glow(p, r * 0.08f, color);
            p.setStrokeWidth(r * 0.03f);
            c.drawCircle(cx, cy, r, p);
            p.setAlpha(120);
            p.setStrokeWidth(r * 0.018f);
            c.drawCircle(cx, cy, r * 0.78f, p);
            p.setAlpha(255);
            p.setStrokeWidth(r * 0.04f);
            c.drawLine(cx, cy - r * 0.82f, cx, cy - r * 1.18f, p);
            c.drawLine(cx, cy + r * 0.82f, cx, cy + r * 1.18f, p);
            c.drawLine(cx - r * 0.82f, cy, cx - r * 1.18f, cy, p);
            c.drawLine(cx + r * 0.82f, cy, cx + r * 1.18f, cy, p);

            // Velocidad centrada dentro de la mira
            tp.setTypeface(MainActivity.font());
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setColor(color);
            tp.setTextSize(r * 0.72f);
            tp.setShadowLayer(r * 0.10f, 0, 0, color);
            Paint.FontMetrics fm = tp.getFontMetrics();
            float base = cy - (fm.ascent + fm.descent) / 2f - r * 0.08f;
            c.drawText(text, cx, base, tp);
            tp.setTextSize(r * 0.20f);
            tp.setShadowLayer(r * 0.05f, 0, 0, color);
            c.drawText("km/h", cx, cy + r * 0.52f, tp);
        }
    }

    /** Cargador de balas decorativo. */
    static class AmmoView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint brass = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        AmmoView(Context c) {
            super(c);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            p.setColor(0xFFFFC94A);
            brass.setColor(0xFFB87333);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            int n = 6;
            float bh = h / (n * 2.1f), gap = (h - n * bh) / (n - 1);
            glow(p, bh * 0.8f, 0xFFFFC94A);
            for (int k = 0; k < n; k++) {
                float y = k * (bh + gap);
                rf.set(0, y, w, y + bh);
                c.drawRoundRect(rf, bh / 2f, bh / 2f, p);
                c.drawRect(0, y, w * 0.25f, y + bh, brass);
            }
        }
    }
}
