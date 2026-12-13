package dev.matthew.aamessagebridge;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.NotificationManagerCompat;

public class MainActivity extends Activity {
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 10);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!CarState.isConnected(this) && Prefs.mirrorsActive(this)) {
            BridgeNotifier.cancelAll(this);
        }
        updateStatus();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        updateStatus();
    }

    private ViewGroup buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(24);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextSize(24);
        title.setTextColor(Color.BLACK);
        root.addView(title);

        TextView description = new TextView(this);
        description.setText("While Android Auto is connected, every notification Telegram "
                + "posts is copied here and shown in the car. Reply from the car; the reply "
                + "is sent through Telegram's own notification action. When Android Auto "
                + "disconnects, all copies are removed from the phone.");
        description.setTextSize(15);
        description.setPadding(0, dp(12), 0, dp(12));
        root.addView(description);

        status = new TextView(this);
        status.setTextSize(15);
        status.setPadding(0, dp(8), 0, dp(16));
        root.addView(status);

        Button access = new Button(this);
        access.setText("Notification access settings");
        access.setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        root.addView(access);

        Button allow = new Button(this);
        allow.setText("Allow notifications");
        allow.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 10);
            } else {
                Toast.makeText(this, "Notifications are allowed on this Android version.",
                        Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(allow);

        Button refresh = new Button(this);
        refresh.setText("Refresh status / re-read notifications");
        refresh.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 24) {
                NotificationListenerService.requestRebind(
                        new ComponentName(this, BridgeListener.class));
            }
            updateStatus();
            Toast.makeText(this, "Refreshed", Toast.LENGTH_SHORT).show();
        });
        root.addView(refresh);

        Button test = new Button(this);
        test.setText("Send test notification");
        test.setOnClickListener(v -> {
            if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
                Toast.makeText(this, "Allow notifications first", Toast.LENGTH_SHORT).show();
                return;
            }
            BridgeNotifier.postTest(this);
            Toast.makeText(this, "Test notification posted", Toast.LENGTH_SHORT).show();
        });
        root.addView(test);

        Button clear = new Button(this);
        clear.setText("Clear car copies now");
        clear.setOnClickListener(v -> {
            BridgeNotifier.cancelAll(this);
            updateStatus();
            Toast.makeText(this, "Car copies cleared", Toast.LENGTH_SHORT).show();
        });
        root.addView(clear);

        Button channel = new Button(this);
        channel.setText("Car channel settings");
        channel.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 26) {
                startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                        .putExtra(Settings.EXTRA_CHANNEL_ID, BridgeNotifier.CHANNEL_MESSAGES));
            }
        });
        root.addView(channel);

        Button aaSettings = new Button(this);
        aaSettings.setText("Android Auto notification settings");
        aaSettings.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE,
                                "com.google.android.projection.gearhead"));
            } catch (Exception e) {
                Toast.makeText(this, "Android Auto settings not available",
                        Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(aaSettings);

        TextView note = new TextView(this);
        note.setText("Setup: enable notification access for BOTH this app and Android Auto "
                + "(the status above must say granted for both), allow notifications, then "
                + "enable Android Auto developer mode and 'Unknown sources'. On Samsung, also "
                + "check Modes and Routines -> Driving mode does not suppress notifications, "
                + "and keep the 'Car message copies' channel at high importance with sound.");
        note.setTextSize(13);
        note.setPadding(0, dp(20), 0, 0);
        root.addView(note);

        return scroll;
    }

    private void updateStatus() {
        if (status == null) {
            return;
        }
        boolean access = NotificationManagerCompat.getEnabledListenerPackages(this)
                .contains(getPackageName());
        boolean notifications;
        if (Build.VERSION.SDK_INT >= 33) {
            notifications = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        } else {
            notifications = NotificationManagerCompat.from(this).areNotificationsEnabled();
        }
        boolean connected = CarState.isConnected(this);
        int raw = CarState.queryRaw(this);

        String channelStatus = "n/a";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            NotificationChannel channel = manager == null ? null
                    : manager.getNotificationChannel(BridgeNotifier.CHANNEL_MESSAGES);
            if (channel == null) {
                channelStatus = "missing";
            } else {
                channelStatus = "importance=" + channel.getImportance()
                        + ", sound=" + (channel.getSound() != null ? "yes" : "NO")
                        + ", blocked=" + (channel.getImportance() == NotificationManager.IMPORTANCE_NONE);
            }
        }

        boolean aaAccess = NotificationManagerCompat.getEnabledListenerPackages(this)
                .contains("com.google.android.projection.gearhead");
        int activeCopies = 0;
        try {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                for (StatusBarNotification sbn : manager.getActiveNotifications()) {
                    if (getPackageName().equals(sbn.getPackageName())) {
                        activeCopies++;
                    }
                }
            }
        } catch (Exception ignored) {
        }

        status.setText(
                "Notification access: " + (access ? "granted" : "NOT granted") + "\n"
                        + "Android Auto notification access: "
                        + (aaAccess ? "granted" : "NOT GRANTED") + "\n"
                        + "Notifications: " + (notifications ? "allowed" : "NOT allowed") + "\n"
                        + "Android Auto: " + (connected ? "connected" : "not connected")
                        + "  (state=" + raw + ", carMode=" + CarState.isCarMode(this) + ")\n"
                        + "Car channel: " + channelStatus + "\n"
                        + "Active bridge notifications: " + activeCopies);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
