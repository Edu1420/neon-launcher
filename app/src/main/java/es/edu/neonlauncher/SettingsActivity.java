package es.edu.neonlauncher;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Ajustes: avisos por WhatsApp. */
public class SettingsActivity extends Activity {
    private SharedPreferences prefs;

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    TextView label(String t, float sp, int color) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(color);
        v.setTypeface(MainActivity.font());
        v.setShadowLayer(dp(6), 0, 0, color);
        return v;
    }

    EditText field(String hint, String value, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setInputType(type);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(0x88FFFFFF);
        e.setSingleLine(true);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x99120A26);
        g.setCornerRadius(dp(12));
        g.setStroke(dp(2), 0xFF2DE2E6);
        e.setBackground(g);
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        return e;
    }

    Switch toggle(String text, final String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(text);
        s.setTextColor(Color.WHITE);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        s.setChecked(prefs.getBoolean(key, def));
        s.setPadding(0, dp(8), 0, dp(8));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                prefs.edit().putBoolean(key, on).apply();
            }
        });
        return s;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = Notifier.prefs(this);

        FrameLayout root = new FrameLayout(this);
        root.addView(new NeonBackgroundView(this), new FrameLayout.LayoutParams(-1, -1));
        View scrim = new View(this);
        scrim.setBackgroundColor(0xAA000000);
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(40), dp(24), dp(40), dp(24));
        sv.addView(col);
        root.addView(sv, new FrameLayout.LayoutParams(-1, -1));

        col.addView(label("AVISOS POR WHATSAPP", 30, 0xFFFF2D95));
        TextView help = label("Con CallMeBot (gratis, uso personal). Escribe tu número con prefijo (+34…) y la API key que te dio el bot.", 15, 0xFFCCCCFF);
        help.setShadowLayer(0, 0, 0, 0);
        help.setPadding(0, dp(6), 0, dp(14));
        col.addView(help);

        final EditText phone = field("+34 600 000 000", prefs.getString("waPhone", ""), InputType.TYPE_CLASS_PHONE);
        col.addView(phone, new LinearLayout.LayoutParams(-1, -2));
        View gap = new View(this);
        col.addView(gap, new LinearLayout.LayoutParams(1, dp(10)));
        final EditText key = field("API key", prefs.getString("waKey", ""), InputType.TYPE_CLASS_NUMBER);
        col.addView(key, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setPadding(0, dp(14), 0, dp(14));
        Button save = new Button(this);
        save.setText("Guardar");
        Button test = new Button(this);
        test.setText("Mandar prueba");
        btns.addView(save);
        btns.addView(test);
        col.addView(btns);

        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.edit().putString("waPhone", phone.getText().toString().trim())
                        .putString("waKey", key.getText().toString().trim()).apply();
                Toast.makeText(SettingsActivity.this, "Guardado", Toast.LENGTH_SHORT).show();
            }
        });
        test.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.edit().putString("waPhone", phone.getText().toString().trim())
                        .putString("waKey", key.getText().toString().trim()).apply();
                Toast.makeText(SettingsActivity.this, "Enviando…", Toast.LENGTH_SHORT).show();
                new Thread(new Runnable() {
                    @Override public void run() {
                        final boolean ok = Notifier.post(SettingsActivity.this,
                                "★ Neon Launcher conectado. Los avisos del coche llegarán aquí.");
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                Toast.makeText(SettingsActivity.this,
                                        ok ? "Enviado, mira tu WhatsApp" : "No se pudo enviar (¿internet? ¿número o key?)",
                                        Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                }).start();
            }
        });

        col.addView(toggle("📍 Dónde he aparcado (al quedarse parado tras conducir)", "waParked", true));
        col.addView(toggle("🚨 Alerta si la radio se enciende de madrugada (0–6 h)", "waNight", true));
        col.addView(toggle("📊 Resumen semanal (domingo por la noche)", "waWeekly", true));

        TextView foot = label("Abre esta pantalla manteniendo pulsado el reloj.", 14, 0xFF9999CC);
        foot.setShadowLayer(0, 0, 0, 0);
        foot.setGravity(Gravity.START);
        foot.setPadding(0, dp(18), 0, 0);
        col.addView(foot);

        setContentView(root);
    }
}
