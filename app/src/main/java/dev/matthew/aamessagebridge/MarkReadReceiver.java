package dev.matthew.aamessagebridge;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Android Auto triggers the notification's mark-as-read action when the user taps the
 * message on the car screen. Relay it to Telegram's own mark-as-read action when one is
 * available, then remove the bridge copy.
 */
public class MarkReadReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String key = intent.getStringExtra(BridgeNotifier.EXTRA_KEY);
        if (key == null) {
            return;
        }
        BridgeStore.Target target = BridgeStore.get(key);
        if (target != null && target.readIntent != null) {
            try {
                target.readIntent.send();
            } catch (PendingIntent.CanceledException ignored) {
                // Telegram's notification is gone; just drop the bridge copy.
            } catch (Exception ignored) {
                // Same.
            }
        }
        BridgeNotifier.cancel(context, key);
    }
}
