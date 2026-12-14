package com.limelight.preferences;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.os.Looper;

import androidx.fragment.app.Fragment;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.time.Duration;

/** The level preview holds the microphone only while its row is on screen and the settings are in front. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class MicPreviewTest {
    private static void settle() {
        for (int i = 0; i < 5; i++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));
        }
    }

    @Test
    public void listensOnlyWhileItsRowShows() {
        Application app = ApplicationProvider.getApplicationContext();
        PreferenceManager.getDefaultSharedPreferences(app).edit().clear().commit();
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO);
        ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup();
        settle();
        StreamSettings.SettingsFragment fragment = null;
        for (Fragment f : controller.get().getSupportFragmentManager().getFragments()) {
            if (f instanceof StreamSettings.SettingsFragment) {
                fragment = (StreamSettings.SettingsFragment) f;
            }
        }
        MicPreview preview = fragment.micPreview;
        assertFalse("the top of the settings: no microphone", preview.listening());

        fragment.scrollToPreference("microphone_preview");
        settle();
        assertTrue("its row on screen", preview.listening());

        controller.pause();
        assertFalse("settings behind another app", preview.listening());
        controller.resume();
        settle();
        assertTrue("back in front, the row still shown", preview.listening());

        fragment.getListView().scrollToPosition(0);
        settle();
        assertFalse("scrolled away", preview.listening());
        controller.pause().stop().destroy();
    }
}
