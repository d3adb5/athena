package com.limelight.menu;

import static org.junit.Assert.assertEquals;

import android.view.KeyEvent;

import org.junit.Test;

public class MenuKeysTest {
    @Test
    public void aPressesBGoesBackAndTheOtherButtonsDoNothing() {
        assertEquals(MenuKeys.PRESS, MenuKeys.of(KeyEvent.KEYCODE_BUTTON_A, false));
        assertEquals(MenuKeys.BACK, MenuKeys.of(KeyEvent.KEYCODE_BUTTON_B, false));
        assertEquals(MenuKeys.BACK, MenuKeys.of(KeyEvent.KEYCODE_BACK, true));
        for (int key : new int[]{KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1,
                KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT}) {
            assertEquals(MenuKeys.NOTHING, MenuKeys.of(key, false));
        }
        assertEquals(MenuKeys.NOTHING, MenuKeys.of(KeyEvent.KEYCODE_MENU, true));
        assertEquals(MenuKeys.SYSTEM, MenuKeys.of(KeyEvent.KEYCODE_VOLUME_UP, true));
    }
}
