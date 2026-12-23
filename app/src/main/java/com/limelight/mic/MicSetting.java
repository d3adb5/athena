package com.limelight.mic;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.limelight.LimeLog;
import com.limelight.binding.audio.MicrophoneCaptureManager;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.profiles.ProfilesManager;
import com.limelight.profiles.SettingsProfile;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import local.retroid.client.ShortcutActionsService;
import local.retroid.client.Tools;

/**
 * The microphone settings as streams see them (the active profile over the settings) and changing them from outside
 * the settings. Every change reaches the listeners (a running stream) and Retroid Tools. Main thread only.
 */
public final class MicSetting {
    public interface Listener {
        void onMicrophoneSetting(boolean on);
    }

    public interface Change<T> {
        T run();
    }

    /** The capture's settings (device, echo, noise, boost...) changed: a running capture applies them. */
    public interface CaptureListener {
        void onCaptureSettings();
    }

    // Read when capture starts; a stream restarts its capture when one changes.
    public static final Set<String> CAPTURE_KEYS = new HashSet<>(Arrays.asList(
            PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING, PreferenceConfiguration.MIC_USB_BOOST_PREF_STRING,
            PreferenceConfiguration.MIC_BITRATE_PREF_STRING, PreferenceConfiguration.MIC_ECHO_CANCEL_PREF_STRING,
            PreferenceConfiguration.MIC_NOISE_SUPPRESS_PREF_STRING, PreferenceConfiguration.MIC_AUTO_GAIN_PREF_STRING,
            PreferenceConfiguration.MIC_DF_ATTEN_LIMIT_PREF_STRING,
            PreferenceConfiguration.MIC_DF_POST_FILTER_PREF_STRING, PreferenceConfiguration.MIC_DF_MIN_DB_PREF_STRING,
            PreferenceConfiguration.MIC_DF_MAX_ERB_DB_PREF_STRING, PreferenceConfiguration.MIC_DF_MAX_DF_DB_PREF_STRING,
            // Read by the stream as it goes to the background or the screen goes off: live too
            PreferenceConfiguration.BACKGROUND_PAUSE_PREF_STRING,
            PreferenceConfiguration.REST_WIFI_WHILE_PAUSED_PREF_STRING,
            PreferenceConfiguration.SUSPEND_AT_SCREEN_OFF_PREF_STRING,
            PreferenceConfiguration.BACKGROUND_SESSION_PREF_STRING));

    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<CaptureListener> captureListeners = new CopyOnWriteArrayList<>();
    // A change Retroid Tools made itself (RUN): its answer says the state, so no CHANGED broadcast.
    private static boolean fromTools;

    private MicSetting() {}

    public static boolean isOn(Context context) {
        return ProfilesManager.getInstance().getOverlayingSharedPreferences(context)
                .getBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, false);
    }

    public static boolean hasPermission(Context context) {
        return MicrophoneCaptureManager.hasRecordAudioPermission(context);
    }

    /** Sets it ({@code wanted} null: the other state); the state now, or null if refused (no permission). */
    public static Boolean set(Context context, Boolean wanted) {
        boolean now = isOn(context);
        Boolean on = MicToggle.decide(now, wanted, hasPermission(context));
        if (on == null || on == now) {
            return on == null ? null : now;
        }
        if (!put(context, PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, on)) {
            changed(context); // else the preference listener does it
        }
        return on;
    }

    /** A capture setting's value as streams see it; {@code fallback} if unset. */
    public static String string(Context context, String key, String fallback) {
        return ProfilesManager.getInstance().getOverlayingSharedPreferences(context).getString(key, fallback);
    }

    public static boolean bool(Context context, String key, boolean fallback) {
        return ProfilesManager.getInstance().getOverlayingSharedPreferences(context).getBoolean(key, fallback);
    }

    public static int integer(Context context, String key, int fallback) {
        return ProfilesManager.getInstance().getOverlayingSharedPreferences(context).getInt(key, fallback);
    }

    /** Sets a capture setting (a String or Integer); streams apply it at once. */
    public static void setCapture(Context context, String key, Object value) {
        if (!put(context, key, value)) {
            captureChanged(context); // else the preference listener does it
        }
    }

    /** Runs a change Retroid Tools asked for (RUN): no CHANGED broadcast, its answer says the state. */
    public static <T> T forTools(Change<T> change) {
        boolean was = fromTools;
        fromTools = true;
        try {
            return change.run();
        } finally {
            fromTools = was;
        }
    }

    // Writes the settings and an active profile that sets the key (it overrides them); whether the settings changed.
    private static boolean put(Context context, String key, Object value) {
        ProfilesManager profiles = ProfilesManager.getInstance();
        SettingsProfile active = profiles.getActive();
        if (active != null && active.getOptions() != null && active.getOptions().containsKey(key)) {
            Map<String, Object> options = new HashMap<>(active.getOptions());
            options.put(key, value);
            active.setOptions(options);
            profiles.update(active);
        }
        SharedPreferences base = PreferenceManager.getDefaultSharedPreferences(context);
        Object old = base.getAll().get(key);
        if (value.equals(old)) {
            return false;
        }
        SharedPreferences.Editor editor = base.edit();
        if (value instanceof Boolean) {
            editor.putBoolean(key, (Boolean) value);
        } else if (value instanceof Integer) {
            editor.putInt(key, (Integer) value);
        } else {
            editor.putString(key, value.toString());
        }
        editor.apply(); // on the main thread its listeners run before apply() returns
        return true;
    }

    /** After any change: the stream applies it, Retroid Tools hears it. */
    public static void changed(Context context) {
        boolean on = isOn(context);
        LimeLog.info("Microphone setting: " + (on ? "on" : "off"));
        for (Listener listener : listeners) {
            listener.onMicrophoneSetting(on);
        }
        Intent intent = new Intent(MicToggle.BROADCAST).setPackage(Tools.PACKAGE).putExtra(MicToggle.EXTRA_ON, on);
        context.getApplicationContext().sendBroadcast(intent);
        if (!fromTools) {
            tellTools(context);
        }
    }

    /** After a capture setting changed: a running capture applies it, Retroid Tools hears of it. */
    public static void captureChanged(Context context) {
        for (CaptureListener listener : captureListeners) {
            listener.onCaptureSettings();
        }
        if (!fromTools) {
            tellTools(context);
        }
    }

    /** Retroid Tools' page showing Athena's actions lists them again (a stream started or ended, a setting changed). */
    public static void tellTools(Context context) {
        ShortcutActionsService.notifyChanged(context.getApplicationContext());
    }

    public static void addCaptureListener(CaptureListener listener) {
        captureListeners.addIfAbsent(listener);
    }

    public static void removeCaptureListener(CaptureListener listener) {
        captureListeners.remove(listener);
    }

    public static void addListener(Listener listener) {
        listeners.addIfAbsent(listener);
    }

    public static void removeListener(Listener listener) {
        listeners.remove(listener);
    }
}
