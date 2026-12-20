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

/** Ajustes: avisos por WhatsApp y arranque. */
public class SettingsActivity extends Activity {
    private SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
                    if (!"autoOpen".equals(key)) return;
                    if (p.getBoolean(key, true)) KeepService.start(SettingsActivity.this);
                    else stopService(new android.content.Intent(SettingsActivity.this, KeepService.class));
                }
            };

    @Override protected void onDestroy() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
        super.onDestroy();
    }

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

    LinearLayout.LayoutParams lpTop() {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
        l.topMargin = dp(22);
        return l;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = Notifier.prefs(this);
        // al cambiar el interruptor de arranque, arrancar/parar el servicio
        prefs.registerOnSharedPreferenceChangeListener(listener);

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

        col.addView(label("AVISOS POR WHATSAPP", 30, MainActivity.PREMIUM ? 0xFFFFFFFF : 0xFFFF2D95));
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
                                "\u2705 Edu Drive conectado. Los avisos del coche llegarán aquí.");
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

        col.addView(label("ESTILO", 24, 0xFF8FDBFF), lpTop());
        col.addView(toggle("\uD83C\uDF34 Estilo neón con palmeras (en vez del premium)", "neonStyle", false));

        col.addView(label("VÍDEOS DEL TIEMPO (velocímetro)", 24, 0xFF8FDBFF), lpTop());
        TextView vh = label("Elige un vídeo para cada tiempo (por ejemplo de pexels.com). Si falta alguno, se usa el dibujo.", 15, 0xFFB9C3CE);
        col.addView(vh);
        for (int k = 0; k < WeatherVideo.KEYS.length; k++) {
            final String vkey = WeatherVideo.KEYS[k];
            final String name = WeatherVideo.NAMES[k];
            final Button vb = new Button(this);
            vb.setText(videoLabel(name, vkey));
            vb.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pendingVideo = vkey;
                    android.content.Intent pick = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                    pick.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                    pick.setType("video/*");
                    try { startActivityForResult(pick, 77); }
                    catch (Exception e) { Toast.makeText(SettingsActivity.this, "No hay selector de archivos en la radio", Toast.LENGTH_LONG).show(); }
                }
            });
            vb.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    Notifier.prefs(SettingsActivity.this).edit().remove("vid_" + vkey).apply();
                    vb.setText(videoLabel(name, vkey));
                    Toast.makeText(SettingsActivity.this, "Vídeo quitado: " + name, Toast.LENGTH_SHORT).show();
                    return true;
                }
            });
            videoButtons.put(vkey, vb);
            col.addView(vb);
        }

        col.addView(label("CÁMARA DE APARCAMIENTO", 24, 0xFF8FDBFF), lpTop());
        Button cam = new Button(this);
        cam.setText("\uD83D\uDCF7 Probar si Edu Drive puede ver la cámara");
        cam.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new android.content.Intent(SettingsActivity.this, CameraTestActivity.class)); }
        });
        col.addView(cam);

        col.addView(label("ARRANQUE", 24, 0xFF2DE2E6), lpTop());
        col.addView(toggle("\uD83D\uDE80 Abrir Edu Drive solo al encender la radio", "autoOpen", true));
        Button perm = new Button(this);
        perm.setText("Dar permiso para abrirse solo (mostrar sobre otras apps)");
        perm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    Toast.makeText(SettingsActivity.this, "Búscalo en Ajustes → Apps → Edu Drive → Mostrar sobre otras apps", Toast.LENGTH_LONG).show();
                }
            }
        });
        col.addView(perm);
        Button home = new Button(this);
        home.setText("Elegir Edu Drive como pantalla de inicio");
        home.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new android.content.Intent(android.provider.Settings.ACTION_HOME_SETTINGS));
                } catch (Exception e) {
                    try { startActivity(new android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); }
                    catch (Exception e2) { Toast.makeText(SettingsActivity.this, "Ajustes → Aplicaciones → Apps predeterminadas → App de inicio", Toast.LENGTH_LONG).show(); }
                }
            }
        });
        col.addView(home);

        col.addView(label("DASHCAM", 24, 0xFFFF9E2C), lpTop());
        Button probe = new Button(this);
        probe.setText("\uD83D\uDD0D Detective de dashcam (buscar el vídeo)");
        probe.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new android.content.Intent(SettingsActivity.this, CameraProbeActivity.class));
            }
        });
        col.addView(probe);

        TextView foot = label("Abre esta pantalla manteniendo pulsado el reloj.", 14, 0xFF9999CC);
        foot.setShadowLayer(0, 0, 0, 0);
        foot.setGravity(Gravity.START);
        foot.setPadding(0, dp(18), 0, 0);
        col.addView(foot);

        setContentView(root);
    }

    private String pendingVideo;
    private final java.util.HashMap<String, Button> videoButtons = new java.util.HashMap<>();

    private String videoLabel(String name, String key) {
        return (Notifier.prefs(this).getString("vid_" + key, null) != null ? "\u2705 " : "\u2795 ") + name;
    }

    @Override protected void onActivityResult(int req, int res, android.content.Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 77 || res != RESULT_OK || data == null || data.getData() == null || pendingVideo == null) return;
        android.net.Uri u = data.getData();
        try { getContentResolver().takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
        Notifier.prefs(this).edit().putString("vid_" + pendingVideo, u.toString()).apply();
        Button b = videoButtons.get(pendingVideo);
        int i = java.util.Arrays.asList(WeatherVideo.KEYS).indexOf(pendingVideo);
        if (b != null && i >= 0) b.setText(videoLabel(WeatherVideo.NAMES[i], pendingVideo));
        Toast.makeText(this, "Vídeo guardado", Toast.LENGTH_SHORT).show();
    }
}
