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
    static final int[] COLORS = {0xFFFF2D95, 0xFF2DE2E6, 0xFFFF9E2C, 0xFFB26BFF, 0xFFF9F871, 0xFFFFFFFF};
    static final Locale ES = new Locale("es", "ES");

    private SharedPreferences prefs;
    private TextView clock, date, speed;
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

        // Panel izquierdo: reloj, fecha, velocidad
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(left, new LinearLayout.LayoutParams(0, -1, 1f));

        clock = neonText(96, Color.WHITE);
        clock.setShadowLayer(dp(14), 0, 0, 0xFFFF2D95);
        left.addView(clock);

        date = neonText(22, 0xFF2DE2E6);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = dp(6);
        left.addView(date, dlp);

        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        speedRow.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
        slp.topMargin = dp(26);
        left.addView(speedRow, slp);
        speed = neonText(72, 0xFFFF9E2C);
        speed.setText("0");
        speedRow.addView(speed);
        TextView kmh = neonText(22, 0xFFFF9E2C);
        kmh.setText(" km/h");
        speedRow.addView(kmh);

        // Panel derecho: 2 filas x 3 botones
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        content.addView(grid, new LinearLayout.LayoutParams(0, -1, 1.5f));
        for (int row = 0; row < 2; row++) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            grid.addView(r, new LinearLayout.LayoutParams(-1, 0, 1f));
            for (int col = 0; col < 3; col++) {
                r.addView(makeTile(row * 3 + col), new LinearLayout.LayoutParams(0, -1, 1f));
            }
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
        tile.addView(icon, new LinearLayout.LayoutParams(dp(60), dp(60)));
        icons[i] = icon;

        TextView label = neonText(18, color);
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
        normal.setColor(0xB3120A26);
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
    }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { speed.setText("--"); }
}
