package es.edu.neonlauncher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements LocationListener {

    static final int SLOTS = 5; // + 1 fijo "Apps"
    static final String[][] DEFAULTS = {
            {"com.zjinnova.zlink", "com.zjinnova.zlink.wireless"},
            {"net.osmand", "net.osmand.plus"},
            {"com.spotify.music", "com.google.android.apps.youtube.music", "com.android.music"},
            {},
            {"com.android.settings"}
    };
    static final String[] DEFAULT_LABELS = {"CarPlay", "Mapa", "Música", "Radio", "Ajustes"};
    static final int[] COLORS = {0xFF4F6BFF, 0xFF2DE2E6, 0xFFFF9E2C, 0xFFB26BFF, 0xFFF9F871, 0xFFFF2D95};
    static final Locale ES = new Locale("es", "ES");

    private SharedPreferences prefs;
    private TextView clock, date, speed;
    private Decor.StarsView stars;
    private LocationManager lm;
    private final ImageView[] icons = new ImageView[SLOTS + 1];
    private final TextView[] labels = new TextView[SLOTS + 1];
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            updateClock();
            handler.postDelayed(this, 1000);
        }
    };

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    static Typeface font() {
        return Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC);
    }

    TextView neonText(float sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(font());
        t.setShadowLayer(dp(10), 0, 0, color);
        t.setIncludeFontPadding(false);
        return t;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("neon", MODE_PRIVATE);
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);

        FrameLayout root = new FrameLayout(this);
        root.addView(new NeonBackgroundView(this), new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setPadding(dp(28), dp(20), dp(20), dp(20));
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        // Panel izquierdo: reloj, fecha, estrellas, mira con velocidad y balas
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setPadding(dp(26), dp(18), dp(18), dp(18));
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(0x5F0A0618);
        panel.setCornerRadius(dp(24));
        left.setBackground(panel);
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, -1, 1f);
        leftLp.rightMargin = dp(12);
        content.addView(left, leftLp);

        clock = neonText(88, Color.WHITE);
        clock.setShadowLayer(dp(14), 0, 0, 0xFFFF2D95);
        left.addView(clock);

        date = neonText(22, 0xFF2DE2E6);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = dp(4);
        left.addView(date, dlp);

        stars = new Decor.StarsView(this);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(dp(230), dp(40));
        stlp.topMargin = dp(10);
        left.addView(stars, stlp);

        LinearLayout gauge = new LinearLayout(this);
        gauge.setOrientation(LinearLayout.HORIZONTAL);
        gauge.setGravity(Gravity.CENTER_VERTICAL);
        left.addView(gauge, new LinearLayout.LayoutParams(-1, 0, 1f));

        FrameLayout sight = new FrameLayout(this);
        sight.addView(new Decor.CrosshairView(this), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout sp = new LinearLayout(this);
        sp.setOrientation(LinearLayout.VERTICAL);
        sp.setGravity(Gravity.CENTER);
        speed = neonText(64, 0xFFFF9E2C);
        speed.setText("0");
        sp.addView(speed);
        TextView kmh = neonText(18, 0xFFFF9E2C);
        kmh.setText("km/h");
        sp.addView(kmh);
        sight.addView(sp, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        gauge.addView(sight, new LinearLayout.LayoutParams(dp(230), dp(230)));

        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(56), dp(190));
        alp.leftMargin = dp(18);
        gauge.addView(new Decor.AmmoView(this), alp);

        // Panel derecho: fila 1 = CarPlay grande + Mapa; fila 2 = Música, Radio, Ajustes, Apps
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        content.addView(grid, new LinearLayout.LayoutParams(0, -1, 1.65f));
        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        grid.addView(r1, new LinearLayout.LayoutParams(-1, 0, 1f));
        r1.addView(makeTile(0), new LinearLayout.LayoutParams(0, -1, 1.8f));
        r1.addView(makeTile(1), new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        grid.addView(r2, new LinearLayout.LayoutParams(-1, 0, 1f));
        for (int i = 2; i <= SLOTS; i++) {
            r2.addView(makeTile(i), new LinearLayout.LayoutParams(0, -1, 1f));
        }
        setContentView(root);
    }

    private View makeTile(final int i) {
        int color = COLORS[i];
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(tileBg(color));
        tile.setClickable(true);

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        boolean big = (i == 0);
        tile.addView(icon, big ? new LinearLayout.LayoutParams(dp(120), dp(90))
                : new LinearLayout.LayoutParams(dp(56), dp(56)));
        icons[i] = icon;

        TextView label = neonText(i == 0 ? 30 : 17, color);
        label.setGravity(Gravity.CENTER);
        label.setAllCaps(true);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, -2);
        llp.topMargin = dp(8);
        tile.addView(label, llp);
        labels[i] = label;

        tile.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (i == SLOTS) {
                    startActivity(new Intent(MainActivity.this, DrawerActivity.class));
                } else {
                    String pkg = slotPackage(i);
                    if (pkg == null) pickApp(i); else Apps.launch(MainActivity.this, pkg);
                }
            }
        });
        tile.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (i < SLOTS) pickApp(i);
                return true;
            }
        });

        FrameLayout wrap = new FrameLayout(this);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(-1, -1);
        flp.setMargins(dp(8), dp(8), dp(8), dp(8));
        wrap.addView(tile, flp);
        return wrap;
    }

    private Drawable tileBg(int color) {
        GradientDrawable normal = new GradientDrawable();
        normal.setColor(0x690E0820);
        normal.setCornerRadius(dp(20));
        normal.setStroke(dp(2), color);
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor((color & 0x00FFFFFF) | 0x66000000);
        pressed.setCornerRadius(dp(20));
        pressed.setStroke(dp(3), color);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, pressed);
        s.addState(new int[]{}, normal);
        return s;
    }

    String slotPackage(int i) {
        String saved = prefs.getString("slot" + i, null);
        if (saved != null && Apps.installed(this, saved)) return saved;
        for (String p : DEFAULTS[i]) if (Apps.installed(this, p)) return p;
        return null;
    }

    private void refreshTiles() {
        PackageManager pm = getPackageManager();
        for (int i = 0; i <= SLOTS; i++) {
            if (i == SLOTS) {
                icons[i].setImageResource(android.R.drawable.ic_dialog_dialer);
                icons[i].setColorFilter(Color.WHITE);
                labels[i].setText("Apps");
                continue;
            }
            String pkg = slotPackage(i);
            String custom = prefs.getString("label" + i, null);
            if (i == 0) {
                icons[i].setImageResource(R.drawable.ic_car);
                icons[i].setColorFilter(COLORS[0]);
                labels[i].setText(custom != null && pkg != null && !isZlink(pkg) ? custom : "CarPlay");
                continue;
            }
            if (pkg == null) {
                icons[i].setImageResource(android.R.drawable.ic_input_add);
                icons[i].setColorFilter(COLORS[i]);
                labels[i].setText(DEFAULT_LABELS[i]);
            } else {
                icons[i].clearColorFilter();
                try {
                    icons[i].setImageDrawable(pm.getApplicationIcon(pkg));
                } catch (PackageManager.NameNotFoundException e) {
                    icons[i].setImageDrawable(null);
                }
                labels[i].setText(custom != null ? custom : DEFAULT_LABELS[i]);
            }
        }
    }

    private static boolean isZlink(String pkg) {
        return pkg.startsWith("com.zjinnova.zlink");
    }

    private void pickApp(final int slot) {
        final List<ResolveInfo> apps = Apps.list(this);
        final PackageManager pm = getPackageManager();
        String[] names = new String[apps.size()];
        for (int k = 0; k < apps.size(); k++) names[k] = apps.get(k).loadLabel(pm).toString();
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Elige app para \"" + DEFAULT_LABELS[slot] + "\"")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        ResolveInfo r = apps.get(w);
                        prefs.edit()
                                .putString("slot" + slot, r.activityInfo.packageName)
                                .putString("label" + slot, r.loadLabel(pm).toString())
                                .apply();
                        refreshTiles();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void updateClock() {
        Date now = new Date();
        clock.setText(new SimpleDateFormat("HH:mm", ES).format(now));
        String d = new SimpleDateFormat("EEEE dd/MM/yyyy", ES).format(now);
        date.setText(d.substring(0, 1).toUpperCase(ES) + d.substring(1));
    }

    private void startGps() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
            return;
        }
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
        } catch (Exception ignored) { }
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startGps();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshTiles();
        handler.removeCallbacks(clockTick);
        handler.post(clockTick);
        startGps();
    }

    @Override protected void onPause() {
        handler.removeCallbacks(clockTick);
        try { lm.removeUpdates(this); } catch (Exception ignored) { }
        super.onPause();
    }

    @Override public void onBackPressed() { /* launcher: no salir */ }

    // LocationListener (se implementan todos para Android 10)
    @Override public void onLocationChanged(Location l) {
        int kmh = l.hasSpeed() ? Math.round(l.getSpeed() * 3.6f) : 0;
        if (kmh < 2) kmh = 0;
        speed.setText(String.valueOf(kmh));
        stars.setSpeed(kmh);
    }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { speed.setText("--"); }
}
