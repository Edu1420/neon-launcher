package es.edu.neonlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

/** Fondo animado: atardecer neón con sol a rayas y rejilla en perspectiva. */
public class NeonBackgroundView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader sky, sun, ground;
    private float offset = 0f;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            offset += 0.015f;
            if (offset >= 1f) offset -= 1f;
            invalidate();
            postDelayed(this, 50);
        }
    };

    public NeonBackgroundView(Context c) {
        super(c);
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
        float hz = h * 0.60f;
        sky = new LinearGradient(0, 0, 0, hz,
                new int[]{0xFF0B0620, 0xFF2A0B4A, 0xFF8A1A6B, 0xFFFF4F8B},
                new float[]{0f, 0.45f, 0.82f, 1f}, Shader.TileMode.CLAMP);
        float r = h * 0.24f, cy = hz - r * 0.30f;
        sun = new LinearGradient(0, cy - r, 0, cy + r, 0xFFFFD36B, 0xFFFF2D95, Shader.TileMode.CLAMP);
        ground = new LinearGradient(0, hz, 0, h, 0xFF1A0833, 0xFF05020D, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0 || sky == null) return;
        float hz = h * 0.60f, cx = w * 0.70f;

        paint.setShader(sky);
        c.drawRect(0, 0, w, hz, paint);

        // Sol con franjas
        float r = h * 0.24f, cy = hz - r * 0.30f;
        c.save();
        c.clipRect(0, 0, w, hz);
        paint.setShader(sun);
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
        paint.setColor(0xFFB0246F);
        for (int i = 0; i < 6; i++) {
            float y = cy + r * 0.05f + i * r * 0.17f;
            float th = r * 0.025f + i * r * 0.012f;
            c.drawRect(cx - r, y, cx + r, y + th, paint);
        }
        c.restore();

        // Suelo
        paint.setShader(ground);
        c.drawRect(0, hz, w, h, paint);
        paint.setShader(null);

        // Rejilla en perspectiva
        line.setColor(0xFFFF2D95);
        line.setStrokeWidth(2f);
        for (int i = -16; i <= 16; i++) {
            line.setAlpha(150);
            c.drawLine(cx + i * w * 0.015f, hz, cx + i * w * 0.16f, h, line);
        }
        for (int k = 0; k < 14; k++) {
            float t = (k + offset) / 14f;
            float y = hz + (h - hz) * t * t;
            line.setAlpha((int) (40 + 200 * t));
            c.drawLine(0, y, w, y, line);
        }
        // Línea de horizonte brillante
        line.setColor(0xFF2DE2E6);
        line.setAlpha(255);
        line.setStrokeWidth(3f);
        c.drawLine(0, hz, w, hz, line);
    }
}
