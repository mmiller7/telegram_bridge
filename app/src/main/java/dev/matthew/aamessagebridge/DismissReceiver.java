package dev.matthew.aamessagebridge;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Triggered when the user dismisses the car copy. Relays Telegram's own delete intent and
 * removes Telegram's notification, then drops the bridge copy.
 */
public class DismissReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String key = intent.getStringExtra(BridgeNotifier.EXTRA_KEY);
        if (key == null) {
            return;
        }
        BridgeStore.Target target = BridgeStore.get(key);
        if (target != null && CarState.isConnected(context)) {
            if (target.deleteIntent != null) {
                try {
                    target.deleteIntent.send();
                } catch (PendingIntent.CanceledException ignored) {
                    // Telegram already dismissed it.
                } catch (Exception ignored) {
                }
            }
            if (target.notificationKey != null) {
                BridgeListener.cancelTelegramNotification(target.notificationKey);
            }
        }
        BridgeNotifier.cancel(context, key);
    }
}
