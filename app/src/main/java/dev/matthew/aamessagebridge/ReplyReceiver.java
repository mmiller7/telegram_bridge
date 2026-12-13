package dev.matthew.aamessagebridge;

import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;

public class ReplyReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Bundle results = androidx.core.app.RemoteInput.getResultsFromIntent(intent);
        CharSequence text = results == null
                ? null : results.getCharSequence(BridgeNotifier.KEY_REPLY);
        String key = intent.getStringExtra(BridgeNotifier.EXTRA_KEY);
        if (text == null || text.length() == 0 || key == null) {
            if (key != null) {
                BridgeNotifier.cancel(context, key);
            }
            return;
        }

        BridgeStore.Target target = BridgeStore.get(key);
        if (target == null) {
            BridgeNotifier.postStatus(context, "Reply not sent",
                    "The Telegram notification is no longer active. Open Telegram to reply.");
            BridgeNotifier.cancel(context, key);
            return;
        }

        if (target.test) {
            BridgeNotifier.cancel(context, key);
            BridgeNotifier.postStatus(context, "Test reply received", text.toString());
            return;
        }

        if (target.intent == null || target.inputs == null) {
            BridgeNotifier.postStatus(context, "Reply not available",
                    "Telegram did not expose a reply action for this notification.");
            BridgeNotifier.cancel(context, key);
            return;
        }

        try {
            Bundle bundle = new Bundle();
            for (RemoteInput input : target.inputs) {
                bundle.putCharSequence(input.getResultKey(), text);
            }
            Intent fillIn = new Intent();
            RemoteInput.addResultsToIntent(target.inputs, fillIn, bundle);
            if (Build.VERSION.SDK_INT >= 28) {
                RemoteInput.setResultsSource(fillIn, RemoteInput.SOURCE_FREE_FORM_INPUT);
            }
            target.intent.send(context, 0, fillIn);
            BridgeNotifier.cancel(context, key);
            BridgeNotifier.postStatus(context, "Reply sent", "Sent through Telegram.");
        } catch (PendingIntent.CanceledException e) {
            BridgeNotifier.postStatus(context, "Reply not sent",
                    "Open Telegram to reply.");
        } catch (Exception e) {
            BridgeNotifier.postStatus(context, "Reply not sent",
                    "Open Telegram to reply.");
        }
    }
}
