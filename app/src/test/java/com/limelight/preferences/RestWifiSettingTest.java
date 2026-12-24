package com.limelight.preferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.os.Looper;

import androidx.fragment.app.Fragment;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;
import androidx.preference.TwoStatePreference;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.R;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.HashSet;

/** "Let Wi-Fi rest while paused": under the pause setting, on by default, dimmed while nothing ever pauses. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class RestWifiSettingTest {
    private final Application app = ApplicationProvider.getApplicationContext();

    private PreferenceFragmentCompat open() {
        StreamSettings activity = Robolectric.buildActivity(StreamSettings.class).setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        for (Fragment fragment : activity.getSupportFragmentManager().getFragments()) {
            if (fragment instanceof PreferenceFragmentCompat) {
                return (PreferenceFragmentCompat) fragment;
            }
        }
        throw new AssertionError("no settings fragment");
    }

    @Test
    public void followsThePauseSettingAndTheBackgroundSession() {
        PreferenceManager.getDefaultSharedPreferences(app).edit().clear()
                .putStringSet("local_fallback_games", new HashSet<>()).commit();
        PreferenceFragmentCompat fragment = open();
        TwoStatePreference rest = fragment.findPreference("checkbox_rest_wifi_while_paused");
        ListPreference pause = fragment.findPreference("list_background_pause");
        TwoStatePreference background = fragment.findPreference("checkbox_background_session");

        assertEquals(app.getString(R.string.title_checkbox_rest_wifi_while_paused), rest.getTitle());
        assertEquals(pause.getParent(), rest.getParent());
        assertEquals(pause.getOrder() + 1, rest.getOrder());
        assertTrue(rest.isChecked());
        assertTrue(rest.isEnabled());

        change(pause, "0");
        assertFalse(rest.isEnabled());
        change(pause, "60");
        assertTrue(rest.isEnabled());
        change(background, false);
        assertFalse(rest.isEnabled());
        change(background, true);
        assertTrue(rest.isEnabled());
    }

    @Test
    public void opensDimmedWithThePauseOff() {
        PreferenceManager.getDefaultSharedPreferences(app).edit().clear().putString("list_background_pause", "0")
                .putStringSet("local_fallback_games", new HashSet<>()).commit();
        assertFalse(open().findPreference("checkbox_rest_wifi_while_paused").isEnabled());
    }

    private static void change(Preference preference, Object value) {
        assertTrue(preference.callChangeListener(value));
        if (preference instanceof ListPreference) {
            ((ListPreference) preference).setValue((String) value);
        } else {
            ((TwoStatePreference) preference).setChecked((Boolean) value);
        }
    }
}
