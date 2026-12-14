package com.limelight.golden;

import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;

import androidx.fragment.app.Fragment;
import androidx.preference.ListPreference;
import androidx.preference.MultiSelectListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.BuildConfig;
import com.limelight.preferences.StreamSettings;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.util.Arrays;

/** The settings screen as built: every preference's key, title, summary, state and choices. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class SettingsGoldenTest {
    private static void dump(Preference p, String indent, StringBuilder out) {
        out.append(indent).append(p.getClass().getSimpleName()).append(' ').append(p.getKey())
                .append(" title=").append(p.getTitle()).append(" summary=").append(p.getSummary())
                .append(p.isVisible() ? "" : " hidden").append(p.isEnabled() ? "" : " disabled")
                .append(p.isSelectable() ? "" : " unselectable");
        if (p instanceof ListPreference) {
            ListPreference list = (ListPreference) p;
            out.append(" value=").append(list.getValue()).append(" entries=")
                    .append(Arrays.toString(list.getEntries())).append(" values=")
                    .append(Arrays.toString(list.getEntryValues()));
        } else if (p instanceof MultiSelectListPreference) {
            MultiSelectListPreference list = (MultiSelectListPreference) p;
            out.append(" values=").append(list.getValues()).append(" entries=")
                    .append(Arrays.toString(list.getEntries()));
        }
        out.append('\n');
        if (p instanceof PreferenceGroup) {
            PreferenceGroup group = (PreferenceGroup) p;
            for (int i = 0; i < group.getPreferenceCount(); i++) {
                dump(group.getPreference(i), indent + "  ", out);
            }
        }
    }

    @Test
    public void theScreen() throws Exception {
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext()).edit().clear()
                .commit();
        ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup();
        shadowOf(Looper.getMainLooper()).idle();
        PreferenceFragmentCompat fragment = null;
        for (Fragment f : controller.get().getSupportFragmentManager().getFragments()) {
            if (f instanceof PreferenceFragmentCompat) {
                fragment = (PreferenceFragmentCompat) f;
            }
        }
        StringBuilder out = new StringBuilder();
        dump(fragment.getPreferenceScreen(), "", out);
        controller.pause().stop().destroy();
        Golden.check("settings", out.toString().replace(BuildConfig.VERSION_NAME, "<version>"));
    }
}
