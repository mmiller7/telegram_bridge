package dev.matthew.aamessagebridge;

import android.app.UiModeManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Reads the Android Auto connection state from the same content provider that
 * androidx.car.app.connection.CarConnection uses, without pulling in car-app.
 */
final class CarState {
    private static final String TAG = "CarState";
    private static final Uri URI = Uri.parse("content://androidx.car.app.connection");
    private static final String COLUMN = "CarConnectionState";
    private static final String ACTION = "androidx.car.app.connection.action.CAR_CONNECTION_UPDATED";

    interface Listener {
        void onCarStateChanged(boolean connected);
    }

    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private static boolean started;

    private CarState() {
    }

    static synchronized void start(Context context) {
        if (started) {
            return;
        }
        started = true;
        Context app = context.getApplicationContext();
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                refresh(c);
            }
        };
        IntentFilter filter = new IntentFilter(ACTION);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not register car connection receiver", e);
        }
    }

    static void addListener(Listener listener) {
        listeners.addIfAbsent(listener);
    }

    static void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    static int queryRaw(Context context) {
        try (Cursor cursor = context.getContentResolver().query(
                URI, new String[]{COLUMN}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                return cursor.getInt(0);
            }
        } catch (Exception e) {
            // Android Auto not installed, or the provider is unavailable.
        }
        return -1;
    }

    static boolean isCarMode(Context context) {
        try {
            UiModeManager manager =
                    (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
            return manager != null
                    && manager.getCurrentModeType() == Configuration.UI_MODE_TYPE_CAR;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean isConnected(Context context) {
        int raw = queryRaw(context);
        if (raw == 1 || raw == 2) {
            return true;
        }
        if (raw == 0) {
            return false;
        }
        // Provider unavailable: fall back to the platform car-mode flag.
        return isCarMode(context);
    }

    private static void refresh(Context context) {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            boolean connected = isConnected(app);
            if (!connected) {
                BridgeNotifier.cancelAll(app);
            } else {
                BridgeListener.refreshIfPossible(app);
            }
            for (Listener listener : listeners) {
                listener.onCarStateChanged(connected);
            }
        }, "car-state").start();
    }
}
