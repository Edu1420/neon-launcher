package es.edu.neonlauncher;

import android.location.Location;
import android.os.Handler;
import android.os.Looper;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.BufferedInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** Incidencias de tráfico oficiales de la DGT (DATEX II v3.7) cerca del coche. */
final class Traffic {
    private Traffic() { }

    static final String URL_DGT = "https://nap.dgt.es/datex2/v3/dgt/SituationPublication/datex2_v37.xml";
    static final float RADIUS_KM = 15f;

    static final class Inc {
        String icon, road, label; float dist; String km;
    }

    static List<Inc> list = new ArrayList<>();
    static String status = "Sin conexión";
    static long updated = 0;
    private static volatile boolean busy = false;
    private static final Handler H = new Handler(Looper.getMainLooper());

    static boolean stale() { return System.currentTimeMillis() - updated > 15 * 60000L; }

    static void fetch(final double lat, final double lon, final Runnable done) {
        if (busy) return;
        busy = true;
        new Thread(new Runnable() {
            @Override public void run() {
                final List<Inc> out = new ArrayList<>();
                boolean ok = false;
                try {
                    HttpURLConnection con = (HttpURLConnection) new URL(URL_DGT).openConnection();
                    con.setConnectTimeout(10000); con.setReadTimeout(30000);
                    con.setRequestProperty("Accept-Encoding", "gzip");
                    java.io.InputStream in = new BufferedInputStream(con.getInputStream());
                    if ("gzip".equalsIgnoreCase(con.getContentEncoding())) in = new java.util.zip.GZIPInputStream(in);
                    XmlPullParserFactory f = XmlPullParserFactory.newInstance();
                    f.setNamespaceAware(true);
                    XmlPullParser p = f.newPullParser();
                    p.setInput(in, "UTF-8");
                    String type = null, road = null, sub = null, km = null, tag = null;
                    double la = Double.NaN, lo = Double.NaN;
                    boolean inRec = false;
                    float[] d = new float[1];
                    for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
                        if (ev == XmlPullParser.START_TAG) {
                            tag = p.getName();
                            if ("situationRecord".equals(tag)) {
                                inRec = true; road = null; sub = null; km = null; la = Double.NaN; lo = Double.NaN;
                                type = null;
                                for (int i = 0; i < p.getAttributeCount(); i++)
                                    if ("type".equals(p.getAttributeName(i))) type = p.getAttributeValue(i);
                            }
                        } else if (ev == XmlPullParser.TEXT && inRec && tag != null) {
                            String t = p.getText().trim();
                            if (t.isEmpty()) continue;
                            if (tag.equals("latitude") && Double.isNaN(la)) la = parse(t);
                            else if (tag.equals("longitude") && Double.isNaN(lo)) lo = parse(t);
                            else if (tag.equals("roadNumber") && road == null) road = t;
                            else if (tag.equals("roadName") && road == null) road = t;
                            else if (km == null && tag.toLowerCase(Locale.US).contains("kilomet")) km = t;
                            else if (sub == null && tag.endsWith("Type") && !tag.startsWith("value") && !tag.startsWith("source")) sub = t;
                        } else if (ev == XmlPullParser.END_TAG) {
                            if ("situationRecord".equals(p.getName()) && inRec) {
                                inRec = false;
                                if (!Double.isNaN(la) && !Double.isNaN(lo)) {
                                    Location.distanceBetween(lat, lon, la, lo, d);
                                    if (d[0] / 1000f <= RADIUS_KM) {
                                        Inc inc = new Inc();
                                        inc.dist = d[0] / 1000f;
                                        inc.road = road != null ? road : "Carretera";
                                        String[] lab = label(type, sub);
                                        inc.icon = lab[0]; inc.label = lab[1];
                                        inc.km = km;
                                        out.add(inc);
                                    }
                                }
                            }
                            tag = null;
                        }
                    }
                    in.close();
                    ok = true;
                } catch (Exception ignored) { }
                Collections.sort(out, new Comparator<Inc>() {
                    @Override public int compare(Inc a, Inc b) { return Float.compare(a.dist, b.dist); }
                });
                final List<Inc> top = new ArrayList<>();
                HashSet<String> seen = new HashSet<>();
                for (Inc i : out) {
                    if (seen.add(i.road + i.label)) top.add(i);
                    if (top.size() == 3) break;
                }
                final boolean fine = ok;
                H.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        if (fine) {
                            list = top;
                            updated = System.currentTimeMillis();
                            status = top.isEmpty() ? "Sin incidencias" : "";
                        } else if (updated == 0) status = "Sin conexión";
                        if (done != null) done.run();
                    }
                });
            }
        }).start();
    }

    private static double parse(String s) { try { return Double.parseDouble(s); } catch (Exception e) { return Double.NaN; } }

    private static String[] label(String type, String sub) {
        String t = type == null ? "" : type.toLowerCase(Locale.US);
        String s = sub == null ? "" : sub.toLowerCase(Locale.US);
        if (t.contains("accident")) return new String[]{"\u26A0", "Accidente"};
        if (t.contains("works") || t.contains("maintenance") || t.contains("construction")) return new String[]{"\u2692", "Obras"};
        if (t.contains("abnormaltraffic")) {
            if (s.contains("stationary") || s.contains("queu")) return new String[]{"\u26A0", "Retención"};
            if (s.contains("slow")) return new String[]{"\u26A0", "Tráfico lento"};
            return new String[]{"\u26A0", "Tráfico denso"};
        }
        if (t.contains("obstruction") || t.contains("animal") || t.contains("vehicle")) return new String[]{"\u26A0", "Obstáculo en la vía"};
        if (t.contains("environment") || t.contains("weather") || t.contains("wind") || t.contains("precip")) return new String[]{"\u2601", "Mal tiempo"};
        if (t.contains("lane") || t.contains("carriageway") || t.contains("management")) return new String[]{"\u26D4", "Carril cortado"};
        if (t.contains("speed")) return new String[]{"\u26A0", "Limitación de velocidad"};
        return new String[]{"\u26A0", "Incidencia"};
    }
}
