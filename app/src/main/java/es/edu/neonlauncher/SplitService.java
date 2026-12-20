package es.edu.neonlauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

/** Solo sirve para activar la pantalla dividida (navegador + velocímetro). No lee nada de la pantalla. */
public class SplitService extends AccessibilityService {
    private static SplitService inst;
    private final Handler h = new Handler(Looper.getMainLooper());
    private String waitingFor;   // app de navegación que esperamos ver en primer plano
    private boolean splitting;

    static boolean enabled() { return inst != null; }

    @Override protected void onServiceConnected() { inst = this; }
    @Override public boolean onUnbind(Intent i) { inst = null; return super.onUnbind(i); }
    @Override public void onInterrupt() { }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (waitingFor == null || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkg = e.getPackageName();
        if (pkg != null && pkg.toString().startsWith(waitingFor)) {
            waitingFor = null;
            h.removeCallbacks(timeout);
            h.postDelayed(new Runnable() { @Override public void run() { dock(); } }, 700);
        }
    }

    /** Si el navegador tarda mucho en abrir, se divide igualmente. */
    private final Runnable timeout = new Runnable() {
        @Override public void run() { if (waitingFor != null) { waitingFor = null; dock(); } }
    };

    private void dock() {
        if (splitting) return;
        splitting = true;
        performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN);
        h.postDelayed(new Runnable() {
            @Override public void run() {
                Intent sp = new Intent(SplitService.this, SpeedoActivity.class);
                sp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
                startActivity(sp);
                splitting = false;
            }
        }, 1500);
    }

    /** Abre la app de navegación, espera a que esté delante, la ancla a un lado y pone el velocímetro en el otro. */
    static void splitWith(String navPkg) {
        SplitService s = inst;
        if (s == null) return;
        Intent nav = s.getPackageManager().getLaunchIntentForPackage(navPkg);
        if (nav == null) return;
        nav.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        s.waitingFor = navPkg.startsWith("com.zjinnova.zlink") ? "com.zjinnova.zlink" : navPkg;
        s.splitting = false;
        s.h.removeCallbacks(s.timeout);
        s.h.postDelayed(s.timeout, 7000);
        s.startActivity(nav);
    }
}
