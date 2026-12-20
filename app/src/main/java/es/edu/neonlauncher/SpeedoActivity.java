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
    private View spacer;
    private ArrowView arrow;
    private ColorMatrixColorFilter neonTint, premiumTint;
    private Location lastLimitAt; private long lastLimitT;
    private final java.util.ArrayList<double[]> route = new java.util.ArrayList<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        prefs = Notifier.prefs(this);
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);

        // mapa (osmdroid) con caché en la carpeta de la app
        Configuration.getInstance().setUserAgentValue(getPackageName());
        Configuration.getInstance().setOsmdroidBasePath(getCacheDir());
        Configuration.getInstance().setOsmdroidTileCache(new java.io.File(getCacheDir(), "tiles"));

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        v = new SpeedoView(this);
        row.addView(v, new LinearLayout.LayoutParams(0, -1, 1f));
        spacer = new View(this);
        row.addView(spacer, new LinearLayout.LayoutParams(0, -1, 1f));

        mapBox = new FrameLayout(this);
        map = new MapView(this);
        map.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK);
        map.setMultiTouchControls(true);
        map.getController().setZoom(16.5);
        map.setTilesScaledToDpi(true);
        // tinte neón: carreteras lilas/rosas sobre fondo azul noche
        // OpenStreetMap es claro: se invierte y se pasa a gris, y luego se tiñe
        ColorMatrix inv = new ColorMatrix(new float[]{
                -0.30f, -0.59f, -0.11f, 0, 255,
                -0.30f, -0.59f, -0.11f, 0, 255,
                -0.30f, -0.59f, -0.11f, 0, 255,
                0, 0, 0, 1, 0});
        ColorMatrix cm = new ColorMatrix(new float[]{
                0.75f, 0, 0, 0, 10,
                0, 0.45f, 0, 0, 0,
                0, 0, 1.15f, 0, 25,
                0, 0, 0, 1, 0});
        cm.preConcat(inv);
        neonTint = new ColorMatrixColorFilter(cm);
        // premium: gris azulado neutro, sin tinte neón
        ColorMatrix pm = new ColorMatrix(new float[]{
                0.55f, 0, 0, 0, 0,
                0, 0.62f, 0, 0, 2,
                0, 0, 0.78f, 0, 10,
                0, 0, 0, 1, 0});
        pm.preConcat(inv);
        premiumTint = new ColorMatrixColorFilter(pm);
        mapBox.addView(map, new FrameLayout.LayoutParams(-1, -1));
        arrow = new ArrowView(this);
        mapBox.addView(arrow, new FrameLayout.LayoutParams(-1, -1));
        root.addView(mapBox, new FrameLayout.LayoutParams(-1, -1));
        root.addView(row, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        v.weatherBg = prefs.getBoolean("speedoWeatherBg", false);
        loadRoute();

        v.setTheme(prefs.getInt("speedoTheme", 0));
        updateMapVisibility();

        final GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDoubleTap(MotionEvent e) {
                v.weatherBg = !v.weatherBg;
                prefs.edit().putBoolean("speedoWeatherBg", v.weatherBg).apply();
                android.widget.Toast.makeText(SpeedoActivity.this, v.weatherBg ? "Fondo con el tiempo real: activado" : "Fondo con el tiempo real: desactivado", android.widget.Toast.LENGTH_SHORT).show();
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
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
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private boolean narrow() {
        return android.os.Build.VERSION.SDK_INT >= 24 && isInMultiWindowMode();
    }

    private void updateMapVisibility() {
        v.splitMode = narrow();
        boolean cockpit = v.theme == SpeedoView.COCKPIT;
        boolean clima = v.theme == SpeedoView.CLIMA && !narrow();
        boolean show = cockpit || clima;
        mapBox.setVisibility(show ? View.VISIBLE : View.GONE);
        spacer.setVisibility(clima ? View.VISIBLE : View.GONE);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mapBox.getLayoutParams();
        if (clima) {
            lp.width = getWindow().getDecorView().getWidth() > 0 ? getWindow().getDecorView().getWidth() / 2 : getResources().getDisplayMetrics().widthPixels / 2;
            lp.gravity = android.view.Gravity.END;
        } else { lp.width = -1; lp.gravity = android.view.Gravity.NO_GRAVITY; }
        mapBox.setLayoutParams(lp);
        map.getOverlayManager().getTilesOverlay().setColorFilter(cockpit ? premiumTint : neonTint);
        map.getController().setZoom(cockpit ? 17.0 : 16.5);
        arrow.premium = cockpit;
        arrow.invalidate();
        fetchWeather(true);
    }

    @Override public void onMultiWindowModeChanged(boolean inMulti) {
        super.onMultiWindowModeChanged(inMulti);
        updateMapVisibility();
    }

    /** Flecha neón en el centro del mapa (el mapa se centra en el coche). */
    static class ArrowView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean premium;
        ArrowView(android.content.Context c) { super(c); setLayerType(LAYER_TYPE_SOFTWARE, null); }
        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() * (premium ? 0.58f : 0.62f), s = getHeight() * 0.04f;
            int ac = premium ? 0xFF8FDBFF : 0xFFFF2D95;
            Path a = new Path();
            a.moveTo(cx, cy - s); a.lineTo(cx + s * 0.75f, cy + s * 0.8f); a.lineTo(cx, cy + s * 0.35f); a.lineTo(cx - s * 0.75f, cy + s * 0.8f); a.close();
            p.setColor(ac); p.setShadowLayer(s * 0.8f, 0, 0, ac);
            c.drawPath(a, p);
            p.clearShadowLayer(); p.setColor(premium ? 0xFFFFFFFF : 0xFF000000); p.setAlpha(premium ? 90 : 140);
            p.setTextSize(getHeight() * 0.025f);
            c.drawText("© OpenStreetMap", 8, getHeight() - 8, p);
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
        h.post(songTick);
    }

    @Override protected void onPause() {
        h.removeCallbacks(weatherTick);
        h.removeCallbacks(songTick);
        saveRoute();
        try { lm.removeUpdates(this); } catch (Exception ignored) { }
        map.onPause();
        prefs.edit().putString("tripDay", day).putFloat("tripKm", km).putLong("tripMs", ms).putInt("tripMax", max).apply();
        super.onPause();
    }

    private final Runnable weatherTick = new Runnable() {
        @Override public void run() { fetchWeather(false); h.postDelayed(this, 60000); }
    };

    // ---------- canción que suena ----------
    private final Runnable songTick = new Runnable() {
        @Override public void run() {
            try {
                android.media.session.MediaSessionManager msm = (android.media.session.MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
                java.util.List<android.media.session.MediaController> l = msm.getActiveSessions(new android.content.ComponentName(SpeedoActivity.this, MediaListener.class));
                String song = "";
                for (android.media.session.MediaController mc : l) {
                    android.media.MediaMetadata md = mc.getMetadata();
                    android.media.session.PlaybackState ps = mc.getPlaybackState();
                    if (md == null) continue;
                    String t = md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE);
                    String a = md.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST);
                    if (t == null) continue;
                    String one = a == null || a.isEmpty() ? t : t + " · " + a;
                    if (ps != null && ps.getState() == android.media.session.PlaybackState.STATE_PLAYING) { song = one; break; }
                    if (song.isEmpty()) song = one;
                }
                v.setSong(song);
            } catch (Exception ignored) { }
            h.postDelayed(this, 4000);
        }
    };

    // ---------- límite de velocidad de la vía (OpenStreetMap) ----------
    private void checkLimit(final Location l) {
        long now = System.currentTimeMillis();
        if (lastLimitAt != null && l.distanceTo(lastLimitAt) < 120 && now - lastLimitT < 30000) return;
        if (now - lastLimitT < 6000) return;
        lastLimitAt = l; lastLimitT = now;
        final String q = String.format(Locale.US,
                "[out:json][timeout:6];way(around:20,%.6f,%.6f)[highway][maxspeed];out tags 3;", l.getLatitude(), l.getLongitude());
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    HttpURLConnection con = (HttpURLConnection) new URL("https://overpass-api.de/api/interpreter?data=" + java.net.URLEncoder.encode(q, "UTF-8")).openConnection();
                    con.setConnectTimeout(7000); con.setReadTimeout(8000);
                    con.setRequestProperty("User-Agent", "EduDrive/15");
                    BufferedReader br = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder(); String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    org.json.JSONArray els = new JSONObject(sb.toString()).getJSONArray("elements");
                    int lim = -1;
                    for (int i = 0; i < els.length() && lim < 0; i++) {
                        String ms = els.getJSONObject(i).getJSONObject("tags").optString("maxspeed", "");
                        String digits = ms.replaceAll("[^0-9]", "");
                        if (!digits.isEmpty()) { lim = Integer.parseInt(digits); if (ms.contains("mph")) lim = Math.round(lim * 1.609f); }
                        else if (ms.equals("ES:urban")) lim = 50;
                        else if (ms.equals("ES:living_street")) lim = 20;
                    }
                    final int f = lim;
                    h.post(new Runnable() { @Override public void run() { v.setLimit(f); } });
                } catch (Exception e) { lastLimitT = 0; }
            }
        }).start();
    }

    // ---------- ruta de hoy (para el tema Hypercar) ----------
    private void loadRoute() {
        route.clear();
        if (!today().equals(prefs.getString("routeDay", ""))) return;
        for (String pt : prefs.getString("routePts", "").split(";")) {
            String[] xy = pt.split(",");
            if (xy.length == 2) try { route.add(new double[]{Double.parseDouble(xy[0]), Double.parseDouble(xy[1])}); } catch (Exception ignored) { }
        }
        pushRoute();
    }

    private void saveRoute() {
        StringBuilder sb = new StringBuilder();
        int from = Math.max(0, route.size() - 1500);
        for (int i = from; i < route.size(); i++)
            sb.append(String.format(Locale.US, "%.5f,%.5f;", route.get(i)[0], route.get(i)[1]));
        prefs.edit().putString("routeDay", today()).putString("routePts", sb.toString()).apply();
    }

    private void addRoute(Location l) {
        if (!today().equals(prefs.getString("routeDay", today()))) route.clear();
        if (!route.isEmpty()) {
            double[] lp = route.get(route.size() - 1);
            float[] d = new float[1];
            Location.distanceBetween(lp[0], lp[1], l.getLatitude(), l.getLongitude(), d);
            if (d[0] < 40) return;
        }
        route.add(new double[]{l.getLatitude(), l.getLongitude()});
        pushRoute();
        if (route.size() % 25 == 0) saveRoute();
    }

    private void pushRoute() {
        int n = route.size();
        if (n < 2) { v.setRoute(null, null); return; }
        double minLa = 90, maxLa = -90, minLo = 180, maxLo = -180;
        for (double[] q : route) { minLa = Math.min(minLa, q[0]); maxLa = Math.max(maxLa, q[0]); minLo = Math.min(minLo, q[1]); maxLo = Math.max(maxLo, q[1]); }
        double k = Math.cos(Math.toRadians((minLa + maxLa) / 2));
        double spanX = (maxLo - minLo) * k, spanY = maxLa - minLa, span = Math.max(1e-6, Math.max(spanX, spanY));
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = (float) (((route.get(i)[1] - minLo) * k + (span - spanX) / 2) / span);
            ys[i] = (float) (1 - ((route.get(i)[0] - minLa) + (span - spanY) / 2) / span);
        }
        v.setRoute(xs, ys);
    }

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
        if (l.hasAltitude()) v.setAlt((int) Math.round(l.getAltitude()));
        if (kmh >= 3) addRoute(l);
        if (v.theme >= SpeedoView.COCKPIT) checkLimit(l);
        if (kmh > max && kmh < 260) max = kmh;
        v.setTrip(km, ms, max);
    }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }
}
