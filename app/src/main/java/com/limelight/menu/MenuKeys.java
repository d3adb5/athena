package com.limelight.menu;

import android.view.KeyEvent;

/** What a key means in the stream's menu, whichever controller or keyboard it comes from. */
enum MenuKeys {
    UP, DOWN, LEFT, RIGHT, PRESS, BACK,
    /** Kept from the game and from Android's stand-ins for it (X is delete, Y space). */
    NOTHING,
    /** Volume, media and the like: Android's. */
    SYSTEM;

    static MenuKeys of(int keyCode, boolean system) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
                return UP;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return RIGHT;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_SPACE:
                return PRESS;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
                return BACK;
            case KeyEvent.KEYCODE_MENU:
                return NOTHING;
            default:
                return system ? SYSTEM : NOTHING;
        }
    }
}
