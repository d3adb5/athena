package com.limelight.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DialogTest {
    private int dismissed;
    private AlertDialog dialog;

    @Before
    public void setUp() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Dialog.displayDialog(activity, "title", "message", () -> dismissed++);
        idle();
        dialog = (AlertDialog) ShadowDialog.getLatestDialog();
    }

    private static void idle() {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private void send(int action, int key) {
        long now = SystemClock.uptimeMillis();
        dialog.dispatchKeyEvent(new KeyEvent(now, now, action, key, 0));
        idle();
    }

    @Test
    public void bAnswersAsOk() {
        send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_B);
        send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_B);
        assertFalse(dialog.isShowing());
        assertEquals(1, dismissed);
    }

    @Test
    public void backAnswersAsOk() {
        send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK);
        send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK);
        assertFalse(dialog.isShowing());
        assertEquals(1, dismissed);
    }

    @Test
    public void aBPressedBeforeTheDialogDoesNot() {
        send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_B);
        assertTrue(dialog.isShowing());
        assertEquals(0, dismissed);
    }
}
