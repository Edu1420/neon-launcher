package es.edu.neonlauncher;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Velocímetro a pantalla completa. Toque: siguiente tema. Pulsación larga o atrás: salir. */
public class SpeedoActivity extends Activity implements LocationListener {
    private SpeedoView v;
    private MapView map;
    private FrameLayout mapBox;
    private LocationManager lm;
    private SharedPreferences prefs;
    private Location last;
    private long lastT, lastWeather = 0;
    private float km; private long ms; private int max; private String day;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        prefs = Notifier.prefs(this);
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);

        // mapa (osmdroid) con caché en la carpeta de la app
        Configuration.getInstance().setUserAgentValue(getPackageName());
        Configuration.getInstance().setOsmdroidBasePath(getCacheDir());
        Configuration.getInstance().setOsmdroidTileCache(new java.io.File(getCacheDir(), "tiles"));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        v = new SpeedoView(this);
        row.addView(v, new LinearLayout.LayoutParams(0, -1, 1f));

        mapBox = new FrameLayout(this);
        map = new MapView(this);
        map.setTileSource(new XYTileSource("CartoDark", 0, 19, 256, ".png", new String[]{
                "https://a.basemaps.cartocdn.com/dark_all/", "https://b.basemaps.cartocdn.com/dark_all/",
                "https://c.basemaps.cartocdn.com/dark_all/"}, "© OpenStreetMap © CARTO"));
        map.setMultiTouchControls(true);
        map.getController().setZoom(16.5);
        map.setTilesScaledToDpi(true);
        // tinte neón: carreteras lilas/rosas sobre fondo azul noche
        ColorMatrix cm = new ColorMatrix(new float[]{
                1.6f, 0, 0, 0, 10,
                0, 0.9f, 0, 0, 0,
                0, 0, 2.2f, 0, 30,
                0, 0, 0, 1, 0});
        map.getOverlayManager().getTilesOverlay().setColorFilter(new ColorMatrixColorFilter(cm));
        mapBox.addView(map, new FrameLayout.LayoutParams(-1, -1));
        mapBox.addView(new ArrowView(this), new FrameLayout.LayoutParams(-1, -1));
        row.addView(mapBox, new LinearLayout.LayoutParams(0, -1, 1f));
        setContentView(row);

        v.setTheme(prefs.getInt("speedoTheme", 0));
        updateMapVisibility();

        final GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapUp(MotionEvent e) {
                v.setTheme(v.theme + 1);
                prefs.edit().putInt("speedoTheme", v.theme).apply();
                updateMapVisibility();
                return true;
            }
            @Override public void onLongPress(MotionEvent e) { finish(); }
            @Override public boolean onDown(MotionEvent e) { return true; }
        });
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent e) { return gd.onTouchEvent(e); }
        });
        row.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private void updateMapVisibility() {
        mapBox.setVisibility(v.theme == SpeedoView.CLIMA ? View.VISIBLE : View.GONE);
        if (v.theme == SpeedoView.CLIMA) fetchWeather(true);
    }

    /** Flecha neón en el centro del mapa (el mapa se centra en el coche). */
    static class ArrowView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        ArrowView(android.content.Context c) { super(c); setLayerType(LAYER_TYPE_SOFTWARE, null); }
        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() * 0.62f, s = getHeight() * 0.04f;
            Path a = new Path();
            a.moveTo(cx, cy - s); a.lineTo(cx + s * 0.75f, cy + s * 0.8f); a.lineTo(cx, cy + s * 0.35f); a.lineTo(cx - s * 0.75f, cy + s * 0.8f); a.close();
            p.setColor(0xFFFF2D95); p.setShadowLayer(s * 0.8f, 0, 0, 0xFFFF2D95);
            c.drawPath(a, p);
            p.clearShadowLayer(); p.setColor(0xFF000000); p.setAlpha(140);
            p.setTextSize(getHeight() * 0.025f);
            c.drawText("© OpenStreetMap © CARTO", 8, getHeight() - 8, p);
        }
    }

    private static String today() { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()); }

    @Override protected void onResume() {
        super.onResume();
        map.onResume();
        day = prefs.getString("tripDay", "");
        if (!today().equals(day)) { day = today(); km = 0; ms = 0; max = 0; }
        else { km = prefs.getFloat("tripKm", 0f); ms = prefs.getLong("tripMs", 0); max = prefs.getInt("tripMax", 0); }
        v.setTrip(km, ms, max);
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500, 0, this);
            Location l = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (l != null) { last = null; map.getController().setCenter(new GeoPoint(l.getLatitude(), l.getLongitude())); }
        } catch (Exception ignored) { }
        h.post(weatherTick);
    }

    @Override protected void onPause() {
        h.removeCallbacks(weatherTick);
        try { lm.removeUpdates(this); } catch (Exception ignored) { }
        map.onPause();
        prefs.edit().putString("tripDay", day).putFloat("tripKm", km).putLong("tripMs", ms).putInt("tripMax", max).apply();
        super.onPause();
    }

    private final Runnable weatherTick = new Runnable() {
        @Override public void run() { fetchWeather(false); h.postDelayed(this, 60000); }
    };

    private void fetchWeather(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastWeather < 15 * 60000L) return;
        if (force && now - lastWeather < 60000L) return;
        lastWeather = now;
        double lat = 36.72, lon = -4.42;
        try {
            Location l = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (l != null) { lat = l.getLatitude(); lon = l.getLongitude(); }
        } catch (Exception ignored) { }
        final String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m,weather_code,is_day,wind_speed_10m&timezone=auto",
                lat, lon);
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
                    con.setConnectTimeout(8000); con.setReadTimeout(8000);
                    BufferedReader br = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder(); String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    JSONObject cur = new JSONObject(sb.toString()).getJSONObject("current");
                    final int code = cur.getInt("weather_code");
                    final boolean isDay = cur.optInt("is_day", 1) == 1;
                    final float temp = (float) cur.getDouble("temperature_2m");
                    final float wind = (float) cur.optDouble("wind_speed_10m", 0);
                    h.post(new Runnable() { @Override public void run() { v.setWeather(code, isDay, temp, wind); } });
                } catch (Exception e) { lastWeather = 0; }
            }
        }).start();
    }

    @Override public void onLocationChanged(Location l) {
        int kmh = l.hasSpeed() ? Math.round(l.getSpeed() * 3.6f) : 0;
        if (kmh < 2) kmh = 0;
        v.setSpeed(kmh);
        if (l.hasBearing() && kmh > 3) {
            v.setHeading(l.getBearing());
            if (mapBox.getVisibility() == View.VISIBLE) map.setMapOrientation(-l.getBearing());
        }
        if (mapBox.getVisibility() == View.VISIBLE) map.getController().animateTo(new GeoPoint(l.getLatitude(), l.getLongitude()));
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
