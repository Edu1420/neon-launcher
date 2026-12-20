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
import java.net.ConnectException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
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
    private volatile boolean deep = false;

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
        Button full = new Button(this);
        full.setText("Escaneo completo (3 min)");
        btns.addView(go);
        btns.addView(full);
        btns.addView(copy);
        full.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { deep = true; start(); }
        });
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
            @Override public void onClick(View v) { deep = false; start(); }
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
            crawl("192.168.10.1", 8082);
            if (deep) deepScan(hosts);
            out("\nFIN. Pulsa \"Copiar resultado\" o haz una foto y mándamela.");
        } catch (Exception e) {
            out("Error: " + e);
        } finally {
            running = false;
        }
    }

    // ---------- v10: escaneo profundo ----------
    private void deepScan(Set<String> knownHosts) throws Exception {
        // 1) DHCP de la wifi
        String prefix = "192.168.10.";
        try {
            android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            android.net.DhcpInfo d = wm.getDhcpInfo();
            out("\nDHCP: servidor " + ip(d.serverAddress) + "  puerta " + ip(d.gateway) + "  yo " + ip(d.ipAddress));
            String me = ip(d.ipAddress);
            prefix = me.substring(0, me.lastIndexOf('.') + 1);
            if (d.serverAddress != 0) knownHosts.add(ip(d.serverAddress));
        } catch (Exception e) { out("DHCP: no disponible"); }

        // 2) ¿quién hay en la red? (barrido rápido de puertos comunes + "rechazado" = vivo)
        out("Barriendo " + prefix + "1-254 …");
        final int[] quick = {80, 554, 8080, 8081, 3333, 8000, 6035, 7070, 8192, 443};
        final List<String> alive = Collections.synchronizedList(new ArrayList<String>());
        ExecutorService ex = Executors.newFixedThreadPool(48);
        for (int i = 1; i <= 254; i++) {
            final String host = prefix + i;
            ex.submit(new Runnable() {
                @Override public void run() {
                    for (int p : quick) {
                        int r = tcp(host, p, 350);
                        if (r == 1) { alive.add(host + " (puerto " + p + " ABIERTO)"); return; }
                        if (r == 0) { alive.add(host + " (responde, " + p + " cerrado)"); return; }
                    }
                }
            });
        }
        ex.shutdown();
        ex.awaitTermination(90, TimeUnit.SECONDS);
        out("Aparatos que responden: " + (alive.isEmpty() ? "ninguno por TCP" : alive.toString()));
        for (String a : alive) knownHosts.add(a.substring(0, a.indexOf(' ')));

        // 3) escaneo completo de puertos TCP del servidor DHCP / .1
        String target = knownHosts.iterator().next();
        for (String hh : knownHosts) if (hh.endsWith(".1")) { target = hh; break; }
        out("Escaneando los 65535 puertos TCP de " + target + " …");
        final String tgt = target;
        final List<Integer> open = Collections.synchronizedList(new ArrayList<Integer>());
        final AtomicInteger refused = new AtomicInteger(), timeouts = new AtomicInteger();
        ExecutorService ex2 = Executors.newFixedThreadPool(96);
        for (int p = 1; p <= 65535; p++) {
            final int port = p;
            ex2.submit(new Runnable() {
                @Override public void run() {
                    int r = tcp(tgt, port, 250);
                    if (r == 1) open.add(port); else if (r == 0) refused.incrementAndGet(); else timeouts.incrementAndGet();
                }
            });
        }
        ex2.shutdown();
        ex2.awaitTermination(10, TimeUnit.MINUTES);
        Collections.sort(open);
        out("TCP " + tgt + ": abiertos " + open + " · rechazados " + refused.get() + " · sin respuesta " + timeouts.get());
        int[] op = new int[open.size()];
        for (int i = 0; i < op.length; i++) op[i] = open.get(i);
        interrogate(tgt, op);

        // 4) sondas UDP (protocolos P2P típicos de cámaras chinas)
        out("Probando UDP…");
        byte[][] probes = {
                {(byte) 0xF1, 0x30, 0x00, 0x00},                 // PPPP / CS2 LAN search
                {(byte) 0xF1, 0x00, 0x00, 0x00},                 // PPPP hello
                "{\"cmd\":\"getinfo\"}".getBytes(StandardCharsets.US_ASCII),
                "hello".getBytes(StandardCharsets.US_ASCII)};
        int[] uports = {32108, 32100, 8600, 10000, 8000, 8080, 8081, 6666, 7777, 5555, 3333, 9999, 20000, 20001, 8888, 1900, 50000};
        String bcast = prefix + "255";
        DatagramSocket ds = new DatagramSocket();
        try { net.bindSocket(ds); } catch (Exception ignored) { }
        ds.setBroadcast(true);
        ds.setSoTimeout(400);
        for (int up : uports) {
            for (byte[] pr : probes) {
                for (String dst : new String[]{tgt, bcast}) {
                    try { ds.send(new DatagramPacket(pr, pr.length, InetAddress.getByName(dst), up)); } catch (Exception ignored) { }
                }
            }
        }
        long end = System.currentTimeMillis() + 4000;
        byte[] buf = new byte[1500];
        int got = 0;
        while (System.currentTimeMillis() < end) {
            try {
                DatagramPacket rp = new DatagramPacket(buf, buf.length);
                ds.receive(rp);
                got++;
                StringBuilder hx = new StringBuilder();
                for (int i = 0; i < Math.min(rp.getLength(), 48); i++) hx.append(String.format("%02x", buf[i] & 255));
                out("  ✓ UDP de " + rp.getAddress().getHostAddress() + ":" + rp.getPort() + " → " + hx
                        + "  \"" + printable(new String(buf, 0, Math.min(rp.getLength(), 80), StandardCharsets.ISO_8859_1)) + "\"");
            } catch (SocketTimeoutException ignored) {
            } catch (Exception e) { break; }
        }
        ds.close();
        if (got == 0) out("  UDP: sin respuestas");
    }

    // ---------- v12: recorrer la web de la cámara (puerto 8082) ----------
    private String httpGet(String host, int port, String path, int max) {
        Socket s = null;
        try {
            s = net.getSocketFactory().createSocket();
            s.connect(new InetSocketAddress(host, port), 1500);
            s.setSoTimeout(2500);
            s.getOutputStream().write(("GET " + path + " HTTP/1.0\r\nHost: " + host + "\r\nConnection: close\r\n\r\n")
                    .getBytes(StandardCharsets.ISO_8859_1));
            InputStream in = s.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096]; int r;
            while ((r = in.read(b)) > 0 && bo.size() < max) bo.write(b, 0, r);
            return new String(bo.toByteArray(), StandardCharsets.ISO_8859_1);
        } catch (Exception e) {
            return "";
        } finally { try { if (s != null) s.close(); } catch (Exception ignored) { } }
    }

    private void crawl(String host, int port) {
        out("\n### Recorriendo http://" + host + ":" + port);
        java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>();
        Set<String> seen = new LinkedHashSet<>();
        String[] guesses = {"/", "/../", "/%2e%2e/", "/mnt/", "/mnt/sdcard/", "/mnt/mmc/", "/mnt/SDCARD/", "/sdcard/", "/media/",
                "/DCIM/", "/Movie/", "/Normal/", "/tmp/", "/var/", "/etc/", "/customer/", "/config/", "/app/", "/bin/",
                "/home/", "/data/", "/usr/", "/root/", "/proc/", "/misc/", "/appconfigs/", "/vendor/"};
        for (String g : guesses) q.add(g);
        int files = 0;
        while (!q.isEmpty() && seen.size() < 200) {
            String path = q.poll();
            if (!seen.add(path)) continue;
            String r = httpGet(host, port, path, 60000);
            String fl = firstLine(r);
            if (!fl.contains(" 200")) { if (!fl.isEmpty() && !fl.contains("404")) out("  " + path + " → " + fl); continue; }
            String body = r.contains("\r\n\r\n") ? r.substring(r.indexOf("\r\n\r\n") + 4) : r;
            if (!body.contains("Index of")) {
                files++;
                if (files <= 40) out("  📄 " + path + "  (" + body.length() + " b) " + printable(body.length() > 100 ? body.substring(0, 100) : body));
                continue;
            }
            StringBuilder line = new StringBuilder("  📁 " + path + " :");
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("href=\"([^\"?#]+)\"").matcher(body);
            while (m.find()) {
                String href = m.group(1);
                if (href.startsWith("http") || href.equals("../") || href.equals("..")) continue;
                String child = href.startsWith("/") ? href : path + href;
                if (child.length() > 120) continue;
                String name = child.substring(child.lastIndexOf('/', child.length() - 2) + 1);
                line.append(' ').append(name);
                if (child.endsWith("/")) { if (!seen.contains(child) && child.split("/").length < 9) q.add(child); }
                else if (child.matches(".*\\.(ini|cfg|conf|json|xml|txt|sh|log)$")) q.add(child);
            }
            out(line.toString());
        }
        out("  (" + seen.size() + " rutas revisadas)");
    }

    // ---------- v11: preguntar a cada puerto qué protocolo habla ----------
    private void interrogate(String host, int[] ports) {
        for (int p : ports) {
            out("\n### " + host + ":" + p);
            if (tcp(host, p, 800) != 1) { out("  cerrado"); continue; }
            String banner = raw(host, p, null, 2000);
            out("  saludo al conectar: " + (banner.isEmpty() ? "(nada)" : show(banner)));
            String hr = raw(host, p, "GET / HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n", 2500);
            out("  GET / → " + (hr.isEmpty() ? "(nada)" : show(hr)));
            for (String path : new String[]{"/?action=stream", "/live", "/mjpeg", "/video", "/stream", "/snapshot", "/app/getproductinfo"}) {
                String r = raw(host, p, "GET " + path + " HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n", 1500);
                String fl = firstLine(r);
                if (!fl.isEmpty() && !fl.contains(" 404")) out("  GET " + path + " → " + show(r));
            }
            String rr = raw(host, p, "OPTIONS rtsp://" + host + ":" + p + "/ RTSP/1.0\r\nCSeq: 1\r\n\r\n", 1500);
            out("  RTSP OPTIONS → " + (rr.isEmpty() ? "(nada)" : show(rr)));
            if (rr.startsWith("RTSP/")) {
                for (String path : RTSP_PATHS) {
                    String d = raw(host, p, "DESCRIBE rtsp://" + host + ":" + p + path + " RTSP/1.0\r\nCSeq: 2\r\nAccept: application/sdp\r\n\r\n", 1500);
                    if (firstLine(d).contains(" 200")) out("    ✓ rtsp://" + host + ":" + p + path + "  " + mediaHint(d));
                }
            }
            String js = raw(host, p, "{\"msgid\":257,\"token\":0}", 1500);
            if (!js.isEmpty()) out("  JSON → " + show(js));
            if (p == 5037) {
                String adb = raw(host, p, "000chost:version", 1500);
                out("  ADB host:version → " + (adb.isEmpty() ? "(nada)" : show(adb)));
            }
        }
    }

    /** Envía (o no) y lee lo que conteste durante unos ms. */
    private String raw(String host, int port, String req, int waitMs) {
        Socket s = null;
        try {
            s = net.getSocketFactory().createSocket();
            s.connect(new InetSocketAddress(host, port), 1200);
            s.setSoTimeout(300);
            if (req != null) { s.getOutputStream().write(req.getBytes(StandardCharsets.ISO_8859_1)); s.getOutputStream().flush(); }
            InputStream in = s.getInputStream();
            byte[] buf = new byte[2048];
            int total = 0;
            long end = System.currentTimeMillis() + waitMs;
            while (total < buf.length && System.currentTimeMillis() < end) {
                try {
                    int r = in.read(buf, total, buf.length - total);
                    if (r < 0) break;
                    total += r;
                    if (total > 700) break;
                } catch (SocketTimeoutException ignored) { }
            }
            return new String(buf, 0, total, StandardCharsets.ISO_8859_1);
        } catch (Exception e) {
            return "";
        } finally { try { if (s != null) s.close(); } catch (Exception ignored) { } }
    }

    /** Texto legible + hex de los primeros bytes. */
    private static String show(String r) {
        StringBuilder hx = new StringBuilder();
        for (int i = 0; i < Math.min(r.length(), 24); i++) hx.append(String.format("%02x", (int) r.charAt(i) & 255));
        return printable(r) + "   [hex " + hx + "] (" + r.length() + " bytes)";
    }

    /** 1 = abierto, 0 = rechazado (el aparato existe), -1 = sin respuesta. */
    private int tcp(String host, int port, int timeout) {
        Socket s = null;
        try {
            s = net.getSocketFactory().createSocket();
            s.connect(new InetSocketAddress(host, port), timeout);
            return 1;
        } catch (ConnectException e) {
            String m = String.valueOf(e.getMessage());
            return m.contains("ECONNREFUSED") || m.contains("refused") ? 0 : -1;
        } catch (Exception e) {
            return -1;
        } finally { try { if (s != null) s.close(); } catch (Exception ignored) { } }
    }

    private static String ip(int v) {
        return (v & 255) + "." + ((v >> 8) & 255) + "." + ((v >> 16) & 255) + "." + ((v >> 24) & 255);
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
