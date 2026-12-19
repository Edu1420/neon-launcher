package es.edu.neonlauncher;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.RouteInfo;
import android.net.wifi.WifiNetworkSpecifier;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Detective de dashcam: se conecta a su wifi y prueba puertos y direcciones típicas. */
public class CameraProbeActivity extends Activity {
    private static final int[] PORTS = {21, 23, 80, 81, 443, 554, 1935, 2000, 3333, 5000, 6035, 6666, 7070, 8000,
            8080, 8081, 8090, 8192, 8554, 8888, 9000, 10000, 10080, 34567};
    private static final String[] RTSP_PATHS = {"/", "/live", "/?action=stream", "/liveRTSP/av4", "/liveRTSP/av1",
            "/liveRTSP/av2", "/av0_0", "/av0_1", "/stream0", "/stream1", "/h264", "/0", "/1", "/live/ch00_0",
            "/live/ch01_0", "/front", "/rear", "/live/tcp/av0", "/video", "/xxx.mov"};
    private static final String[] HTTP_PATHS = {"/", "/app/getproductinfo", "/app/getdeviceattr",
            "/cgi-bin/Config.cgi?action=get&property=Camera.Menu.*", "/?custom=1&cmd=3014", "/?action=stream", "/mjpeg"};

    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView log;
    private final StringBuilder sb = new StringBuilder();
    private ConnectivityManager cm;
    private ConnectivityManager.NetworkCallback cb;
    private Network net;
    private volatile boolean running = false;

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    void out(final String s) {
        h.post(new Runnable() {
            @Override public void run() {
                sb.append(s).append('\n');
                log.setText(sb);
            }
        });
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0620);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(24), dp(16), dp(24), dp(16));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        TextView title = new TextView(this);
        title.setText("DETECTIVE DE DASHCAM");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTextColor(0xFFFF2D95);
        title.setTypeface(MainActivity.font());
        title.setShadowLayer(dp(8), 0, 0, 0xFFFF2D95);
        col.addView(title);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button go = new Button(this);
        go.setText("Buscar");
        Button copy = new Button(this);
        copy.setText("Copiar resultado");
        btns.addView(go);
        btns.addView(copy);
        col.addView(btns);

        ScrollView sv = new ScrollView(this);
        log = new TextView(this);
        log.setTextColor(0xFFCCFFEE);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        log.setTextIsSelectable(true);
        sv.addView(log);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { start(); }
        });
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager cbm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cbm.setPrimaryClip(ClipData.newPlainText("dashcam", sb.toString()));
                Toast.makeText(CameraProbeActivity.this, "Copiado", Toast.LENGTH_SHORT).show();
            }
        });
        setContentView(root);
        start();
    }

    private void start() {
        if (running) return;
        running = true;
        sb.setLength(0);
        out("Buscando la wifi de la dashcam…");
        // ¿ya hay una wifi conectada?
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities nc = cm.getNetworkCapabilities(n);
            if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) { onNet(n, "wifi ya conectada"); return; }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            String ssid = Notifier.prefs(this).getString("camSsid", "CVR_Descapotable");
            String pass = Notifier.prefs(this).getString("camPass", "12345678");
            out("Pidiendo conexión a " + ssid + " (acepta el aviso de Android si sale)");
            WifiNetworkSpecifier spec = new WifiNetworkSpecifier.Builder().setSsid(ssid).setWpa2Passphrase(pass).build();
            NetworkRequest req = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .setNetworkSpecifier(spec).build();
            cb = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network n) { onNet(n, "conectado por el launcher"); }
                @Override public void onUnavailable() { out("No se pudo conectar a la wifi de la cámara."); running = false; }
            };
            try { cm.requestNetwork(req, cb); } catch (Exception e) { out("Error pidiendo wifi: " + e); running = false; }
        } else {
            out("Conecta la radio a la wifi de la cámara en Ajustes y vuelve a pulsar Buscar.");
            running = false;
        }
    }

    private void onNet(final Network n, String how) {
        net = n;
        try { cm.bindProcessToNetwork(n); } catch (Exception ignored) { }
        out("Red: " + how);
        new Thread(new Runnable() { @Override public void run() { probe(n); } }).start();
    }

    private void probe(Network n) {
        try {
            Set<String> hosts = new LinkedHashSet<>();
            LinkProperties lp = cm.getLinkProperties(n);
            if (lp != null) {
                for (LinkAddress la : lp.getLinkAddresses()) {
                    if (la.getAddress() instanceof Inet4Address) {
                        byte[] a = la.getAddress().getAddress();
                        out("Mi IP: " + la.getAddress().getHostAddress());
                        hosts.add((a[0] & 255) + "." + (a[1] & 255) + "." + (a[2] & 255) + ".1");
                        hosts.add((a[0] & 255) + "." + (a[1] & 255) + "." + (a[2] & 255) + ".254");
                    }
                }
                for (RouteInfo r : lp.getRoutes()) {
                    if (r.getGateway() instanceof Inet4Address && !r.getGateway().isAnyLocalAddress())
                        hosts.add(r.getGateway().getHostAddress());
                }
                if (Build.VERSION.SDK_INT >= 30 && lp.getDhcpServerAddress() != null)
                    hosts.add(lp.getDhcpServerAddress().getHostAddress());
            }
            hosts.add("192.168.10.1");
            out("Probando: " + hosts);

            for (final String host : hosts) {
                final List<Integer> open = Collections.synchronizedList(new ArrayList<Integer>());
                ExecutorService ex = Executors.newFixedThreadPool(8);
                for (final int p : PORTS) {
                    ex.submit(new Runnable() {
                        @Override public void run() {
                            Socket s = null;
                            try {
                                s = net.getSocketFactory().createSocket();
                                s.connect(new InetSocketAddress(host, p), 800);
                                open.add(p);
                            } catch (Exception ignored) {
                            } finally { try { if (s != null) s.close(); } catch (Exception ignored) { } }
                        }
                    });
                }
                ex.shutdown();
                ex.awaitTermination(15, TimeUnit.SECONDS);
                Collections.sort(open);
                out("\n== " + host + " → puertos abiertos: " + (open.isEmpty() ? "ninguno" : open.toString()));
                for (int p : open) {
                    String r = talk(host, p, "OPTIONS rtsp://" + host + ":" + p + "/ RTSP/1.0\r\nCSeq: 1\r\n\r\n");
                    if (r.startsWith("RTSP/")) {
                        out("  [" + p + "] RTSP: " + firstLine(r));
                        for (String path : RTSP_PATHS) {
                            String url = "rtsp://" + host + ":" + p + path;
                            String d = talk(host, p, "DESCRIBE " + url + " RTSP/1.0\r\nCSeq: 2\r\nAccept: application/sdp\r\n\r\n");
                            String fl = firstLine(d);
                            if (fl.contains(" 200")) out("    ✓ " + url + "  (" + mediaHint(d) + ")");
                            else if (!fl.isEmpty() && !fl.contains("404")) out("    · " + path + " → " + fl);
                        }
                        continue;
                    }
                    for (String path : HTTP_PATHS) {
                        String hr = talk(host, p, "GET " + path + " HTTP/1.0\r\nHost: " + host + "\r\nConnection: close\r\n\r\n");
                        String fl = firstLine(hr);
                        if (fl.startsWith("HTTP/")) {
                            String ct = header(hr, "content-type");
                            String body = body(hr);
                            out("  [" + p + "] GET " + path + " → " + fl + (ct.isEmpty() ? "" : "  " + ct)
                                    + (body.isEmpty() ? "" : "\n      " + body));
                        } else if (!hr.isEmpty() && path.equals("/")) {
                            out("  [" + p + "] responde algo no-HTTP: " + printable(hr));
                            break;
                        }
                    }
                }
            }
            out("\nFIN. Pulsa \"Copiar resultado\" o haz una foto y mándamela.");
        } catch (Exception e) {
            out("Error: " + e);
        } finally {
            running = false;
        }
    }

    private String talk(String host, int port, String req) {
        Socket s = null;
        try {
            s = net.getSocketFactory().createSocket();
            s.connect(new InetSocketAddress(host, port), 1200);
            s.setSoTimeout(1500);
            OutputStream o = s.getOutputStream();
            o.write(req.getBytes(StandardCharsets.US_ASCII));
            o.flush();
            InputStream in = s.getInputStream();
            byte[] buf = new byte[1500];
            int total = 0, r;
            long end = System.currentTimeMillis() + 1500;
            while (total < buf.length && System.currentTimeMillis() < end && (r = in.read(buf, total, buf.length - total)) > 0) {
                total += r;
                if (total > 600) break;
            }
            return new String(buf, 0, total, StandardCharsets.ISO_8859_1);
        } catch (Exception e) {
            return "";
        } finally { try { if (s != null) s.close(); } catch (Exception ignored) { } }
    }

    private static String firstLine(String s) { int i = s.indexOf('\n'); return (i < 0 ? s : s.substring(0, i)).trim(); }

    private static String header(String s, String name) {
        for (String l : s.split("\r?\n")) {
            if (l.isEmpty()) break;
            if (l.toLowerCase().startsWith(name + ":")) return l.substring(name.length() + 1).trim();
        }
        return "";
    }

    private static String body(String s) {
        int i = s.indexOf("\r\n\r\n");
        if (i < 0) return "";
        String b = s.substring(i + 4);
        return printable(b.length() > 160 ? b.substring(0, 160) : b);
    }

    private static String printable(String s) {
        StringBuilder r = new StringBuilder();
        for (char c : s.toCharArray()) r.append(c >= 32 && c < 127 ? c : (c == '\n' ? ' ' : '.'));
        String t = r.toString().trim();
        return t.length() > 160 ? t.substring(0, 160) : t;
    }

    private static String mediaHint(String sdp) {
        StringBuilder m = new StringBuilder();
        for (String l : sdp.split("\r?\n")) if (l.startsWith("m=") || l.startsWith("a=rtpmap")) m.append(l.trim()).append("; ");
        String t = m.toString();
        return t.length() > 140 ? t.substring(0, 140) : t;
    }

    @Override protected void onDestroy() {
        try { cm.bindProcessToNetwork(null); } catch (Exception ignored) { }
        if (cb != null) try { cm.unregisterNetworkCallback(cb); } catch (Exception ignored) { }
        super.onDestroy();
    }
}
