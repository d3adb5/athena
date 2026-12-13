package com.limelight.mic;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.limelight.LimeLog;
import com.limelight.binding.audio.MicrophoneCaptureManager;
import com.limelight.profiles.ProfilesManager;
import com.limelight.profiles.SettingsProfile;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The microphone setting as streams see it (the active profile over the settings) and changing it from outside the
 * settings. Every change reaches {@link Listener}s (a running stream) and Retroid Tools. Main thread only.
 */
public final class MicSetting {
    public interface Listener {
        void onMicrophoneSetting(boolean on);
    }

    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    private MicSetting() {}

    public static boolean isOn(Context context) {
        return ProfilesManager.getInstance().getOverlayingSharedPreferences(context).getBoolean(MicToggle.PREF, false);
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
        // A profile that sets it overrides the settings: change it there too.
        ProfilesManager profiles = ProfilesManager.getInstance();
        SettingsProfile active = profiles.getActive();
        if (active != null && active.getOptions() != null && active.getOptions().containsKey(MicToggle.PREF)) {
            Map<String, Object> options = new HashMap<>(active.getOptions());
            options.put(MicToggle.PREF, on);
            active.setOptions(options);
            profiles.update(active);
        }
        SharedPreferences base = PreferenceManager.getDefaultSharedPreferences(context);
        boolean baseChanged = base.getBoolean(MicToggle.PREF, false) != on;
        base.edit().putBoolean(MicToggle.PREF, on).apply();
        if (!baseChanged) {
            changed(context); // else the preference listener does it
        }
        return on;
    }

    /** After any change: the stream applies it, Retroid Tools hears it. */
    public static void changed(Context context) {
        boolean on = isOn(context);
        LimeLog.info("Microphone setting: " + (on ? "on" : "off"));
        for (Listener listener : listeners) {
            listener.onMicrophoneSetting(on);
        }
        Intent intent = new Intent(MicToggle.BROADCAST).setPackage(MicToggle.TOOLS_PACKAGE)
                .putExtra(MicToggle.KEY_ON, on);
        context.getApplicationContext().sendBroadcast(intent);
    }

    public static void addListener(Listener listener) {
        listeners.addIfAbsent(listener);
    }

    public static void removeListener(Listener listener) {
        listeners.remove(listener);
    }
}
