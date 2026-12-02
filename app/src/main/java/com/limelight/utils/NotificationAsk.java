package com.limelight.utils;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.preference.PreferenceManager;

// Android 13+ hides the background stream's notification (way back, Disconnect) without POST_NOTIFICATIONS.
// A stream asks once ever, so a denial isn't asked again; turning the setting on asks too (Android stops after two).
public final class NotificationAsk {
    private static final String ASKED = "asked_post_notifications";
    private static final int REQUEST = 4711;

    private NotificationAsk() {
    }

    public static boolean granted(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    public static void askOnce(Activity activity) {
        if (granted(activity) || PreferenceManager.getDefaultSharedPreferences(activity).getBoolean(ASKED, false)) {
            return;
        }
        ask(activity);
    }

    public static void ask(Activity activity) {
        if (granted(activity)) {
            return;
        }
        PreferenceManager.getDefaultSharedPreferences(activity).edit().putBoolean(ASKED, true).apply();
        activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST);
    }
}
