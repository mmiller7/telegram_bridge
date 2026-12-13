package dev.matthew.aamessagebridge;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class CleanupReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                if (!CarState.isConnected(app)) {
                    BridgeNotifier.cancelAll(app);
                } else if (Prefs.mirrorsActive(app)) {
                    BridgeNotifier.scheduleCleanup(app);
                }
            } finally {
                pending.finish();
            }
        }, "cleanup").start();
    }
}
