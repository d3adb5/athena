package com.limelight.preferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.os.Looper;
import android.view.KeyEvent;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.EditProfileActivity;
import com.limelight.R;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.util.HashSet;

/** The level preview holds the microphone only while its row is on screen and the settings are in front. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class MicPreviewTest {
    private static void settle() {
        for (int i = 0; i < 5; i++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));
        }
    }

    private static StreamSettings.SettingsFragment fragment(FragmentActivity activity) {
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) {
            if (f instanceof StreamSettings.SettingsFragment) {
                return (StreamSettings.SettingsFragment) f;
            }
        }
        throw new AssertionError("no settings fragment");
    }

    @Test
    public void listensOnlyWhileItsRowShows() {
        Application app = ApplicationProvider.getApplicationContext();
        PreferenceManager.getDefaultSharedPreferences(app).edit().clear().commit();
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO);
        ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup();
        settle();
        StreamSettings.SettingsFragment fragment = fragment(controller.get());
        MicPreview preview = fragment.microphone.preview;
        assertFalse("the top of the settings: no microphone", preview.listening());

        fragment.scrollToPreference("microphone_preview");
        settle();
        assertTrue("its row on screen", preview.listening());

        controller.pause();
        assertFalse("settings behind another app", preview.listening());
        controller.resume();
        settle();
        assertTrue("back in front, the row still shown", preview.listening());

        controller.get().dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_R1));
        settle();
        assertFalse("another category", preview.listening());
        controller.pause().stop().destroy();
    }

    // A profile's editor is the same fragment over its own preferences (no SharedPreferences in its manager)
    @Test
    public void aProfilesEditorPreviewsToo() {
        Application app = ApplicationProvider.getApplicationContext();
        // The games set: without one saved, the editor's MultiSelectListPreference gets null and fails (as on master)
        PreferenceManager.getDefaultSharedPreferences(app).edit().clear()
                .putStringSet("local_fallback_games", new HashSet<>()).commit();
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO);
        ActivityController<EditProfileActivity> controller =
                Robolectric.buildActivity(EditProfileActivity.class).setup();
        settle();
        StreamSettings.SettingsFragment fragment = fragment(controller.get());
        assertFalse("the top of the profile: no microphone", fragment.microphone.preview.listening());

        fragment.scrollToPreference("microphone_preview");
        settle();
        assertTrue("its row on screen", fragment.microphone.preview.listening());
        controller.pause().stop().destroy();
        assertFalse(fragment.microphone.preview.listening());
    }

    @Test
    public void withoutThePermissionItSaysSoAndNeverListens() {
        Application app = ApplicationProvider.getApplicationContext();
        PreferenceManager.getDefaultSharedPreferences(app).edit().clear().commit();
        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO);
        ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup();
        settle();
        StreamSettings.SettingsFragment fragment = fragment(controller.get());

        fragment.scrollToPreference("microphone_preview");
        settle();
        assertFalse(fragment.microphone.preview.listening());
        String summary = String.valueOf(fragment.findPreference("microphone_preview").getSummary());
        assertEquals(app.getString(R.string.microphone_preview_permission_required), summary.split("\n")[0]);
        controller.pause().stop().destroy();
    }
}
