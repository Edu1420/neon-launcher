package es.edu.neonlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/**
 * Fondo: atardecer de Florida con sol a rayas, edificios art déco, palmeras
 * y una rejilla neón que se mueve. La parte fija se pinta una vez en un bitmap.
 */
public class NeonBackgroundView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap staticLayer;
    private Shader ground;
    private float offset = 0f;
    private int gridColor = 0xFFFF3CA0;
    private int mode = -1; // 0 día, 1 atardecer, 2 noche

    static int modeForHour(int h) {
        if (h >= 8 && h < 17) return 0;
        if (h >= 17 && h < 21) return 1;
        return 2;
    }

    /** Cambia el modo de cielo; repinta la capa fija si cambia. */
    public void setMode(int m) {
        if (m == mode) return;
        mode = m;
        if (getWidth() > 0) rebuild(getWidth(), getHeight());
    }

    public void setGridColor(int c) { gridColor = c; }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            offset += 0.015f;
            if (offset >= 1f) offset -= 1f;
            invalidate();
            postDelayed(this, 50);
        }
    };

    private final boolean premium;

    public NeonBackgroundView(Context c) {
        super(c);
        premium = MainActivity.isPremium(c);
        line.setStyle(Paint.Style.STROKE);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removeCallbacks(tick);
        post(tick);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (w <= 0 || h <= 0) return;
        rebuild(w, h);
    }

    private void rebuild(int w, int h) {
        if (mode < 0) mode = modeForHour(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY));
        float hz = h * 0.66f;
        ground = new LinearGradient(0, hz, 0, h, 0xFF2A0F45, 0xFF07030F, Shader.TileMode.CLAMP);
        if (staticLayer != null) staticLayer.recycle();
        staticLayer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        drawStatic(new Canvas(staticLayer), w, h, hz);
    }

    private void drawStatic(Canvas c, int w, int h, float hz) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (premium) {
            int md = mode < 0 ? modeForHour(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) : mode;
            if (md == 0) {          // día: cielo claro
                p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF7FA7CF, 0xFFAFC6DD, 0xFFD9E2EA}, null, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
                p.setShader(new android.graphics.RadialGradient(w * 0.85f, -h * 0.1f, h * 0.9f, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
                return;
            }
            if (md == 1) {          // atardecer
                p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF243651, 0xFF5B5F7E, 0xFFC98E6B}, null, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
                return;
            }
            p.setShader(new LinearGradient(0, 0, w, h, 0xFF06080D, 0xFF0B1322, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(new android.graphics.RadialGradient(w * 0.15f, h * 0.05f, h * 0.9f, 0x338FDBFF, 0x008FDBFF, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(new android.graphics.RadialGradient(w * 0.95f, h * 1.05f, h * 0.8f, 0x224A6CFF, 0x004A6CFF, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            // líneas finas tipo salpicadero
            Paint l = new Paint(Paint.ANTI_ALIAS_FLAG);
            l.setColor(0x0FFFFFFF); l.setStrokeWidth(1);
            for (int i = 0; i < 6; i++) c.drawLine(0, h * (0.55f + i * 0.08f), w, h * (0.45f + i * 0.08f), l);
            return;
        }

        // Cielo
        int[] sky;
        if (mode == 0) sky = new int[]{0xFF3F6FD8, 0xFF7E8FE6, 0xFFE9A0C8, 0xFFFFC994};
        else if (mode == 2) sky = new int[]{0xFF07041A, 0xFF1D0D45, 0xFF5A1C6E, 0xFFB03A7A};
        else sky = new int[]{0xFF3B2F7A, 0xFF8E5BA8, 0xFFE47FA0, 0xFFFFA66B};
        p.setShader(new LinearGradient(0, 0, 0, hz, sky,
                new float[]{0f, 0.40f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, hz, p);
        p.setShader(null);
        if (mode == 2) {
            // Estrellas y luna
            java.util.Random rnd = new java.util.Random(7);
            Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
            for (int i = 0; i < 90; i++) {
                st.setColor(0xFFFFFFFF);
                st.setAlpha(80 + rnd.nextInt(175));
                c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * hz * 0.75f, 1f + rnd.nextFloat() * 1.8f, st);
            }
            st.setColor(0xFFF4EEFF);
            st.setAlpha(255);
            st.setShadowLayer(h * 0.03f, 0, 0, 0xFFC9B8FF);
            c.drawCircle(w * 0.62f, h * 0.14f, h * 0.05f, st);
        }

        // Sol con franjas
        float cx = w * 0.40f, r = h * 0.20f, cy = hz - r * 0.25f;
        c.save();
        c.clipRect(0, 0, w, hz);
        if (mode == 0) { cy = hz - r * 1.2f; }
        p.setShader(new LinearGradient(0, cy - r, 0, cy + r, 0xFFFFE08A, 0xFFFF5FA2, Shader.TileMode.CLAMP));
        if (mode == 2) p.setAlpha(110);
        c.drawCircle(cx, cy, r, p);
        p.setShader(null);
        p.setAlpha(255);
        p.setColor(mode == 0 ? 0xFFE9A0C8 : (mode == 2 ? 0xFF5A1C6E : 0xFFE47FA0));
        for (int i = 0; i < 6; i++) {
            float y = cy + r * 0.05f + i * r * 0.17f;
            c.drawRect(cx - r, y, cx + r, y + r * 0.025f + i * r * 0.012f, p);
        }
        c.restore();

        // Edificios art déco
        float[][] blds = {{0.08f, 0.09f, 0.28f}, {0.18f, 0.06f, 0.38f}, {0.52f, 0.07f, 0.30f},
                {0.60f, 0.10f, 0.45f}, {0.72f, 0.06f, 0.33f}, {0.80f, 0.09f, 0.40f}};
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
        bp.setColor(0xAA7C82E6);
        Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG);
        wp.setColor(0x6EFFD6AA);
        for (float[] b : blds) {
            float x1 = b[0] * w, bw = b[1] * w, x2 = x1 + bw, top = hz - b[2] * h;
            c.drawRect(x1, top, x2, hz, bp);
            c.drawRect(x1 + bw * 0.2f, top - h * 0.03f, x2 - bw * 0.2f, top, bp);
            c.drawRect(x1 + bw * 0.4f, top - h * 0.06f, x2 - bw * 0.4f, top - h * 0.03f, bp);
            for (float yy = top + h * 0.03f; yy < hz - h * 0.03f; yy += h * 0.045f) {
                for (float xx = x1 + bw * 0.12f; xx < x2 - bw * 0.15f; xx += bw * 0.22f) {
                    c.drawRect(xx, yy, xx + bw * 0.12f, yy + h * 0.018f, wp);
                }
            }
        }

        // Suelo
        p.setShader(new LinearGradient(0, hz, 0, h, 0xFF2A0F45, 0xFF07030F, Shader.TileMode.CLAMP));
        c.drawRect(0, hz, w, h, p);
        p.setShader(null);

        // Palmeras (se pintan encima; la rejilla animada va antes en onDraw)
        palm(c, w * 0.40f, h * 1.00f, h * 0.55f, w * 0.02f, 0xC8783880, 0.8f);
        palm(c, w * 0.03f, h * 1.05f, h * 0.80f, w * 0.07f, 0xEB582260, 1f);
        palm(c, w * 0.98f, h * 1.05f, h * 0.84f, -w * 0.08f, 0xEB582260, 1f);
    }

    private static void palm(Canvas c, float bx, float by, float ht, float lean, int color, float scale) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        float tx = bx + lean, ty = by - ht, ctx = bx + lean * 0.1f, cty = by - ht * 0.5f;

        // Tronco curvo que se estrecha
        int n = 20;
        float[] lx = new float[n + 1], ly = new float[n + 1], rx = new float[n + 1], ry = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, u = 1 - t;
            float x = u * u * bx + 2 * u * t * ctx + t * t * tx;
            float y = u * u * by + 2 * u * t * cty + t * t * ty;
            float dx = 2 * u * (ctx - bx) + 2 * t * (tx - ctx);
            float dy = 2 * u * (cty - by) + 2 * t * (ty - cty);
            float len = (float) Math.hypot(dx, dy);
            float nx = -dy / len, ny = dx / len;
            float wd = ht * 0.035f * u + ht * 0.018f * t;
            lx[i] = x + nx * wd; ly[i] = y + ny * wd;
            rx[i] = x - nx * wd; ry[i] = y - ny * wd;
        }
        Path trunk = new Path();
        trunk.moveTo(lx[0], ly[0]);
        for (int i = 1; i <= n; i++) trunk.lineTo(lx[i], ly[i]);
        for (int i = n; i >= 0; i--) trunk.lineTo(rx[i], ry[i]);
        trunk.close();
        c.drawPath(trunk, p);

        // Hojas
        float[][] fronds = {{-172, 0.60f, 0.55f}, {-148, 0.66f, 0.42f}, {-120, 0.50f, 0.30f},
                {-95, 0.36f, 0.15f}, {-68, 0.46f, 0.28f}, {-40, 0.62f, 0.42f},
                {-12, 0.62f, 0.55f}, {165, 0.42f, 0.75f}, {15, 0.45f, 0.75f}};
        int N = 24;
        for (float[] f : fronds) {
            double a = Math.toRadians(f[0]);
            float L = ht * f[1] * scale, droop = f[2];
            float[] ux = new float[N + 1], uy = new float[N + 1], dx2 = new float[N + 1], dy2 = new float[N + 1];
            for (int i = 0; i <= N; i++) {
                float t = i / (float) N;
                float x = tx + (float) Math.cos(a) * L * t;
                float y = ty + (float) Math.sin(a) * L * t + droop * L * t * t;
                float ddx = (float) Math.cos(a) * L, ddy = (float) Math.sin(a) * L + 2 * droop * L * t;
                float len = (float) Math.hypot(ddx, ddy);
                float px = -ddy / len, py = ddx / len, ex = ddx / len, ey = ddy / len;
                float wf = (float) (ht * 0.075f * scale * Math.pow(Math.sin(Math.PI * Math.min(t * 1.15f, 1f)), 0.7));
                float jag = (i % 2 == 0) ? 1f : 0.45f;
                ux[i] = x + px * wf * jag + ex * wf * 0.25f;
                uy[i] = y + py * wf * jag + ey * wf * 0.25f + wf * 0.15f;
                dx2[i] = x - px * wf * jag + ex * wf * 0.25f;
                dy2[i] = y - py * wf * jag + ey * wf * 0.25f + wf * 0.15f;
            }
            Path leaf = new Path();
            leaf.moveTo(ux[0], uy[0]);
            for (int i = 1; i <= N; i++) leaf.lineTo(ux[i], uy[i]);
            for (int i = N; i >= 0; i--) leaf.lineTo(dx2[i], dy2[i]);
            leaf.close();
            c.drawPath(leaf, p);
        }
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0 || staticLayer == null) return;
        float hz = h * 0.66f, cx = w * 0.40f;

        c.drawBitmap(staticLayer, 0, 0, null);
        if (premium) {
            // barrido de luz lento y suave
            float t = (System.currentTimeMillis() % 9000) / 9000f;
            float x = -w * 0.4f + t * w * 1.8f;
            paint.setShader(new LinearGradient(x - w * 0.25f, 0, x + w * 0.25f, h,
                    new int[]{0x00FFFFFF, 0x0AFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            postInvalidateDelayed(60);
            return;
        }
        c.drawColor(0x33000000);

        // Rejilla neón animada sobre el suelo (las palmeras quedan semitapadas, da profundidad)
        line.setColor(gridColor);
        line.setStrokeWidth(2f);
        for (int i = -16; i <= 16; i++) {
            line.setAlpha(120);
            c.drawLine(cx + i * w * 0.015f, hz, cx + i * w * 0.16f, h, line);
        }
        for (int k = 0; k < 12; k++) {
            float t = (k + offset) / 12f;
            float y = hz + (h - hz) * t * t;
            line.setAlpha((int) (30 + 170 * t));
            c.drawLine(0, y, w, y, line);
        }
        line.setColor(0xFF506EFF);
        line.setAlpha(255);
        line.setStrokeWidth(3f);
        c.drawLine(0, hz, w, hz, line);
    }
}
