package es.edu.neonlauncher;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.UUID;

/**
 * Control de la centralita de LEDs "ZYCL-FWD" (app Vehicleambientlight).
 * Protocolo (capturado del iPhone): texto ASCII "[06RRGGBB]" para el color; "[0A01]" al conectar.
 */
@SuppressLint("MissingPermission")
final class LedController {
    interface Listener { void onLedState(boolean connected); }

    private static LedController inst;
    static synchronized LedController get(Context c) {
        if (inst == null) inst = new LedController(c.getApplicationContext());
        return inst;
    }

    private static UUID u16(int v) {
        return UUID.fromString(String.format(Locale.US, "0000%04x-0000-1000-8000-00805f9b34fb", v));
    }
    private static final UUID CCCD = u16(0x2902);

    private final Context ctx;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic writeC, notifyC;
    private boolean connected = false, scanning = false, busy = false, started = false;
    private final ArrayDeque<Runnable> ops = new ArrayDeque<>();
    private Integer pending = null;
    private int lastSent = -1;
    private Listener listener;

    private LedController(Context c) {
        ctx = c;
        prefs = Notifier.prefs(c);
    }

    void setListener(Listener l) { listener = l; if (l != null) l.onLedState(connected); }
    boolean isConnected() { return connected; }

    /** Arranca la conexión (si no estaba ya). */
    void start() {
        if (started) return;
        started = true;
        connectOrScan();
        h.post(pump);
    }

    /** Pide un color (se envía como mucho cada 70 ms, siempre el último). */
    /** Al pulsar un botón: siempre se manda aunque sea el mismo color. */
    void setColorForce(int rgb) { lastSent = -1; setColor(rgb); }

    /** El controlador solo acepta colores "puros" como los que manda su app: el canal más bajo a 0 y el más alto a FF. */
    static int saturate(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        if (r == g && g == b) return r < 40 ? 0 : 0xFFFFFF; // negro o blanco
        int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
        if (mx - mn < 1) return rgb & 0xFFFFFF;
        r = (r - mn) * 255 / (mx - mn); g = (g - mn) * 255 / (mx - mn); b = (b - mn) * 255 / (mx - mn);
        return (r << 16) | (g << 8) | b;
    }

    void setColor(int rgb) {
        rgb = saturate(rgb);
        pending = rgb & 0xFFFFFF;
        if (!started) start();
    }

    void off() { setColorForce(0x000000); }

    // ---------------- conexión ----------------
    private BluetoothAdapter adapter() {
        BluetoothManager m = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        return m == null ? null : m.getAdapter();
    }

    private void connectOrScan() {
        BluetoothAdapter a = adapter();
        if (a == null || !a.isEnabled()) { retryLater(10000); return; }
        String mac = prefs.getString("ledMac", null);
        if (mac != null) {
            try {
                connect(a.getRemoteDevice(mac));
                // si en 8 s no conecta, escanear por si cambió
                h.postDelayed(new Runnable() { @Override public void run() { if (!connected) scan(); } }, 8000);
                return;
            } catch (Exception ignored) { }
        }
        scan();
    }

    private final ScanCallback scanCb = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult r) {
            String name = r.getDevice().getName();
            if (name == null && r.getScanRecord() != null) name = r.getScanRecord().getDeviceName();
            if (name != null && name.toUpperCase(Locale.US).startsWith("ZYCL")) {
                stopScan();
                prefs.edit().putString("ledMac", r.getDevice().getAddress()).apply();
                connect(r.getDevice());
            }
        }
    };

    private void scan() {
        if (scanning || connected) return;
        BluetoothAdapter a = adapter();
        if (a == null || !a.isEnabled()) { retryLater(10000); return; }
        BluetoothLeScanner s = a.getBluetoothLeScanner();
        if (s == null) { retryLater(10000); return; }
        try {
            s.startScan(scanCb);
            scanning = true;
            h.postDelayed(new Runnable() {
                @Override public void run() {
                    if (scanning) { stopScan(); if (!connected) retryLater(15000); }
                }
            }, 12000);
        } catch (Exception e) { retryLater(15000); }
    }

    private void stopScan() {
        if (!scanning) return;
        scanning = false;
        try {
            BluetoothAdapter a = adapter();
            if (a != null && a.getBluetoothLeScanner() != null) a.getBluetoothLeScanner().stopScan(scanCb);
        } catch (Exception ignored) { }
    }

    private void retryLater(long ms) {
        h.postDelayed(new Runnable() { @Override public void run() { if (!connected && gatt == null) connectOrScan(); } }, ms);
    }

    private void connect(BluetoothDevice d) {
        if (gatt != null) return;
        try {
            if (Build.VERSION.SDK_INT >= 23) gatt = d.connectGatt(ctx, false, cb, BluetoothDevice.TRANSPORT_LE);
            else gatt = d.connectGatt(ctx, false, cb);
        } catch (Exception e) { gatt = null; retryLater(10000); }
    }

    private void setConnected(final boolean c) {
        connected = c;
        h.post(new Runnable() { @Override public void run() { if (listener != null) listener.onLedState(c); } });
    }

    private final BluetoothGattCallback cb = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(final BluetoothGatt g, int status, int newState) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                h.postDelayed(new Runnable() { @Override public void run() { g.discoverServices(); } }, 300);
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                try { g.close(); } catch (Exception ignored) { }
                h.post(new Runnable() {
                    @Override public void run() {
                        gatt = null; writeC = null; notifyC = null; busy = false; ops.clear(); lastSent = -1;
                        setConnected(false);
                        retryLater(4000);
                    }
                });
            }
        }

        @Override public void onServicesDiscovered(final BluetoothGatt g, int status) {
            h.post(new Runnable() { @Override public void run() { setup(g); } });
        }

        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            h.post(next);
        }

        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            h.post(next);
        }
    };

    private void setup(BluetoothGatt g) {
        BluetoothGattCharacteristic byHandle = null, otherFfe0 = null, other = null;
        for (BluetoothGattService s : g.getServices()) {
            for (BluetoothGattCharacteristic c : s.getCharacteristics()) {
                int p = c.getProperties();
                boolean canWrite = (p & (BluetoothGattCharacteristic.PROPERTY_WRITE
                        | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0;
                if (c.getUuid().equals(u16(0xFFE1))) notifyC = c;
                if (!canWrite) continue;
                if (c.getInstanceId() == 11) byHandle = c;               // la app escribe en el handle 11
                else if (s.getUuid().equals(u16(0xFFE0)) && !c.getUuid().equals(u16(0xFFE1))) otherFfe0 = c;
                else if (other == null && !s.getUuid().equals(u16(0xFEE7))) other = c;
            }
        }
        writeC = byHandle != null ? byHandle : (otherFfe0 != null ? otherFfe0 : (notifyC != null ? notifyC : other));
        if (writeC == null) { try { g.disconnect(); } catch (Exception ignored) { } return; }
        setConnected(true);
        // notificaciones en FFE1, como hace la app
        if (notifyC != null && (notifyC.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
            final BluetoothGattCharacteristic nc = notifyC;
            enqueue(new Runnable() {
                @Override public void run() {
                    gatt.setCharacteristicNotification(nc, true);
                    BluetoothGattDescriptor d = nc.getDescriptor(CCCD);
                    if (d == null) { busy = false; h.post(next); return; }
                    d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                    if (!gatt.writeDescriptor(d)) { busy = false; h.post(next); }
                }
            });
        }
        sendText("[0A01]");
        lastSent = -1;
    }

    // ---------------- cola de escrituras ----------------
    private void enqueue(Runnable r) { ops.add(r); if (!busy) next.run(); }

    private final Runnable next = new Runnable() {
        @Override public void run() {
            busy = false;
            Runnable r = ops.poll();
            if (r == null || gatt == null) return;
            busy = true;
            r.run();
            // por si la pila Bluetooth no avisa, desbloquear a los 400 ms
            h.removeCallbacks(watchdog);
            h.postDelayed(watchdog, 400);
        }
    };

    private final Runnable watchdog = new Runnable() {
        @Override public void run() { if (busy) next.run(); }
    };

    private void sendText(final String s) {
        enqueue(new Runnable() {
            @Override public void run() {
                if (gatt == null || writeC == null) { busy = false; return; }
                writeC.setValue(s.getBytes(StandardCharsets.US_ASCII));
                writeC.setWriteType((writeC.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                        ? BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                        : BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                if (!gatt.writeCharacteristic(writeC)) { busy = false; h.post(next); }
            }
        });
    }

    private final Runnable pump = new Runnable() {
        @Override public void run() {
            if (connected && pending != null && !busy && ops.isEmpty()) {
                int c = pending;
                pending = null;
                if (c != lastSent) {
                    lastSent = c;
                    String cmd = String.format(Locale.US, "[06%02X%02X%02X]", (c >> 16) & 255, (c >> 8) & 255, c & 255);
                    sendText(cmd);
                    sendText(cmd); // segunda vez por si la primera se pierde
                }
            }
            h.postDelayed(this, 70);
        }
    };

    /** Color llamativo dominante de una carátula (para el modo automático). */
    static int dominantColor(android.graphics.Bitmap b) {
        try {
            android.graphics.Bitmap s = android.graphics.Bitmap.createScaledBitmap(b, 24, 24, true);
            float[] w = new float[12];
            float[][] acc = new float[12][3];
            float[] hsv = new float[3];
            for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
                int c = s.getPixel(x, y);
                android.graphics.Color.colorToHSV(c, hsv);
                if (hsv[1] < 0.25f || hsv[2] < 0.2f) continue;
                float wt = hsv[1] * hsv[2];
                int bin = ((int) (hsv[0] / 30f)) % 12;
                w[bin] += wt;
                acc[bin][0] += ((c >> 16) & 255) * wt;
                acc[bin][1] += ((c >> 8) & 255) * wt;
                acc[bin][2] += (c & 255) * wt;
            }
            int best = 0;
            for (int i = 1; i < 12; i++) if (w[i] > w[best]) best = i;
            if (w[best] <= 0f) return 0xFF2D95;
            int r = (int) (acc[best][0] / w[best]), g = (int) (acc[best][1] / w[best]), bl = (int) (acc[best][2] / w[best]);
            android.graphics.Color.RGBToHSV(r, g, bl, hsv);
            hsv[1] = Math.max(hsv[1], 0.85f);
            hsv[2] = 1f;
            return android.graphics.Color.HSVToColor(hsv) & 0xFFFFFF;
        } catch (Exception e) {
            return 0xFF2D95;
        }
    }
}
