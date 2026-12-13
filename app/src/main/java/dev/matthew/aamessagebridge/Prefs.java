package dev.matthew.aamessagebridge;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    private static final String FILE = "bridge";
    private static final String MIRRORS_ACTIVE = "mirrors_active";

    private Prefs() {
    }

    private static SharedPreferences get(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean mirrorsActive(Context context) {
        return get(context).getBoolean(MIRRORS_ACTIVE, false);
    }

    static void setMirrorsActive(Context context, boolean active) {
        get(context).edit().putBoolean(MIRRORS_ACTIVE, active).commit();
    }
}
