package dev.matthew.aamessagebridge;

import android.app.Notification;
import android.app.RemoteInput;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.Person;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BridgeListener extends NotificationListenerService {
    private static final String TAG = "BridgeListener";
    private static final String[] TELEGRAM_PACKAGES = {
            "org.telegram.messenger",
            "org.telegram.messenger.beta",
            "org.telegram.messenger.web"
    };

    private static volatile BridgeListener instance;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        CarState.start(this);
        worker.execute(this::refreshActive);
    }

    @Override
    public void onDestroy() {
        if (instance == this) {
            instance = null;
        }
        worker.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        worker.execute(this::refreshActive);
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) {
            return;
        }
        worker.execute(() -> handle(sbn));
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) {
            return;
        }
        String packageName = sbn.getPackageName();
        String notificationKey = sbn.getKey();
        worker.execute(() -> {
            if (!isTelegram(packageName)) {
                return;
            }
            String mirrorKey = BridgeStore.mirrorKeyForNotification(notificationKey);
            // An old removal event must not cancel a newer notification for the same chat.
            if (mirrorKey != null
                    && BridgeStore.isLatestNotification(mirrorKey, notificationKey)) {
                BridgeNotifier.cancel(BridgeListener.this, mirrorKey);
            }
            BridgeStore.unmapNotification(notificationKey);
        });
    }

    /** Removes Telegram's notification from the phone when the car copy is dismissed. */
    static void cancelTelegramNotification(String notificationKey) {
        BridgeListener listener = instance;
        if (listener == null || notificationKey == null) {
            return;
        }
        try {
            listener.cancelNotification(notificationKey);
        } catch (Exception e) {
            Log.w(TAG, "cancelNotification failed", e);
        }
    }

    static void refreshIfPossible(Context context) {
        BridgeListener listener = instance;
        if (listener != null) {
            listener.worker.execute(listener::refreshActive);
            return;
        }
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                NotificationListenerService.requestRebind(
                        new ComponentName(context, BridgeListener.class));
            } catch (Exception e) {
                Log.w(TAG, "requestRebind failed", e);
            }
        }
    }

    private void refreshActive() {
        if (!CarState.isConnected(this)) {
            BridgeNotifier.cancelAll(this);
            return;
        }
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active == null) {
                return;
            }
            // Rebuild from scratch so mirrors for notifications that disappeared while the
            // service was dead do not linger.
            BridgeNotifier.cancelAll(this);
            for (StatusBarNotification sbn : active) {
                handle(sbn);
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not read active notifications", e);
        }
    }

    private void handle(StatusBarNotification sbn) {
        if (!isTelegram(sbn.getPackageName())) {
            return;
        }
        Notification notification = sbn.getNotification();
        if (notification == null) {
            return;
        }
        // A group summary is a container, not a message alert.
        if ((notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) {
            return;
        }
        // Ongoing/foreground notifications are not alert notifications.
        if ((notification.flags & Notification.FLAG_ONGOING_EVENT) != 0) {
            return;
        }
        if ((notification.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0) {
            return;
        }
        // Calls are not messages and their actions are not reply actions.
        if (Notification.CATEGORY_CALL.equals(notification.category)) {
            return;
        }

        if (!CarState.isConnected(this)) {
            BridgeNotifier.cancel(this, sbn.getKey());
            return;
        }

        List<BridgeNotifier.Msg> messages = new ArrayList<>();
        String title = null;
        boolean group = false;

        NotificationCompat.MessagingStyle style =
                NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification);
        if (style != null) {
            CharSequence conversationTitle = style.getConversationTitle();
            if (conversationTitle != null) {
                title = conversationTitle.toString();
            }
            group = style.isGroupConversation();
            List<NotificationCompat.MessagingStyle.Message> list = style.getMessages();
            if (list != null) {
                int start = Math.max(0, list.size() - 6);
                for (int i = start; i < list.size(); i++) {
                    NotificationCompat.MessagingStyle.Message message = list.get(i);
                    CharSequence text = message.getText();
                    Person person = message.getPerson();
                    String sender = person != null && person.getName() != null
                            ? person.getName().toString() : null;
                    long when = message.getTimestamp() > 0
                            ? message.getTimestamp() : notification.when;
                    if (when <= 0) {
                        when = System.currentTimeMillis();
                    }
                    messages.add(new BridgeNotifier.Msg(
                            text == null ? "[Media]" : text.toString(),
                            when,
                            sender));
                }
            }
        }

        if (messages.isEmpty()) {
            CharSequence big = notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
            CharSequence text = big != null ? big
                    : notification.extras.getCharSequence(Notification.EXTRA_TEXT);
            CharSequence notifTitle =
                    notification.extras.getCharSequence(Notification.EXTRA_TITLE);
            long when = notification.when > 0
                    ? notification.when : System.currentTimeMillis();
            messages.add(new BridgeNotifier.Msg(
                    text == null ? "New message" : text.toString(),
                    when,
                    notifTitle == null ? null : notifTitle.toString()));
            if (title == null && notifTitle != null) {
                title = notifTitle.toString();
            }
        }

        if (title == null) {
            BridgeNotifier.Msg last = messages.get(messages.size() - 1);
            title = last.sender != null && !last.sender.isEmpty()
                    ? last.sender : "Telegram";
        }

        String key = stableKey(sbn.getPackageName(), title, sbn.getKey());
        BridgeStore.mapNotification(sbn.getKey(), key);

        Notification.Action reply = findReply(notification);
        Notification.Action markRead = findMarkRead(notification);
        if (reply != null || markRead != null) {
            BridgeStore.put(key, new BridgeStore.Target(
                    reply != null ? reply.actionIntent : null,
                    reply != null ? reply.getRemoteInputs() : null,
                    markRead != null ? markRead.actionIntent : null,
                    notification.deleteIntent,
                    sbn.getKey(),
                    title, false));
        } else {
            BridgeStore.remove(key);
        }

        BridgeNotifier.postMirror(this, key, title, group, messages,
                largeIcon(this, notification));
    }

    private static String stableKey(String packageName, String title, String fallback) {
        if (title == null || title.isEmpty() || "Telegram".equals(title)) {
            return fallback;
        }
        return "conv:" + packageName + ":" + title;
    }

    private static Notification.Action findReply(Notification notification) {
        if (notification.actions == null) {
            return null;
        }
        for (Notification.Action action : notification.actions) {
            RemoteInput[] inputs = action.getRemoteInputs();
            if (inputs != null && inputs.length > 0 && action.actionIntent != null) {
                return action;
            }
        }
        return null;
    }

    private static Notification.Action findMarkRead(Notification notification) {
        if (notification.actions == null) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= 28) {
            for (Notification.Action action : notification.actions) {
                if (action.getSemanticAction()
                        == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ) {
                    return action;
                }
            }
        }
        // Fallback for pre-28 platforms, where semantic actions are not exposed.
        for (Notification.Action action : notification.actions) {
            RemoteInput[] inputs = action.getRemoteInputs();
            if (action.actionIntent != null
                    && (inputs == null || inputs.length == 0)
                    && action.title != null
                    && action.title.toString().toLowerCase(Locale.ROOT).contains("read")) {
                return action;
            }
        }
        return null;
    }

    private static Bitmap largeIcon(Context context, Notification notification) {
        try {
            Icon icon = notification.getLargeIcon();
            if (icon != null) {
                Drawable drawable = icon.loadDrawable(context);
                if (drawable != null) {
                    return drawableToBitmap(drawable);
                }
            }
        } catch (Exception ignored) {
        }
        try {
            Object large = notification.extras.get(Notification.EXTRA_LARGE_ICON);
            if (large instanceof Bitmap) {
                return (Bitmap) large;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static Bitmap drawableToBitmap(Drawable drawable) {
        if (drawable instanceof BitmapDrawable) {
            return ((BitmapDrawable) drawable).getBitmap();
        }
        int width = Math.max(1, drawable.getIntrinsicWidth());
        int height = Math.max(1, drawable.getIntrinsicHeight());
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, width, height);
        drawable.draw(canvas);
        return bitmap;
    }

    private static boolean isTelegram(String packageName) {
        if (packageName == null) {
            return false;
        }
        for (String telegram : TELEGRAM_PACKAGES) {
            if (telegram.equals(packageName)) {
                return true;
            }
        }
        return false;
    }
}
