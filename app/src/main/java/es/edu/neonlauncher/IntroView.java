package es.edu.neonlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

/** Intro de arranque: letrero de neón que parpadea al encenderse y se desvanece. */
public class IntroView extends View {
    private static final long DURATION = 3200;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scan = new Paint();
    private final String line1, line2;
    private long start = -1;

    public IntroView(Context c, String line1, String line2) {
        super(c);
        this.line1 = line1;
        this.line2 = line2;
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC));
        p.setTextAlign(Paint.Align.CENTER);
        scan.setColor(0x22000000);
        setClickable(true); // tapa los toques mientras dura
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
    }

    private void finish() {
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
    }

    @Override protected void onDraw(Canvas c) {
        if (start < 0) start = SystemClock.uptimeMillis();
        long t = SystemClock.uptimeMillis() - start;
        if (t > DURATION) { post(new Runnable() { @Override public void run() { finish(); } }); return; }
        int w = getWidth(), h = getHeight();

        float fade = t > DURATION - 700 ? (DURATION - t) / 700f : 1f;
        int bgA = (int) (255 * fade);
        p.setShader(new LinearGradient(0, 0, 0, h, (bgA << 24) | 0x0B0620, (bgA << 24) | 0x2A0B4A, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        // Parpadeo típico de tubo de neón al encenderse
        boolean on = t > 300 && !(t > 450 && t < 560) && !(t > 700 && t < 760) && !(t > 900 && t < 930);
        float a = on ? fade : 0.12f * fade;

        p.setTextSize(h * 0.20f);
        p.setColor(0xFFFF2D95);
        p.setAlpha((int) (255 * a));
        p.setShadowLayer(h * 0.04f, 0, 0, 0xFFFF2D95);
        c.drawText(line1, w / 2f, h * 0.50f, p);

        if (t > 1100) {
            float a2 = Math.min(1f, (t - 1100) / 500f) * fade;
            p.setTextSize(h * 0.07f);
            p.setColor(0xFF2DE2E6);
            p.setAlpha((int) (255 * a2));
            p.setShadowLayer(h * 0.02f, 0, 0, 0xFF2DE2E6);
            c.drawText(line2, w / 2f, h * 0.64f, p);
        }
        p.clearShadowLayer();

        // Línea de horizonte que se expande
        float k = Math.min(1f, t / 1200f);
        p.setColor(0xFF506EFF);
        p.setAlpha((int) (255 * fade));
        c.drawRect(w / 2f - w * 0.4f * k, h * 0.70f, w / 2f + w * 0.4f * k, h * 0.70f + Math.max(2, h * 0.005f), p);

        // Líneas de barrido tipo CRT
        if (fade > 0.5f) for (int y = 0; y < h; y += 4) c.drawRect(0, y, w, y + 1, scan);

        postInvalidateOnAnimation();
    }
}
