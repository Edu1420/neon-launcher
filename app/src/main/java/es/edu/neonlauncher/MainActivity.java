package es.edu.neonlauncher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.provider.Settings;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Calendar;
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
    static final int[] COLORS = {0xFF4F6BFF, 0xFF2DE2E6, 0xFFFF9E2C, 0xFFB26BFF, 0xFFF9F871, 0xFFFF2D95, 0xFFD97757, 0xFF2DFF6B};
    static final int CLAUDE = 6, SPLIT = 7, TILES = 8;
    static final String CLAUDE_PKG = "com.anthropic.claude";
    static final String[][] NAV_APPS = {{"CarPlay (ZLink)", "com.zjinnova.zlink"}, {"CarPlay (ZLink)", "com.zjinnova.zlink.wireless"},
            {"Waze", "com.waze"}, {"Google Maps", "com.google.android.apps.maps"},
            {"OsmAnd", "net.osmand"}, {"OsmAnd+", "net.osmand.plus"}};

    /** ZLink puede llamarse de varias formas según la radio: se busca cualquier app instalada con "zlink". */
    String zlinkPackage() {
        for (String[] n : NAV_APPS) if (n[1].contains("zlink") && Apps.installed(this, n[1])) return n[1];
        try {
            for (android.content.pm.ApplicationInfo ai : getPackageManager().getInstalledApplications(0))
                if (ai.packageName.toLowerCase(Locale.US).contains("zlink")
                        && getPackageManager().getLaunchIntentForPackage(ai.packageName) != null) return ai.packageName;
        } catch (Exception ignored) { }
        return null;
    }
    static final Locale ES = new Locale("es", "ES");

    private SharedPreferences prefs;
    private TextView clock, date, speed;
    private Decor.StarsView stars;
    private TextView weather, mTitle, mArtist;
    private ImageView mArt, mPlay;
    private MediaSessionManager msm;
    private MediaController controller;
    private long lastWeather = 0;

    // v3
    private static boolean introShown = false;
    private NeonBackgroundView bg;
    private Decor.CrosshairView sightView;
    private TextView statsText, banner, parkedClock, parkedDate, parkedSong;
    private FrameLayout parked;
    private long lastMoving = System.currentTimeMillis(), lastTouch = System.currentTimeMillis();
    private Location lastFix;
    private long lastFixTime = 0;
    private float tripKm = 0f;
    private long tripMs = 0;
    private int tripMax = 0;
    private String tripDay = "";
    private boolean warned = false;
    // v4 WhatsApp
    private Location parkCandidate;
    private float kmSinceParkMsg = 0f;
    private boolean parkSent = true;
    // v7 LEDs
    private LedController led;
    private String lastSongKey = "";
    private TextView ledStatus;
    static final int[] LED_COLORS = {0xFF0080, 0x8000FF, 0x0000FF, 0x00FFFF, 0x00FF00, 0xFFFF00, 0xFF6000, 0xFF0000, 0xFFFFFF};
    private LocationManager lm;
    private final ImageView[] icons = new ImageView[TILES];
    private final TextView[] labels = new TextView[TILES];
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            updateClock();
            if (System.currentTimeMillis() / 1000 % 60 == 0) {
                maybeUpdateWeather();
                whatsappTick();
                bg.setMode(NeonBackgroundView.modeForHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)));
                if (PREMIUM) refreshHomeData(false);
            }
            checkParked();
            handler.postDelayed(this, 1000);
        }
    };

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    /** Estilo: premium (por defecto) o neón. */
    static volatile boolean PREMIUM = true;
    static final int ACCENT = 0xFF8FDBFF; // azul hielo

    /** De día el fondo es claro y los paneles son de cristal ahumado. */
    static boolean DAY = false;
    static boolean isDayNow() {
        int hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return hr >= 8 && hr < 19;
    }
    static int glass() { return DAY ? 0x66101A26 : 0x1CFFFFFF; }

    static boolean isPremium(android.content.Context c) {
        return !c.getSharedPreferences("neon", MODE_PRIVATE).getBoolean("neonStyle", false);
    }

    static Typeface font() {
        return PREMIUM ? Typeface.create("sans-serif-light", Typeface.NORMAL)
                : Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC);
    }

    int col(int neonColor, int premiumColor) { return PREMIUM ? premiumColor : neonColor; }

    TextView neonText(float sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(font());
        if (PREMIUM) { t.setLetterSpacing(sp < 30 ? 0.04f : 0f); t.setShadowLayer(dp(2), 0, 0, 0x33000000); }
        else t.setShadowLayer(sp < 20 ? dp(3) : dp(10), 0, 0, color);
        t.setIncludeFontPadding(false);
        return t;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("neon", MODE_PRIVATE);
        PREMIUM = isPremium(this);
        DAY = isDayNow();
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);

        if (PREMIUM) buildHome();
        FrameLayout root = new FrameLayout(this);
        bg = new NeonBackgroundView(this);
        root.addView(bg, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setPadding(dp(28), dp(20), dp(20), dp(20));
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        // Panel izquierdo: reloj, fecha, estrellas, mira con velocidad y balas
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setPadding(dp(26), dp(18), dp(18), dp(18));
        GradientDrawable panel = new GradientDrawable();
        if (PREMIUM) { panel.setColor(glass()); panel.setStroke(dp(1), 0x26FFFFFF); panel.setCornerRadius(dp(28)); }
        else { panel.setColor(0xB00A0618); panel.setCornerRadius(dp(24)); }
        left.setBackground(panel);
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, -1, 1f);
        leftLp.rightMargin = dp(12);
        content.addView(left, leftLp);

        clock = neonText(PREMIUM ? 96 : 88, Color.WHITE);
        if (PREMIUM) clock.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        else clock.setShadowLayer(dp(14), 0, 0, 0xFFFF2D95);
        clock.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                return true;
            }
        });
        left.addView(clock);

        LinearLayout dateRow = new LinearLayout(this);
        dateRow.setOrientation(LinearLayout.HORIZONTAL);
        dateRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = dp(4);
        left.addView(dateRow, dlp);
        date = neonText(22, col(0xFF2DE2E6, 0xFFB9C3CE));
        dateRow.addView(date);
        weather = neonText(22, col(0xFFFFD36B, 0xFFFFFFFF));
        weather.setText("");
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
        wlp.leftMargin = dp(16);
        dateRow.addView(weather, wlp);

        if (!PREMIUM) {
            stars = new Decor.StarsView(this);
            LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(dp(230), dp(40));
            stlp.topMargin = dp(10);
            left.addView(stars, stlp);
        }

        statsText = neonText(16, col(0xFFE6DCFF, 0xFF8E99A6));
        LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(-2, -2);
        sslp.topMargin = dp(6);
        left.addView(statsText, sslp);

        LinearLayout gauge = new LinearLayout(this);
        gauge.setOrientation(LinearLayout.HORIZONTAL);
        gauge.setGravity(Gravity.CENTER_VERTICAL);
        left.addView(gauge, new LinearLayout.LayoutParams(-1, 0, 1f));

        FrameLayout sight = new FrameLayout(this);
        sightView = new Decor.CrosshairView(this);
        sightView.setClickable(true);
        sightView.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, SpeedoActivity.class)); }
        });
        sight.addView(sightView, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout sp = new LinearLayout(this);
        sp.setOrientation(LinearLayout.VERTICAL);
        sp.setGravity(Gravity.CENTER);
        speed = neonText(64, 0xFFFF9E2C);
        speed.setText("0");
        sp.addView(speed);
        TextView kmh = neonText(18, 0xFFFF9E2C);
        kmh.setText("km/h");
        sp.addView(kmh);
        gauge.addView(sight, new LinearLayout.LayoutParams(0, -1, 1f));

        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(40), dp(150));
        alp.leftMargin = dp(10);
        alp.rightMargin = dp(6);
        if (!PREMIUM) gauge.addView(new Decor.AmmoView(this), alp);

        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, dp(52));
        llp.topMargin = dp(8);
        left.addView(makeLedRow(), llp);

        // Panel derecho: fila 1 = CarPlay grande + Mapa; fila 2 = Música, Radio, Ajustes, Apps
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        content.addView(grid, new LinearLayout.LayoutParams(0, -1, 1.65f));
        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        grid.addView(r1, new LinearLayout.LayoutParams(-1, 0, 1f));
        r1.addView(makeTile(0), new LinearLayout.LayoutParams(0, -1, 1.8f));
        r1.addView(makeTile(1), new LinearLayout.LayoutParams(0, -1, 1f));
        r1.addView(makeTile(SPLIT), new LinearLayout.LayoutParams(0, -1, 1f));
        FrameLayout mwrap = new FrameLayout(this);
        FrameLayout.LayoutParams mflp = new FrameLayout.LayoutParams(-1, -1);
        mflp.setMargins(dp(8), dp(4), dp(8), dp(4));
        mwrap.addView(makeMusicBar(), mflp);
        grid.addView(mwrap, new LinearLayout.LayoutParams(-1, 0, 0.55f));
        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        grid.addView(r2, new LinearLayout.LayoutParams(-1, 0, 0.85f));
        for (int i : new int[]{2, 3, CLAUDE, 4, SLOTS}) {
            r2.addView(makeTile(i), new LinearLayout.LayoutParams(0, -1, 1f));
        }
        // Mensaje tipo "misión"
        banner = neonText(26, Color.WHITE);
        banner.setGravity(Gravity.CENTER);
        banner.setPadding(dp(28), dp(12), dp(28), dp(12));
        GradientDrawable bb = new GradientDrawable();
        bb.setColor(PREMIUM ? 0xE6101419 : 0xCC0B0620);
        bb.setCornerRadius(dp(PREMIUM ? 22 : 14));
        bb.setStroke(dp(2), 0xFFFF2D95);
        banner.setBackground(bb);
        banner.setVisibility(View.GONE);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        blp.topMargin = dp(18);
        root.addView(banner, blp);

        // Modo aparcado
        parked = new FrameLayout(this);
        parked.setBackgroundColor(0x99000000);
        LinearLayout pk = new LinearLayout(this);
        pk.setOrientation(LinearLayout.VERTICAL);
        pk.setGravity(Gravity.CENTER);
        parkedClock = neonText(170, Color.WHITE);
        parkedClock.setShadowLayer(dp(24), 0, 0, 0xFFFF2D95);
        parkedDate = neonText(28, 0xFF2DE2E6);
        parkedSong = neonText(22, 0xFFFF9E2C);
        pk.addView(parkedClock);
        pk.addView(parkedDate);
        LinearLayout.LayoutParams pslp = new LinearLayout.LayoutParams(-2, -2);
        pslp.topMargin = dp(16);
        pk.addView(parkedSong, pslp);
        parked.addView(pk, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        parked.setVisibility(View.GONE);
        parked.setClickable(true);
        parked.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setParked(false); }
        });
        root.addView(parked, new FrameLayout.LayoutParams(-1, -1));

        // Intro de arranque (solo al encender la radio)
        if (!introShown) {
            int hh = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            if (hh < 6 && getSharedPreferences("neon", MODE_PRIVATE).getBoolean("waNight", true)) {
                final String hora = new SimpleDateFormat("HH:mm", ES).format(new Date());
                handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        String loc = "";
                        try {
                            Location l = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                            if (l != null) loc = "\nÚltima ubicación: " + Notifier.mapLink(l.getLatitude(), l.getLongitude());
                        } catch (Exception ignored) { }
                        Notifier.send(MainActivity.this, "\uD83D\uDEA8 La radio del coche se ha encendido a las " + hora + ". ¿Eres tú?" + loc);
                    }
                }, 20000);
            }
            introShown = true;
            (PREMIUM ? homeRoot : root).addView(new IntroView(this, PREMIUM ? "EDU DRIVE" : "NEON", greeting().toUpperCase(ES), PREMIUM), new FrameLayout.LayoutParams(-1, -1));
            handler.postDelayed(new Runnable() {
                @Override public void run() { showBanner(PREMIUM ? greeting() + "  ·  Buen viaje" : greeting() + " \u2605 Misión: disfrutar del viaje", PREMIUM ? ACCENT : 0xFFFF2D95); }
            }, 3400);
        }

        setContentView(PREMIUM ? homeRoot : root);
        msm = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
        loadTrip();
        updateStats();
        KeepService.start(this);
    }

    // ---------- v3: saludo, banner, aparcado, trayecto, neón ----------
    // ---------- pantalla principal nueva (premium) ----------
    private void buildHome() {
        Wx.load(this);
        homeRoot = new FrameLayout(this);
        homeRoot.setBackgroundColor(0xFF0B1322);
        homeVideo = new WeatherVideo(this);
        homeRoot.addView(homeVideo, new FrameLayout.LayoutParams(-1, -1));
        home = new HomeOverlay(this, new HomeOverlay.Actions() {
            @Override public void onDock(int i, boolean longPress) {
                switch (i) {
                    case 0: case 1: case 3: {           // CarPlay, Mapa, Radio
                        int slot = i == 3 ? 3 : i;
                        if (longPress) { pickApp(slot); break; }
                        String pkg = slotPackage(slot);
                        if (pkg == null) pickApp(slot); else Apps.launch(MainActivity.this, pkg);
                        break;
                    }
                    case 2: if (longPress) pickNavApp(); else startSplit(); break;
                    case 4: ledPalette(); break;
                    case 5:
                        if (longPress) { String pkg = slotPackage(4); if (pkg != null) Apps.launch(MainActivity.this, pkg); }
                        else startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                        break;
                    default: startActivity(new Intent(MainActivity.this, DrawerActivity.class));
                }
            }
            @Override public void onTrip() { startActivity(new Intent(MainActivity.this, SpeedoActivity.class)); }
            @Override public void onClockLong() { startActivity(new Intent(MainActivity.this, SettingsActivity.class)); }
        });
        homeRoot.addView(home, new FrameLayout.LayoutParams(-1, -1));
        refreshHomeData(true);
    }

    /** Tiempo y tráfico: cada 15 minutos; el vídeo se revisa cada minuto (día, atardecer, noche). */
    private void refreshHomeData(boolean force) {
        if (home == null) return;
        String key = Wx.videoKey();
        home.videoKey = key;
        homeVideo.show(key);
        if (force || Wx.stale()) Wx.fetch(this, new Runnable() {
            @Override public void run() {
                String k = Wx.videoKey();
                home.videoKey = k; homeVideo.show(k);
                applyAutoLed();
                home.invalidate();
            }
        });
        if (force || Traffic.stale()) Traffic.fetch(Wx.lat, Wx.lon, new Runnable() {
            @Override public void run() { home.invalidate(); }
        });
        applyAutoLed();
        home.invalidate();
    }

    private static String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h >= 6 && h < 13) return "Buenos días, Edu";
        if (h >= 13 && h < 21) return "Buenas tardes, Edu";
        return "Buenas noches, Edu";
    }

    private final Runnable hideBanner = new Runnable() {
        @Override public void run() {
            banner.animate().alpha(0f).translationY(-dp(30)).setDuration(400).withEndAction(new Runnable() {
                @Override public void run() { banner.setVisibility(View.GONE); }
            });
        }
    };

    void showBanner(String text, int color) {
        handler.removeCallbacks(hideBanner);
        banner.setText(text);
        banner.setShadowLayer(dp(10), 0, 0, color);
        ((GradientDrawable) banner.getBackground()).setStroke(dp(2), color);
        banner.setAlpha(0f);
        banner.setTranslationY(-dp(30));
        banner.setVisibility(View.VISIBLE);
        banner.animate().alpha(1f).translationY(0).setDuration(400);
        handler.postDelayed(hideBanner, 5000);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        lastTouch = System.currentTimeMillis();
        return super.dispatchTouchEvent(ev);
    }

    private void setParked(boolean on) {
        if (on == (parked.getVisibility() == View.VISIBLE)) return;
        if (on) {
            parked.setAlpha(0f);
            parked.setVisibility(View.VISIBLE);
            parked.animate().alpha(1f).setDuration(800);
        } else {
            lastTouch = System.currentTimeMillis();
            parked.animate().alpha(0f).setDuration(300).withEndAction(new Runnable() {
                @Override public void run() { parked.setVisibility(View.GONE); }
            });
        }
    }

    private void checkParked() {
        long now = System.currentTimeMillis();
        boolean idle = now - lastMoving > 120000 && now - lastTouch > 120000;
        // pantalla de reposo desactivada (a petición)
        if (parked.getVisibility() == View.VISIBLE) {
            parkedClock.setText(clock.getText());
            parkedDate.setText(date.getText() + "   " + weather.getText());
            CharSequence song = mTitle.getText();
            parkedSong.setText(controller != null && controller.getMetadata() != null
                    ? "\u266B " + song + "  \u2014  " + mArtist.getText() : "");
        }
    }

    static int lerpColor(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg2 = (b >> 8) & 255, bb2 = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg2 - ag) * t) << 8) | (int) (ab + (bb2 - ab) * t);
    }

    /** Azul tranquilo en ciudad → rosa → rojo a más velocidad. */
    static int speedColor(int kmh) {
        if (kmh <= 50) return lerpColor(0xFF4F6BFF, 0xFF2DE2E6, kmh / 50f);
        if (kmh <= 90) return lerpColor(0xFF2DE2E6, 0xFFFF2D95, (kmh - 50) / 40f);
        return lerpColor(0xFFFF2D95, 0xFFFF2020, (kmh - 90) / 40f);
    }

    private static String today() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    private void loadTrip() {
        tripDay = prefs.getString("tripDay", "");
        if (!tripDay.equals(today())) {
            tripDay = today(); tripKm = 0; tripMs = 0; tripMax = 0;
        } else {
            tripKm = prefs.getFloat("tripKm", 0f);
            tripMs = prefs.getLong("tripMs", 0);
            tripMax = prefs.getInt("tripMax", 0);
        }
    }

    private void saveTrip() {
        prefs.edit().putString("tripDay", tripDay).putFloat("tripKm", tripKm)
                .putLong("tripMs", tripMs).putInt("tripMax", tripMax).apply();
    }

    private static String weekKey() {
        Calendar c = Calendar.getInstance();
        c.setFirstDayOfWeek(Calendar.MONDAY);
        return c.get(Calendar.YEAR) + "-" + c.get(Calendar.WEEK_OF_YEAR);
    }

    private void addWeek(float km, long ms, int kmh) {
        String wk = weekKey();
        SharedPreferences.Editor e = prefs.edit();
        if (!wk.equals(prefs.getString("wkKey", ""))) {
            e.putString("wkKey", wk).putFloat("wkKm", 0f).putLong("wkMs", 0).putInt("wkMax", 0).putInt("wkDays", 0).putString("wkLastDay", "");
            e.apply();
        }
        e = prefs.edit();
        e.putFloat("wkKm", prefs.getFloat("wkKm", 0f) + km);
        e.putLong("wkMs", prefs.getLong("wkMs", 0) + ms);
        if (kmh > prefs.getInt("wkMax", 0) && kmh < 260) e.putInt("wkMax", kmh);
        if (!today().equals(prefs.getString("wkLastDay", ""))) {
            e.putString("wkLastDay", today()).putInt("wkDays", prefs.getInt("wkDays", 0) + 1);
        }
        e.apply();
    }

    /** Cada minuto: aviso de aparcado, resumen semanal y reintento de la cola. */
    private void whatsappTick() {
        if (!Notifier.configured(this)) return;
        long now = System.currentTimeMillis();
        // Aparcado: parado 3 min tras haber conducido al menos 0,5 km
        if (!parkSent && parkCandidate != null && now - lastMoving > 180000 && kmSinceParkMsg >= 0.5f) {
            parkSent = true;
            kmSinceParkMsg = 0f;
            if (prefs.getBoolean("waParked", true)) {
                String hora = new SimpleDateFormat("HH:mm", ES).format(new Date());
                Notifier.send(this, "\uD83D\uDCCD Coche aparcado a las " + hora + "\n"
                        + Notifier.mapLink(parkCandidate.getLatitude(), parkCandidate.getLongitude()));
            }
        }
        // Resumen semanal: domingo desde las 20:00, una vez
        Calendar c = Calendar.getInstance();
        if (prefs.getBoolean("waWeekly", true) && c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                && c.get(Calendar.HOUR_OF_DAY) >= 20 && !weekKey().equals(prefs.getString("wkSent", ""))
                && weekKey().equals(prefs.getString("wkKey", ""))) {
            prefs.edit().putString("wkSent", weekKey()).apply();
            long min = prefs.getLong("wkMs", 0) / 60000;
            Notifier.send(this, String.format(ES,
                    "\uD83D\uDCCA *Resumen de la semana*\n\uD83D\uDE97 %.1f km\n\u23F1 %d h %02d min al volante\n\uD83D\uDCC5 %d días conduciendo\n\u26A1 Máxima: %d km/h\n\u2705 Buen trabajo, Edu.",
                    prefs.getFloat("wkKm", 0f), min / 60, min % 60, prefs.getInt("wkDays", 0), prefs.getInt("wkMax", 0)));
        }
        Notifier.flush(this);
    }

    private void updateStats() {
        long min = tripMs / 60000;
        statsText.setText(String.format(ES, "HOY  %.1f km  \u00B7  %d:%02d h  \u00B7  máx %d", tripKm, min / 60, min % 60, tripMax));
    }

    private void onTrip(Location l, int kmh) {
        if (!tripDay.equals(today())) { tripDay = today(); tripKm = 0; tripMs = 0; tripMax = 0; }
        long now = System.currentTimeMillis();
        if (lastFix != null && kmh >= 3 && (!l.hasAccuracy() || l.getAccuracy() < 30)) {
            float d = lastFix.distanceTo(l);
            long dt = now - lastFixTime;
            if (d < 200 && dt < 10000) {
                tripKm += d / 1000f; tripMs += dt;
                kmSinceParkMsg += d / 1000f;
                addWeek(d / 1000f, dt, kmh);
            }
        }
        lastFix = l;
        lastFixTime = now;
        if (kmh > tripMax && kmh < 260) {
            if (tripMax >= 50 && kmh >= tripMax + 10) showBanner("Nuevo récord de hoy: " + kmh + " km/h", 0xFFFF9E2C);
            tripMax = kmh;
        }
        if (kmh >= 3) lastMoving = now;
        if (kmh >= 10) { parkSent = false; parkCandidate = null; }
        else if (!parkSent) parkCandidate = l;
        if (kmh > 10) setParked(false);
        if (kmh >= 130 && !warned) { warned = true; showBanner("\u26A0 Baja un poco, que hay radares", 0xFFFF2020); }
        if (kmh < 110) warned = false;
        updateStats();
        if (now / 30000 != (now - 1000) / 30000) saveTrip();
    }

    // ---------- LEDs ----------
    private TextView ledPill;
    private FrameLayout homeRoot;
    private WeatherVideo homeVideo;
    private HomeOverlay home;

    private View makeLedRow() {
        ledPill = neonText(18, Color.WHITE);
        ledPill.setGravity(Gravity.CENTER);
        ledPill.setPadding(dp(16), 0, dp(16), 0);
        ledPill.setClickable(true);
        ledPill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { ledPalette(); }
        });
        ledPill.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(52)));
        ledStatus = ledPill;

        led = LedController.get(this);
        led.setListener(new LedController.Listener() {
            @Override public void onLedState(boolean c) {
                ledOn = c;
                paintLedDots();
                if (c && "auto".equals(prefs.getString("ledMode", "manual"))) applyAutoLed();
            }
        });
        paintLedDots();
        return ledPill;
    }

    private boolean ledOn = false;
    private android.app.Dialog ledDialog;

    /** Paleta grande: botones de 90 dp, fáciles de pulsar conduciendo. */
    private void ledPalette() {
        android.widget.GridLayout grid = new android.widget.GridLayout(this);
        grid.setColumnCount(4);
        grid.setPadding(dp(16), dp(16), dp(16), dp(16));
        grid.setBackgroundColor(0xF0101419);
        int n = LED_COLORS.length + 2;
        for (int i = 0; i < n; i++) {
            final int idx = i;
            TextView b = neonText(20, Color.WHITE);
            b.setGravity(Gravity.CENTER);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(22));
            int sel = prefs.getInt("ledSel", -1);
            if (i < LED_COLORS.length) {
                g.setColor(0xFF000000 | LED_COLORS[i]);
            } else {
                b.setText(i == LED_COLORS.length ? "TIEMPO" : "OFF");
                g.setColor(0xFF2A3038);
            }
            int selIdx = i < LED_COLORS.length ? i : (i == LED_COLORS.length ? 9 : 10);
            g.setStroke(dp(sel == selIdx ? 4 : 1), sel == selIdx ? Color.WHITE : 0x44FFFFFF);
            b.setBackground(g);
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
            lp.width = dp(110); lp.height = dp(80);
            lp.setMargins(dp(8), dp(8), dp(8), dp(8));
            b.setLayoutParams(lp);
            b.setClickable(true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (idx < LED_COLORS.length) {
                        int col = LED_COLORS[idx];
                        prefs.edit().putString("ledMode", "manual").putInt("ledColor", col).putInt("ledSel", idx).apply();
                        led.setColorForce(col);
                    } else if (idx == LED_COLORS.length) {
                        prefs.edit().putString("ledMode", "auto").putInt("ledSel", 9).apply();
                        applyAutoLed();
                    } else {
                        prefs.edit().putString("ledMode", "off").putInt("ledSel", 10).apply();
                        led.off();
                    }
                    paintLedDots();
                    if (ledDialog != null) ledDialog.dismiss();
                }
            });
            grid.addView(b);
        }
        ledDialog = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        ledDialog.setContentView(grid);
        ledDialog.show();
    }

    private void paintLedDots() {
        if (ledPill == null) return;
        int sel = prefs.getInt("ledSel", -1);
        String mode = prefs.getString("ledMode", "manual");
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(26));
        int col = 0xFF000000 | prefs.getInt("ledColor", 0x0000FF);
        if ("off".equals(mode)) { g.setColor(0xFF2A3038); ledPill.setText("\uD83D\uDCA1 LEDs  ·  apagados"); }
        else if ("auto".equals(mode)) { g.setColor(0x66000000); ledPill.setText("\uD83D\uDCA1 LEDs  ·  TIEMPO"); }
        else { g.setColor(col & 0xCCFFFFFF); ledPill.setText("\uD83D\uDCA1 LEDs"); }
        g.setStroke(dp(2), ledOn ? 0xFF2DFF6B : 0x55FFFFFF);
        ledPill.setBackground(g);
        ledPill.setTextColor(Color.WHITE);
        ledPill.setShadowLayer(dp(3), 0, 0, 0xCC000000);
    }

    /** Modo TIEMPO: el color de los LEDs sigue al tiempo que hace (la música va por CarPlay y no se ve). */
    private void applyAutoLed() {
        if (led == null || !"auto".equals(prefs.getString("ledMode", "manual"))) return;
        int c = Wx.ledColor();
        led.setColor(c);
        if (bg != null) bg.setGridColor(0xFF000000 | c);
    }

    private boolean hasBlePermission() {
        if (Build.VERSION.SDK_INT < 31) return true;
        return checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission("android.permission.BLUETOOTH_SCAN") == PackageManager.PERMISSION_GRANTED;
    }

    // ---------- Música ----------
    private View makeMusicBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(6), dp(10), dp(6));
        bar.setBackground(tileBg(0xFFFF2D95));

        mArt = new ImageView(this);
        mArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mArt.setImageResource(android.R.drawable.ic_media_play);
        mArt.setColorFilter(0xFFFF2D95);
        bar.addView(mArt, new LinearLayout.LayoutParams(dp(56), dp(56)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, dp(8), 0);
        mTitle = neonText(19, Color.WHITE);
        mTitle.setShadowLayer(dp(8), 0, 0, 0xFFFF2D95);
        mTitle.setSingleLine(true);
        mTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mArtist = neonText(15, 0xFF2DE2E6);
        mArtist.setSingleLine(true);
        mArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(mTitle);
        texts.addView(mArtist);
        bar.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        bar.addView(mediaBtn(android.R.drawable.ic_media_previous, 0));
        mPlay = mediaBtn(android.R.drawable.ic_media_play, 1);
        bar.addView(mPlay);
        bar.addView(mediaBtn(android.R.drawable.ic_media_next, 2));

        bar.setClickable(true);
        bar.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!hasMediaAccess()) {
                    try {
                        startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                    } catch (Exception ignored) { }
                } else if (controller != null) {
                    Apps.launch(MainActivity.this, controller.getPackageName());
                }
            }
        });
        return bar;
    }

    private ImageView mediaBtn(int res, final int action) {
        ImageView b = new ImageView(this);
        b.setImageResource(res);
        b.setColorFilter(Color.WHITE);
        b.setPadding(dp(10), dp(10), dp(10), dp(10));
        b.setClickable(true);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (controller == null) return;
                MediaController.TransportControls t = controller.getTransportControls();
                if (action == 0) t.skipToPrevious();
                else if (action == 2) t.skipToNext();
                else {
                    PlaybackState st = controller.getPlaybackState();
                    if (st != null && st.getState() == PlaybackState.STATE_PLAYING) t.pause(); else t.play();
                }
            }
        });
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        return b;
    }

    private boolean hasMediaAccess() {
        String s = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(getPackageName());
    }

    private final MediaController.Callback mediaCb = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata m) { updateMedia(); }
        @Override public void onPlaybackStateChanged(PlaybackState st) { updateMedia(); }
        @Override public void onSessionDestroyed() { setController(null); }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsCb =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override public void onActiveSessionsChanged(List<MediaController> list) { pickController(list); }
            };

    private void attachMedia() {
        if (!hasMediaAccess()) {
            setController(null);
            mTitle.setText("Toca para ver la música aquí");
            mArtist.setText("Activa \"Edu Drive (música)\" en Acceso a notificaciones");
            return;
        }
        try {
            ComponentName cn = new ComponentName(this, MediaListener.class);
            msm.addOnActiveSessionsChangedListener(sessionsCb, cn);
            pickController(msm.getActiveSessions(cn));
        } catch (SecurityException e) {
            setController(null);
        }
    }

    private void detachMedia() {
        try { msm.removeOnActiveSessionsChangedListener(sessionsCb); } catch (Exception ignored) { }
        if (controller != null) controller.unregisterCallback(mediaCb);
    }

    private void pickController(List<MediaController> list) {
        MediaController best = null;
        if (list != null) {
            for (MediaController c : list) {
                PlaybackState st = c.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) { best = c; break; }
            }
            if (best == null && !list.isEmpty()) best = list.get(0);
        }
        setController(best);
    }

    private void setController(MediaController c) {
        if (controller != null) controller.unregisterCallback(mediaCb);
        controller = c;
        if (controller != null) controller.registerCallback(mediaCb, handler);
        updateMedia();
    }

    private void updateMedia() {
        if (mTitle == null) return;
        if (controller == null || controller.getMetadata() == null) {
            if (hasMediaAccess()) {
                mTitle.setText("Sin música");
                mArtist.setText("Pon algo en CarPlay, Spotify o Bluetooth");
            }
            mArt.setImageResource(android.R.drawable.ic_media_play);
            mArt.setColorFilter(0xFFFF2D95);
            mPlay.setImageResource(android.R.drawable.ic_media_play);
            return;
        }
        MediaMetadata m = controller.getMetadata();
        String t = m.getString(MediaMetadata.METADATA_KEY_TITLE);
        String a = m.getString(MediaMetadata.METADATA_KEY_ARTIST);
        if (a == null) a = m.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        mTitle.setText(t != null ? t : "—");
        mArtist.setText(a != null ? a : "");
        Bitmap art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        if (art != null) {
            mArt.clearColorFilter();
            mArt.setImageBitmap(art);
        } else {
            mArt.setImageResource(android.R.drawable.ic_media_play);
            mArt.setColorFilter(0xFFFF2D95);
        }
        String key = t + "|" + a;
        if (!key.equals(lastSongKey)) { lastSongKey = key; applyAutoLed(); }
        PlaybackState st = controller.getPlaybackState();
        boolean playing = st != null && st.getState() == PlaybackState.STATE_PLAYING;
        mPlay.setImageResource(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
    }

    // ---------- Tiempo (Open-Meteo, sin clave) ----------
    private void maybeUpdateWeather() {
        long now = System.currentTimeMillis();
        if (now - lastWeather < 30 * 60 * 1000L) return;
        lastWeather = now;
        double lat = 36.72, lon = -4.42; // Málaga por defecto
        try {
            Location l = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (l == null) l = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (l != null) { lat = l.getLatitude(); lon = l.getLongitude(); }
        } catch (Exception ignored) { }
        final String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m,weather_code&timezone=auto",
                lat, lon);
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
                    con.setConnectTimeout(8000);
                    con.setReadTimeout(8000);
                    BufferedReader br = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    JSONObject cur = new JSONObject(sb.toString()).getJSONObject("current");
                    final int temp = (int) Math.round(cur.getDouble("temperature_2m"));
                    final int code = cur.getInt("weather_code");
                    runOnUiThread(new Runnable() {
                        @Override public void run() { weather.setText(weatherIcon(code) + " " + temp + "°"); }
                    });
                } catch (Exception e) {
                    lastWeather = 0; // sin internet: se reintenta más tarde
                }
            }
        }).start();
    }

    private static String weatherIcon(int c) {
        if (c == 0) return "\u2600\uFE0F";            // sol
        if (c <= 3) return "\u26C5";                    // nubes y sol
        if (c == 45 || c == 48) return "\uD83C\uDF2B\uFE0F"; // niebla
        if (c >= 51 && c <= 67) return "\uD83C\uDF27\uFE0F"; // lluvia
        if (c >= 71 && c <= 77) return "\u2744\uFE0F";  // nieve
        if (c >= 80 && c <= 82) return "\uD83C\uDF26\uFE0F"; // chubascos
        if (c >= 95) return "\u26C8\uFE0F";             // tormenta
        return "\u2601\uFE0F";
    }

    private View makeTile(final int i) {
        int color = PREMIUM ? (i == 0 ? ACCENT : 0xFFFFFFFF) : COLORS[i];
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

        TextView label = neonText(i == 0 ? (PREMIUM ? 24 : 30) : (PREMIUM ? 14 : 17), color);
        if (PREMIUM) label.setLetterSpacing(0.14f);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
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
                } else if (i == CLAUDE) {
                    // la app oficial no pasa la verificación de Google Play en la radio: se abre claude.ai en el navegador
                    Intent web = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://claude.ai/new"));
                    web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    if (Apps.installed(MainActivity.this, "com.android.chrome")) web.setPackage("com.android.chrome");
                    try { startActivity(web); } catch (Exception e) { web.setPackage(null); startActivity(web); }
                } else if (i == SPLIT) {
                    startSplit();
                } else {
                    String pkg = slotPackage(i);
                    if (pkg == null) pickApp(i); else Apps.launch(MainActivity.this, pkg);
                }
            }
        });
        tile.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (i < SLOTS) pickApp(i);
                else if (i == SPLIT) pickNavApp();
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
        if (PREMIUM) {
            GradientDrawable n = new GradientDrawable();
            n.setColor(glass()); n.setCornerRadius(dp(22)); n.setStroke(dp(1), 0x2EFFFFFF);
            GradientDrawable pr = new GradientDrawable();
            pr.setColor(0x40FFFFFF); pr.setCornerRadius(dp(22)); pr.setStroke(dp(1), (color & 0x00FFFFFF) | 0x99000000);
            StateListDrawable sl = new StateListDrawable();
            sl.addState(new int[]{android.R.attr.state_pressed}, pr);
            sl.addState(new int[]{}, n);
            return sl;
        }
        GradientDrawable normal = new GradientDrawable();
        normal.setColor(0xB80E0820);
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

    // ---------- Velocímetro + GPS (pantalla dividida) ----------
    String navPackage() {
        String saved = prefs.getString("navApp", null);
        if (saved != null && Apps.installed(this, saved)) return saved;
        String z = zlinkPackage();
        if (z != null) return z;
        for (String[] n : NAV_APPS) if (Apps.installed(this, n[1])) return n[1];
        return null;
    }

    private void pickNavApp() {
        final List<String[]> avail = new java.util.ArrayList<>();
        String z = zlinkPackage();
        if (z != null) avail.add(new String[]{"CarPlay (ZLink)", z});
        for (String[] n : NAV_APPS) if (!n[1].contains("zlink") && Apps.installed(this, n[1])) avail.add(n);
        if (avail.isEmpty()) {
            android.widget.Toast.makeText(this, "Instala Waze, Google Maps u OsmAnd en la radio", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = new String[avail.size()];
        for (int k = 0; k < names.length; k++) names[k] = avail.get(k)[0];
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("App de navegación para la otra mitad")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        prefs.edit().putString("navApp", avail.get(w)[1]).apply();
                        startSplit();
                    }
                }).show();
    }

    private void startSplit() {
        String nav = navPackage();
        if (nav == null) { pickNavApp(); return; }
        if (!SplitService.enabled()) {
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Activar pantalla dividida")
                    .setMessage("Para dividir la pantalla solo, activa \"Edu Drive\" en Ajustes → Accesibilidad (una sola vez).")
                    .setPositiveButton("Abrir Accesibilidad", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception ignored) { }
                        }
                    })
                    .setNegativeButton("Cancelar", null).show();
            return;
        }
        SplitService.splitWith(nav);
    }

    String slotPackage(int i) {
        String saved = prefs.getString("slot" + i, null);
        if (saved != null && Apps.installed(this, saved)) return saved;
        for (String p : DEFAULTS[i]) if (Apps.installed(this, p)) return p;
        return null;
    }

    private void refreshTiles() {
        PackageManager pm = getPackageManager();
        for (int i = 0; i < TILES; i++) {
            if (i == CLAUDE) {
                labels[i].setText("Claude");
                try { icons[i].clearColorFilter(); icons[i].setImageDrawable(pm.getApplicationIcon(CLAUDE_PKG)); }
                catch (PackageManager.NameNotFoundException e) {
                    icons[i].setImageResource(android.R.drawable.ic_btn_speak_now);
                    icons[i].setColorFilter(PREMIUM ? ACCENT : COLORS[CLAUDE]);
                }
                continue;
            }
            if (i == SPLIT) {
                labels[i].setText("Velo + GPS");
                icons[i].setImageResource(R.drawable.ic_split);
                icons[i].setColorFilter(PREMIUM ? ACCENT : COLORS[SPLIT]);
                continue;
            }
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
                icons[i].setColorFilter(PREMIUM ? ACCENT : COLORS[0]);
                labels[i].setText(custom != null && pkg != null && !isZlink(pkg) ? custom : "CarPlay");
                continue;
            }
            if (pkg == null) {
                icons[i].setImageResource(android.R.drawable.ic_input_add);
                icons[i].setColorFilter(PREMIUM ? 0xFFFFFFFF : COLORS[i]);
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
        if (home != null) {
            home.tripKm = tripKm; home.tripMs = tripMs; home.tripMax = tripMax;
            home.weekKm = prefs.getFloat("wkKm", 0f);
            home.greeting = greeting();
            home.invalidate();
        }
        Date now = new Date();
        clock.setText(new SimpleDateFormat("HH:mm", ES).format(now));
        String d = new SimpleDateFormat("EEEE dd/MM/yyyy", ES).format(now);
        date.setText(d.substring(0, 1).toUpperCase(ES) + d.substring(1));
    }

    private void startGps() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (Build.VERSION.SDK_INT >= 31) {
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                        "android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT"}, 1);
            } else {
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
            }
            return;
        }
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
        } catch (Exception ignored) { }
        if (hasBlePermission()) led.start();
        else if (Build.VERSION.SDK_INT >= 31) requestPermissions(new String[]{"android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT"}, 2);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == 2) { if (hasBlePermission()) led.start(); return; }
        if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startGps();
    }

    @Override protected void onResume() {
        super.onResume();
        if (PREMIUM != isPremium(this)) { recreate(); return; }
        if (homeVideo != null) { homeVideo.resume(); refreshHomeData(false); }
        loadTrip();
        updateStats();
        refreshTiles();
        handler.removeCallbacks(clockTick);
        handler.post(clockTick);
        startGps();
        attachMedia();
        maybeUpdateWeather();
    }

    @Override protected void onPause() {
        handler.removeCallbacks(clockTick);
        if (homeVideo != null) homeVideo.pause();
        detachMedia();
        saveTrip();
        try { lm.removeUpdates(this); } catch (Exception ignored) { }
        super.onPause();
    }

    @Override public void onBackPressed() { /* launcher: no salir */ }

    // LocationListener (se implementan todos para Android 10)
    @Override public void onLocationChanged(Location l) {
        int kmh = l.hasSpeed() ? Math.round(l.getSpeed() * 3.6f) : 0;
        if (kmh < 2) kmh = 0;
        speed.setText(String.valueOf(kmh));
        sightView.setText(String.valueOf(kmh));
        if (stars != null) stars.setSpeed(kmh);
        int sc = PREMIUM ? (kmh < 110 ? ACCENT : lerpColor(0xFFFFC46B, 0xFFFF5A4A, (kmh - 110) / 30f)) : speedColor(kmh);
        speed.setTextColor(sc);
        speed.setShadowLayer(dp(10), 0, 0, sc);
        sightView.setColor(sc);
        bg.setGridColor(lerpColor(0xFFFF3CA0, sc, 0.6f));
        onTrip(l, kmh);
        Wx.setPos(this, l.getLatitude(), l.getLongitude());
    }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { speed.setText("--"); sightView.setText("--"); }
}
