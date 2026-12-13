package dev.matthew.aamessagebridge;

import android.app.PendingIntent;
import android.app.RemoteInput;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

final class BridgeStore {
    static final class Target {
        final PendingIntent intent;
        final RemoteInput[] inputs;
        final PendingIntent readIntent;
        final PendingIntent deleteIntent;
        final String notificationKey;
        final String title;
        final boolean test;

        Target(PendingIntent intent, RemoteInput[] inputs, PendingIntent readIntent,
               PendingIntent deleteIntent, String notificationKey, String title,
               boolean test) {
            this.intent = intent;
            this.inputs = inputs;
            this.readIntent = readIntent;
            this.deleteIntent = deleteIntent;
            this.notificationKey = notificationKey;
            this.title = title;
            this.test = test;
        }
    }

    // Reply/mark-read targets are kept per conversation. They deliberately survive the
    // cancellation of the car copy so a reply to a still-visible car notification can still
    // reach Telegram after Telegram has updated or removed its own notification.
    private static final Map<String, Target> targets = new ConcurrentHashMap<>();

    // Which conversation mirrors are currently posted (for the cleanup alarm / disconnect).
    private static final Set<String> activeMirrors = ConcurrentHashMap.newKeySet();

    // Telegram notification key -> stable conversation key, and which notification is newest
    // for a conversation (so an old removal event cannot cancel the newer mirror).
    private static final Map<String, String> mirrorKeysByNotification = new ConcurrentHashMap<>();
    private static final Map<String, String> latestNotificationByMirror = new ConcurrentHashMap<>();

    private BridgeStore() {
    }

    static void put(String key, Target target) {
        targets.put(key, target);
    }

    static Target get(String key) {
        return targets.get(key);
    }

    static void remove(String key) {
        targets.remove(key);
    }

    static void addMirror(String key) {
        activeMirrors.add(key);
    }

    static void removeMirror(String key) {
        activeMirrors.remove(key);
    }

    static void mapNotification(String notificationKey, String mirrorKey) {
        if (notificationKey == null || mirrorKey == null) {
            return;
        }
        mirrorKeysByNotification.put(notificationKey, mirrorKey);
        latestNotificationByMirror.put(mirrorKey, notificationKey);
    }

    static String mirrorKeyForNotification(String notificationKey) {
        return notificationKey == null ? null : mirrorKeysByNotification.get(notificationKey);
    }

    static boolean isLatestNotification(String mirrorKey, String notificationKey) {
        return notificationKey != null
                && notificationKey.equals(latestNotificationByMirror.get(mirrorKey));
    }

    static void unmapNotification(String notificationKey) {
        if (notificationKey == null) {
            return;
        }
        String mirrorKey = mirrorKeysByNotification.remove(notificationKey);
        if (mirrorKey != null
                && notificationKey.equals(latestNotificationByMirror.get(mirrorKey))) {
            latestNotificationByMirror.remove(mirrorKey);
        }
    }

    static boolean isEmpty() {
        return activeMirrors.isEmpty();
    }

    static void clear() {
        targets.clear();
        activeMirrors.clear();
        mirrorKeysByNotification.clear();
        latestNotificationByMirror.clear();
    }
}
