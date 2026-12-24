package com.limelight.preferences;

import static org.junit.Assert.assertEquals;

import android.content.Context;
import android.widget.LinearLayout;
import android.widget.SeekBar;

import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.R;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class SeekBarPreferenceTest {
    @Test
    public void theDialogStartsAtWhatIsSavedNow() {
        Context activity = Robolectric.buildActivity(StreamSettings.class).setup().get();
        PreferenceManager manager = new PreferenceManager(activity);
        PreferenceScreen screen = manager.inflateFromResource(activity, R.xml.preferences, null);
        SeekBarPreference bitrate = screen.findPreference("seekbar_bitrate_kbps");
        bitrate.showDialog();
        bitrate.getDialog().dismiss();

        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext()).edit()
                .putInt("seekbar_bitrate_kbps", 42000).commit();
        bitrate.showDialog();
        assertEquals(42000 - 500, bar(bitrate).getProgress());
        bitrate.getDialog().dismiss();
    }

    private static SeekBar bar(SeekBarPreference preference) {
        LinearLayout layout = (LinearLayout) ((android.widget.FrameLayout) preference.getDialog()
                .findViewById(androidx.appcompat.R.id.custom)).getChildAt(0);
        for (int i = 0; i < layout.getChildCount(); i++) {
            if (layout.getChildAt(i) instanceof SeekBar) {
                return (SeekBar) layout.getChildAt(i);
            }
        }
        throw new AssertionError("no bar");
    }
}
