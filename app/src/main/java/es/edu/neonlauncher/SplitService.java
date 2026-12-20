package es.edu.neonlauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

/** Solo sirve para activar la pantalla dividida (navegador + velocímetro). No lee nada de la pantalla. */
public class SplitService extends AccessibilityService {
    private static SplitService inst;

    static boolean enabled() { return inst != null; }

    @Override protected void onServiceConnected() { inst = this; }
    @Override public boolean onUnbind(Intent i) { inst = null; return super.onUnbind(i); }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }

    /** Abre la app de navegación, la ancla a un lado y pone el velocímetro en el otro. */
    static void splitWith(String navPkg) {
        final SplitService s = inst;
        if (s == null) return;
        final Handler h = new Handler(Looper.getMainLooper());
        Intent nav = s.getPackageManager().getLaunchIntentForPackage(navPkg);
        if (nav == null) return;
        nav.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        s.startActivity(nav);
        h.postDelayed(new Runnable() {
            @Override public void run() { s.performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN); }
        }, 1200);
        h.postDelayed(new Runnable() {
            @Override public void run() {
                Intent sp = new Intent(s, SpeedoActivity.class);
                sp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
                s.startActivity(sp);
            }
        }, 2600);
    }
}
