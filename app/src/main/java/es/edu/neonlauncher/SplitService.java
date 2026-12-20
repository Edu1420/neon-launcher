package es.edu.neonlauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

/** Solo sirve para activar la pantalla dividida (velocímetro + navegador). No lee nada de la pantalla. */
public class SplitService extends AccessibilityService {
    private static SplitService inst;
    private final Handler h = new Handler(Looper.getMainLooper());
    private static long busyUntil = 0;

    static boolean enabled() { return inst != null; }

    @Override protected void onServiceConnected() { inst = this; }
    @Override public boolean onUnbind(Intent i) { inst = null; return super.onUnbind(i); }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }

    /** Paso 1: abre el velocímetro a pantalla completa avisando de que hay que dividir. */
    static void splitWith(String navPkg) {
        SplitService s = inst;
        if (s == null || System.currentTimeMillis() < busyUntil) return;   // evita pulsaciones dobles
        busyUntil = System.currentTimeMillis() + 8000;
        Intent sp = new Intent(s, SpeedoActivity.class);
        sp.putExtra("splitNav", navPkg);
        sp.putExtra("theme", SpeedoView.COCKPIT);   // a media pantalla, el Audi junto al CarPlay
        sp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        s.startActivity(sp);
    }

    /** Paso 2 (lo llama el velocímetro cuando ya está delante): ancla el velocímetro y abre el navegador al lado. */
    static void speedoReady(final String navPkg) {
        final SplitService s = inst;
        if (s == null) return;
        s.h.postDelayed(new Runnable() {
            @Override public void run() {
                s.performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN);
                s.h.postDelayed(new Runnable() {
                    @Override public void run() {
                        Intent nav = s.getPackageManager().getLaunchIntentForPackage(navPkg);
                        if (nav == null) return;
                        nav.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
                        s.startActivity(nav);
                        busyUntil = System.currentTimeMillis() + 1500;
                    }
                }, 1300);
            }
        }, 500);
    }
}
