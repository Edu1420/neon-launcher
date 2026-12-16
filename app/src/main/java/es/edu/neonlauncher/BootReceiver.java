package es.edu.neonlauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Al arrancar la radio (o despertar del "sueño" de ACC), abre Neon. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!KeepService.enabled(c)) return;
        KeepService.start(c);
        KeepService.bringFront(c, 3000);
    }
}
