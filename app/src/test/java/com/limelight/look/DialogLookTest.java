package com.limelight.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.app.Application;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Looper;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.R;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class DialogLookTest {
    private final Application app = ApplicationProvider.getApplicationContext();
    private android.app.Activity activity;

    @Before
    public void open() {
        FakeTools.install(app);
        activity = Robolectric.buildActivity(android.app.Activity.class).get();
        activity.setTheme(R.style.AppTheme);
    }

    private AlertDialog dialog() {
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Title").setItems(new String[]{"A", "B"}, null)
                .setNegativeButton("Cancel", null).show();
        shadowOf(Looper.getMainLooper()).idle();
        return dialog;
    }

    @Test
    public void untouchedWhileNothingIsFollowedOrChanged() {
        AlertDialog dialog = dialog();
        Drawable background = dialog.getWindow().getDecorView().getBackground();
        int colour = dialog.getButton(AlertDialog.BUTTON_NEGATIVE).getCurrentTextColor();
        DialogLook.paint(dialog);
        assertSame(background, dialog.getWindow().getDecorView().getBackground());
        assertEquals(colour, dialog.getButton(AlertDialog.BUTTON_NEGATIVE).getCurrentTextColor());
    }

    @Test
    public void paintedInALookOfItsOwn() {
        PreferenceManager.getDefaultSharedPreferences(app).edit().putString("look_accent", "#80CBC4")
                .putString("look_text", "#E3F1F2").commit();
        shadowOf(Looper.getMainLooper()).idle();
        AlertDialog dialog = dialog();
        Drawable background = dialog.getWindow().getDecorView().getBackground();
        DialogLook.paint(dialog);
        assertNotEquals(background, dialog.getWindow().getDecorView().getBackground());
        assertTrue(dialog.getWindow().getDecorView().getBackground() instanceof InsetDrawable);
        assertEquals(0xFF80CBC4, dialog.getButton(AlertDialog.BUTTON_NEGATIVE).getCurrentTextColor());
        shadowOf(Looper.getMainLooper()).idle();
        for (int i = 0; i < dialog.getListView().getChildCount(); i++) {
            assertEquals(0xFFE3F1F2, ((TextView) dialog.getListView().getChildAt(i)).getCurrentTextColor());
        }
    }
}
