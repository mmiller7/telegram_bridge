package dev.matthew.aamessagebridge;

import android.app.Application;

public class BridgeApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        BridgeNotifier.ensureChannels(this);
        CarState.start(this);
    }
}
