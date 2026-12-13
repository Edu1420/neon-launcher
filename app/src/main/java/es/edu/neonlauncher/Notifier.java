package es.edu.neonlauncher;

import android.content.Context;
import android.content.SharedPreferences;

import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Envía avisos por WhatsApp con CallMeBot. Si no hay internet, guarda en cola y reintenta. */
final class Notifier {
    private Notifier() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("neon", Context.MODE_PRIVATE);
    }

    static boolean configured(Context c) {
        SharedPreferences p = prefs(c);
        return !p.getString("waPhone", "").isEmpty() && !p.getString("waKey", "").isEmpty();
    }

    /** Añade a la cola y lanza el envío. */
    static synchronized void send(Context c, String text) {
        if (!configured(c)) return;
        SharedPreferences p = prefs(c);
        String q = p.getString("waQueue", "");
        // Cola sencilla separada por \u001E, máx. 10 mensajes
        String[] parts = q.isEmpty() ? new String[0] : q.split("\u001E");
        StringBuilder sb = new StringBuilder();
        int start = Math.max(0, parts.length - 9);
        for (int i = start; i < parts.length; i++) sb.append(parts[i]).append('\u001E');
        sb.append(text.replace('\u001E', ' '));
        p.edit().putString("waQueue", sb.toString()).apply();
        flush(c);
    }

    private static volatile boolean flushing = false;

    /** Intenta mandar lo que haya en cola (en segundo plano). */
    static void flush(final Context ctx) {
        if (flushing || !configured(ctx)) return;
        final Context c = ctx.getApplicationContext();
        if (prefs(c).getString("waQueue", "").isEmpty()) return;
        flushing = true;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    while (true) {
                        String q;
                        synchronized (Notifier.class) { q = prefs(c).getString("waQueue", ""); }
                        if (q.isEmpty()) break;
                        int cut = q.indexOf('\u001E');
                        String first = cut < 0 ? q : q.substring(0, cut);
                        if (!post(c, first)) break; // sin conexión: se reintenta más tarde
                        synchronized (Notifier.class) {
                            String now = prefs(c).getString("waQueue", "");
                            String rest = now.startsWith(first)
                                    ? (now.length() > first.length() ? now.substring(first.length() + 1) : "")
                                    : now;
                            prefs(c).edit().putString("waQueue", rest).apply();
                        }
                        Thread.sleep(2500); // CallMeBot pide no saturar
                    }
                } catch (Exception ignored) {
                } finally {
                    flushing = false;
                }
            }
        }).start();
    }

    /** Envío inmediato (para el botón de prueba). Devuelve true si el servidor respondió OK. */
    static boolean post(Context c, String text) {
        try {
            SharedPreferences p = prefs(c);
            String url = "https://api.callmebot.com/whatsapp.php?phone="
                    + URLEncoder.encode(p.getString("waPhone", "").replace(" ", ""), "UTF-8")
                    + "&text=" + URLEncoder.encode(text, "UTF-8")
                    + "&apikey=" + URLEncoder.encode(p.getString("waKey", "").trim(), "UTF-8");
            HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(10000);
            con.setReadTimeout(15000);
            int code = con.getResponseCode();
            con.disconnect();
            return code >= 200 && code < 300;
        } catch (Exception e) {
            return false;
        }
    }

    static String mapLink(double lat, double lon) {
        return String.format(java.util.Locale.US, "https://maps.google.com/?q=%.6f,%.6f", lat, lon);
    }
}
