package dev.matthew.aamessagebridge;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.Person;
import androidx.core.app.RemoteInput;

import java.util.ArrayList;
import java.util.List;

final class BridgeNotifier {
    private static final String TAG = "BridgeNotifier";
    // v2: v0.1's channel was silent, and Android Auto ignored those notifications.
    static final String CHANNEL_MESSAGES = "bridge_messages_v2";
    static final String CHANNEL_MESSAGES_OLD = "bridge_messages";
    static final String CHANNEL_STATUS = "bridge_status";
    static final String KEY_REPLY = "bridge_reply";
    static final String EXTRA_KEY = "bridge_key";
    static final String ACTION_REPLY = "dev.matthew.aamessagebridge.REPLY";
    static final String ACTION_MARK_READ = "dev.matthew.aamessagebridge.MARK_READ";
    static final String ACTION_DISMISS = "dev.matthew.aamessagebridge.DISMISS";
    static final String ACTION_CLEANUP = "dev.matthew.aamessagebridge.CLEANUP";

    private static final int STATUS_ID = 0x7fffffff;
    private static final int CLEANUP_REQUEST = 4242;
    private static final long CLEANUP_INTERVAL_MS = 10 * 60 * 1000L;

    static final class Msg {
        final String text;
        final long when;
        final String sender;

        Msg(String text, long when, String sender) {
            this.text = text;
            this.when = when;
            this.sender = sender;
        }
    }

    private BridgeNotifier() {
    }

    static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }

        // Remove the v0.1 silent channel if present; channels are immutable once created.
        if (manager.getNotificationChannel(CHANNEL_MESSAGES_OLD) != null) {
            manager.deleteNotificationChannel(CHANNEL_MESSAGES_OLD);
        }

        NotificationChannel messages = new NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.channel_messages),
                NotificationManager.IMPORTANCE_HIGH);
        messages.setDescription("Copies of Telegram notifications while Android Auto is connected");
        // Android Auto ignores notifications that are not real alerts, so this channel
        // must sound. It does mean a second chime while driving.
        messages.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), null);
        messages.enableVibration(true);
        messages.setShowBadge(true);
        messages.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        manager.createNotificationChannel(messages);

        NotificationChannel status = new NotificationChannel(
                CHANNEL_STATUS,
                context.getString(R.string.channel_status),
                NotificationManager.IMPORTANCE_LOW);
        status.setDescription("Bridge status and errors");
        manager.createNotificationChannel(status);
    }

    static int idForKey(String key) {
        int id = key.hashCode() & 0x7fffffff;
        return id == 0 ? 1 : id;
    }

    static void postMirror(Context context, String key, String title, boolean group,
                           List<Msg> messages, Bitmap largeIcon) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        ensureChannels(context);

        Person self = new Person.Builder().setName("Me").setKey("self").build();
        NotificationCompat.MessagingStyle style =
                new NotificationCompat.MessagingStyle(self);
        style.setGroupConversation(group);
        if (group && title != null) {
            style.setConversationTitle(title);
        }

        int start = Math.max(0, messages.size() - 6);
        for (int i = start; i < messages.size(); i++) {
            Msg message = messages.get(i);
            String sender = message.sender == null || message.sender.isEmpty()
                    ? "Telegram" : message.sender;
            Person person = new Person.Builder()
                    .setName(sender)
                    .setKey("person:" + sender)
                    .build();
            style.addMessage(new NotificationCompat.MessagingStyle.Message(
                    message.text, message.when, person));
        }

        // Match the notification shape used by working AA notification forwarders: only a
        // MessagingStyle, small icon, large icon, and the two invisible actions. Do not set a
        // content title/text/category or a fixed "when"; AA's messaging bridge parses the style
        // and uses the system post time for the "during this drive" check.
        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(context, CHANNEL_MESSAGES)
                        .setSmallIcon(R.drawable.ic_stat_message)
                        .setStyle(style);
        Bitmap icon = largeIcon != null ? largeIcon : defaultLargeIcon(context);
        if (icon != null) {
            builder.setLargeIcon(icon);
        }

        // Always attach a reply action, even for the test notification or a notification that
        // Telegram did not make reply-able. Android Auto requires the action to display the
        // messaging notification at all; the forwarders use a dummy action for the same reason.
        Intent replyIntent = new Intent(context, ReplyReceiver.class)
                .setAction(ACTION_REPLY)
                .putExtra(EXTRA_KEY, key);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 31) {
            flags |= PendingIntent.FLAG_MUTABLE;
        }
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context, idForKey(key), replyIntent, flags);

        RemoteInput input = new RemoteInput.Builder(KEY_REPLY)
                .setLabel("Reply")
                .build();
        NotificationCompat.Action action = new NotificationCompat.Action.Builder(
                R.drawable.ic_reply, "Reply", pendingIntent)
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                .setShowsUserInterface(false)
                .addRemoteInput(input)
                .setAllowGeneratedReplies(true)
                .build();
        // Android Auto inserts its own reply UI from the semantic action. Keeping the
        // action invisible matches the notification shape AA's messaging bridge expects.
        builder.addInvisibleAction(action);

        // Android Auto requires a mark-as-read action on every messaging notification.
        Intent readIntent = new Intent(context, MarkReadReceiver.class)
                .setAction(ACTION_MARK_READ)
                .putExtra(EXTRA_KEY, key);
        int readFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 31) {
            readFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent readPendingIntent = PendingIntent.getBroadcast(
                context, idForKey("read:" + key), readIntent, readFlags);
        NotificationCompat.Action markReadAction = new NotificationCompat.Action.Builder(
                R.drawable.ic_stat_message, "Mark as read", readPendingIntent)
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
                .setShowsUserInterface(false)
                .build();
        builder.addInvisibleAction(markReadAction);

        // Dismissing the car copy relays Telegram's own delete intent (and removes its
        // notification), so the phone and head unit clear together.
        Intent dismissIntent = new Intent(context, DismissReceiver.class)
                .setAction(ACTION_DISMISS)
                .putExtra(EXTRA_KEY, key);
        int dismissFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 31) {
            dismissFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        builder.setDeleteIntent(PendingIntent.getBroadcast(
                context, idForKey("dismiss:" + key), dismissIntent, dismissFlags));

        try {
            NotificationManagerCompat.from(context).notify(idForKey(key), builder.build());
        } catch (SecurityException e) {
            Log.w(TAG, "Notification permission missing", e);
            return;
        }
        BridgeStore.addMirror(key);
        Prefs.setMirrorsActive(context, true);
        scheduleCleanup(context);
    }

    private static Bitmap defaultLargeIcon(Context context) {
        try {
            Drawable drawable = context.getDrawable(R.drawable.ic_launcher);
            if (drawable == null) {
                return null;
            }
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
        } catch (Exception e) {
            return null;
        }
    }

    static void postTest(Context context) {
        String key = "test:" + System.currentTimeMillis();
        BridgeStore.put(key, new BridgeStore.Target(
                null, null, null, null, null, "Telegram AA Bridge", true));
        ArrayList<Msg> messages = new ArrayList<>();
        messages.add(new Msg(
                "This is a test message. Reply from the car to check the bridge.",
                System.currentTimeMillis(), "Telegram AA Bridge"));
        postMirror(context, key, "Telegram AA Bridge", false, messages, null);
    }

    static void postStatus(Context context, String title, String text) {
        ensureChannels(context);
        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(context, CHANNEL_STATUS)
                        .setSmallIcon(R.drawable.ic_stat_message)
                        .setContentTitle(title)
                        .setContentText(text)
                        .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                        .setAutoCancel(true)
                        .setTimeoutAfter(6000)
                        .setPriority(NotificationCompat.PRIORITY_LOW);
        try {
            NotificationManagerCompat.from(context).notify(STATUS_ID, builder.build());
        } catch (SecurityException e) {
            Log.w(TAG, "Notification permission missing", e);
        }
    }

    static void cancel(Context context, String key) {
        if (key == null) {
            return;
        }
        NotificationManagerCompat.from(context).cancel(idForKey(key));
        // Keep the reply/mark-read target: the car copy can still be on screen, and Telegram's
        // PendingIntent remains usable even if Telegram has already replaced its notification.
        BridgeStore.removeMirror(key);
        if (BridgeStore.isEmpty()) {
            Prefs.setMirrorsActive(context, false);
            cancelCleanup(context);
        }
    }

    /** Cancels every notification this app posted. Telegram's own notifications are untouched. */
    static void cancelAll(Context context) {
        NotificationManagerCompat.from(context).cancelAll();
        BridgeStore.clear();
        Prefs.setMirrorsActive(context, false);
        cancelCleanup(context);
    }

    static void scheduleCleanup(Context context) {
        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        try {
            alarmManager.set(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + CLEANUP_INTERVAL_MS,
                    cleanupPendingIntent(context));
        } catch (Exception e) {
            Log.w(TAG, "Could not schedule cleanup", e);
        }
    }

    static void cancelCleanup(Context context) {
        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        alarmManager.cancel(cleanupPendingIntent(context));
    }

    private static PendingIntent cleanupPendingIntent(Context context) {
        Intent intent = new Intent(context, CleanupReceiver.class).setAction(ACTION_CLEANUP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 31) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(context, CLEANUP_REQUEST, intent, flags);
    }
}
