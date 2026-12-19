package es.edu.neonlauncher;

import android.app.Activity;
import android.content.SharedPreferences;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Velocímetro a pantalla completa. Toque: siguiente tema. Pulsación larga o atrás: salir. */
public class SpeedoActivity extends Activity implements LocationListener {
    private SpeedoView v;
    private LocationManager lm;
    private SharedPreferences prefs;
    private Location last;
    private long lastT;
    private float km; private long ms; private int max; private String day;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        prefs = Notifier.prefs(this);
        v = new SpeedoView(this);
        v.setTheme(prefs.getInt("speedoTheme", 0));
        final GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapUp(MotionEvent e) {
                v.setTheme(v.theme + 1);
                prefs.edit().putInt("speedoTheme", v.theme).apply();
                return true;
            }
            @Override public void onLongPress(MotionEvent e) { finish(); }
            @Override public boolean onDown(MotionEvent e) { return true; }
        });
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent e) { return gd.onTouchEvent(e); }
        });
        setContentView(v);
        v.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
    }

    private static String today() { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()); }

    @Override protected void onResume() {
        super.onResume();
        day = prefs.getString("tripDay", "");
        if (!today().equals(day)) { day = today(); km = 0; ms = 0; max = 0; }
        else { km = prefs.getFloat("tripKm", 0f); ms = prefs.getLong("tripMs", 0); max = prefs.getInt("tripMax", 0); }
        v.setTrip(km, ms, max);
        try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500, 0, this); } catch (Exception ignored) { }
    }

    @Override protected void onPause() {
        try { lm.removeUpdates(this); } catch (Exception ignored) { }
        prefs.edit().putString("tripDay", day).putFloat("tripKm", km).putLong("tripMs", ms).putInt("tripMax", max).apply();
        super.onPause();
    }

    @Override public void onLocationChanged(Location l) {
        int kmh = l.hasSpeed() ? Math.round(l.getSpeed() * 3.6f) : 0;
        if (kmh < 2) kmh = 0;
        v.setSpeed(kmh);
        if (l.hasBearing() && kmh > 3) v.setHeading(l.getBearing());
        long now = System.currentTimeMillis();
        if (last != null && kmh >= 3 && (!l.hasAccuracy() || l.getAccuracy() < 30)) {
            float d = last.distanceTo(l); long dt = now - lastT;
            if (d < 200 && dt < 10000) { km += d / 1000f; ms += dt; }
        }
        last = l; lastT = now;
        if (kmh > max && kmh < 260) max = kmh;
        v.setTrip(km, ms, max);
    }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }
}
