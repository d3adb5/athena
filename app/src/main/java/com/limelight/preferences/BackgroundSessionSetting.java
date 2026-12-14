package com.limelight.preferences;

import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import com.limelight.utils.NotificationAsk;

/** Settings > Keep the stream in the background: turning it on asks for notifications (its way back, Disconnect). */
final class BackgroundSessionSetting {
    private BackgroundSessionSetting() {}

    static void setUp(PreferenceFragmentCompat fragment) {
        Preference background = fragment.findPreference(PreferenceConfiguration.BACKGROUND_SESSION_PREF_STRING);
        if (background != null) {
            background.setOnPreferenceChangeListener((p, value) -> {
                if (Boolean.TRUE.equals(value)) {
                    NotificationAsk.ask(fragment.requireActivity());
                }
                return true;
            });
        }
    }
}
