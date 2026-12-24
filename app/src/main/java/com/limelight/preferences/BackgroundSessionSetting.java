package com.limelight.preferences;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.TwoStatePreference;

import com.limelight.utils.NotificationAsk;

/**
 * Settings > Keep the stream in the background: turning it on asks for notifications (its way back, Disconnect).
 * "Let Wi-Fi rest while paused" is dimmed while nothing ever pauses: no background session, or the pause Off.
 */
final class BackgroundSessionSetting {
    private BackgroundSessionSetting() {}

    static void setUp(PreferenceFragmentCompat fragment) {
        Preference background = fragment.findPreference(PreferenceConfiguration.BACKGROUND_SESSION_PREF_STRING);
        ListPreference pause = fragment.findPreference(PreferenceConfiguration.BACKGROUND_PAUSE_PREF_STRING);
        Preference rest = fragment.findPreference(PreferenceConfiguration.REST_WIFI_WHILE_PAUSED_PREF_STRING);
        if (background != null) {
            background.setOnPreferenceChangeListener((p, value) -> {
                if (Boolean.TRUE.equals(value)) {
                    NotificationAsk.ask(fragment.requireActivity());
                }
                if (rest != null && pause != null) {
                    rest.setEnabled(pauses(Boolean.TRUE.equals(value), pause.getValue()));
                }
                return true;
            });
        }
        if (rest != null && pause != null && background instanceof TwoStatePreference) {
            rest.setEnabled(pauses(((TwoStatePreference) background).isChecked(), pause.getValue()));
            pause.setOnPreferenceChangeListener((p, value) -> {
                rest.setEnabled(pauses(((TwoStatePreference) background).isChecked(), (String) value));
                return true;
            });
        }
    }

    static boolean pauses(boolean backgroundSession, String pause) {
        return backgroundSession && PreferenceConfiguration.backgroundPause(pause) > 0;
    }
}
