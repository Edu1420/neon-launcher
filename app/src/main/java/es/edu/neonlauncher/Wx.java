package es.edu.neonlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Tiempo compartido por la pantalla principal y el velocímetro (Open-Meteo, gratis). */
final class Wx {
    private Wx() { }

    static int code = -1;
    static float temp = Float.NaN, wind = 0, tmax = Float.NaN, tmin = Float.NaN;
    static final String[] hLabel = new String[4];
    static final int[] hCode = new int[4], hTemp = new int[4];
    static final boolean[] hNight = new boolean[4];
    static boolean rainSoon = false;
    static int rainUntil = -1;
    static long updated = 0, sunrise = 0, sunset = 0;
    static double lat = 36.72, lon = -4.42;
    private static volatile boolean busy = false;
    private static final Handler H = new Handler(Looper.getMainLooper());

    static void load(Context c) {
        SharedPreferences p = Notifier.prefs(c);
        lat = p.getFloat("wxLat", (float) lat);
        lon = p.getFloat("wxLon", (float) lon);
        String j = p.getString("wxJson", null);
        if (j != null) try { parse(j); updated = p.getLong("wxTime", 0); } catch (Exception ignored) { }
    }

    static void setPos(Context c, double la, double lo) {
        if (Math.abs(la - lat) > 0.05 || Math.abs(lo - lon) > 0.05)
            Notifier.prefs(c).edit().putFloat("wxLat", (float) la).putFloat("wxLon", (float) lo).apply();
        lat = la; lon = lo;
    }

    static boolean stale() { return System.currentTimeMillis() - updated > 15 * 60000L; }

    static void fetch(final Context ctx, final Runnable done) {
        if (busy) return;
        busy = true;
        final Context c = ctx.getApplicationContext();
        final String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f"
                        + "&current=temperature_2m,weather_code,is_day,wind_speed_10m"
                        + "&hourly=temperature_2m,weather_code,precipitation_probability,is_day"
                        + "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset"
                        + "&timezone=auto&forecast_days=2&timeformat=unixtime", lat, lon);
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
                    con.setConnectTimeout(8000); con.setReadTimeout(10000);
                    BufferedReader br = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder(); String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    final String j = sb.toString();
                    H.post(new Runnable() {
                        @Override public void run() {
                            try {
                                parse(j);
                                updated = System.currentTimeMillis();
                                Notifier.prefs(c).edit().putString("wxJson", j).putLong("wxTime", updated).apply();
                            } catch (Exception ignored) { }
                            busy = false;
                            if (done != null) done.run();
                        }
                    });
                } catch (Exception e) { busy = false; }
            }
        }).start();
    }

    static void parse(String json) throws Exception {
        JSONObject o = new JSONObject(json);
        JSONObject cur = o.getJSONObject("current");
        code = cur.getInt("weather_code");
        temp = (float) cur.getDouble("temperature_2m");
        wind = (float) cur.optDouble("wind_speed_10m", 0);
        JSONObject d = o.getJSONObject("daily");
        tmax = (float) d.getJSONArray("temperature_2m_max").getDouble(0);
        tmin = (float) d.getJSONArray("temperature_2m_min").getDouble(0);
        sunrise = d.getJSONArray("sunrise").getLong(0) * 1000L;
        sunset = d.getJSONArray("sunset").getLong(0) * 1000L;
        JSONObject h = o.getJSONObject("hourly");
        JSONArray t = h.getJSONArray("time");
        long now = System.currentTimeMillis() / 1000L;
        int i0 = 0;
        for (int i = 0; i < t.length(); i++) if (t.getLong(i) <= now) i0 = i;
        JSONArray ht = h.getJSONArray("temperature_2m"), hc = h.getJSONArray("weather_code"),
                hp = h.getJSONArray("precipitation_probability"), hd = h.getJSONArray("is_day");
        SimpleDateFormat f = new SimpleDateFormat("HH", Locale.US);
        for (int k = 0; k < 4 && i0 + k < t.length(); k++) {
            hLabel[k] = k == 0 ? "Ahora" : f.format(new Date(t.getLong(i0 + k) * 1000L));
            hCode[k] = hc.getInt(i0 + k);
            hTemp[k] = (int) Math.round(ht.getDouble(i0 + k));
            hNight[k] = hd.optInt(i0 + k, 1) == 0;
        }
        rainSoon = false; rainUntil = -1;
        boolean rainingNow = isRain(code);
        for (int k = 0; k < 4 && i0 + k < t.length(); k++) {
            if (hp.optInt(i0 + k, 0) >= 50 || isRain(hc.getInt(i0 + k))) rainSoon = true;
        }
        if (rainingNow || rainSoon) {
            for (int k = 0; k < 12 && i0 + k < t.length(); k++) {
                boolean r = hp.optInt(i0 + k, 0) >= 50 || isRain(hc.getInt(i0 + k));
                if (r) rainUntil = Integer.parseInt(f.format(new Date((t.getLong(i0 + k) + 3600) * 1000L)));
                else if (rainUntil >= 0) break;
            }
        }
    }

    static boolean isRain(int c) { return (c >= 51 && c <= 67) || (c >= 80 && c <= 82) || c >= 95; }

    private static long[] sun() {
        long now = System.currentTimeMillis();
        if (sunrise > 0 && Math.abs(now - sunrise) < 20 * 3600000L) return new long[]{sunrise, sunset};
        return Sky.sunTimes(lat, lon, now);
    }

    static boolean isNight() {
        long now = System.currentTimeMillis(); long[] s = sun();
        return now < s[0] || now > s[1];
    }

    static boolean isDusk() {
        long now = System.currentTimeMillis(); long[] s = sun();
        return Math.abs(now - s[0]) < 45 * 60000L || Math.abs(now - s[1]) < 45 * 60000L;
    }

    /** Código válido solo si el dato tiene menos de 3 horas. */
    static int codeNow() { return System.currentTimeMillis() - updated < 3 * 3600000L ? code : -1; }

    static String videoKey() {
        int c = codeNow();
        boolean night = isNight();
        if (c >= 95) return night ? "tormenta_noche" : "tormenta";
        if (isRain(c)) return night ? "lluvia_noche" : "lluvia";
        if ((c >= 71 && c <= 77) || c == 85 || c == 86) return "nieve";
        if (c == 45 || c == 48) return "niebla";
        if (isDusk()) return "atardecer";
        if (night) return c >= 2 ? "noche_nubes" : "noche";
        if (c < 0) return "poco_nuboso";
        if (c == 0) return "despejado";
        if (c <= 2) return "poco_nuboso";
        return "nublado";
    }

    /** Fondos claros: hace falta oscurecer más para leer. */
    static boolean lightBackground(String key) {
        return key.equals("lluvia") || key.equals("nieve") || key.equals("nublado") || key.equals("niebla") || key.equals("despejado");
    }

    static int ledColor() {
        switch (videoKey()) {
            case "despejado": return 0x0080FF;
            case "poco_nuboso": return 0x00C0FF;
            case "niebla": return 0x00FFFF;
            case "lluvia": return 0x0000FF;
            case "lluvia_noche": return 0x0040FF;
            case "tormenta": case "tormenta_noche": return 0x8000FF;
            case "noche": return 0x2000FF;
            case "noche_nubes": return 0x6000FF;
            case "atardecer": return 0xFF6000;
            default: return 0xFFFFFF; // nublado, nieve
        }
    }

    static String desc(int c) {
        if (c < 0) return "Sin datos";
        if (c == 0) return isNight() ? "Despejado" : "Despejado";
        if (c <= 2) return "Poco nuboso";
        if (c == 3) return "Nublado";
        if (c == 45 || c == 48) return "Niebla";
        if (c >= 51 && c <= 57) return "Llovizna";
        if (c >= 61 && c <= 67) return "Lluvia";
        if (c >= 71 && c <= 77) return "Nieve";
        if (c >= 80 && c <= 82) return "Chubascos";
        if (c == 85 || c == 86) return "Nieve";
        return "Tormenta";
    }

    static String symbol(int c, boolean night) {
        if (c < 0) return "–";
        if (c >= 95) return "\u26A1";
        if (isRain(c)) return "\u2602";
        if ((c >= 71 && c <= 77) || c == 85 || c == 86) return "\u2744";
        if (c == 45 || c == 48) return "\u2261";
        if (c >= 2) return "\u2601";
        return night ? "\u263E" : "\u2600";
    }

    /** {símbolo, título, detalle} para la tarjeta de la capota. */
    static String[] capota() {
        int c = codeNow();
        if (c < 0) return new String[]{"\u2022", "Sin datos del tiempo", "Necesita conexión (SIM)"};
        int t = Math.round(temp);
        if (isRain(c) || rainSoon) {
            String sub = rainUntil >= 0 ? String.format(Locale.US, "Lluvia hasta las %02d:00", rainUntil % 24) : "Posible lluvia en las próximas horas";
            return new String[]{"\u2602", "Hoy mejor con capota", sub};
        }
        if (wind >= 25) return new String[]{"\u2261", "Mucho viento: mejor capota", Math.round(wind) + " km/h de viento"};
        if (isNight()) {
            return t < 14 ? new String[]{"\u263E", "Noche fresca: mejor capota", t + "°"}
                    : new String[]{"\u263E", "Buena noche para ir descapotado", t + "° · sin lluvia"};
        }
        if (t >= 14) return new String[]{"\u2600", "Buen día para ir descapotado", t + "° · sin lluvia · viento flojo"};
        return new String[]{"\u2744", "Hace fresco: mejor capota", t + "°"};
    }
}
