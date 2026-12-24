package com.limelight.lists;

import android.view.KeyEvent;

/** What the pad's extra buttons do in the host and game lists. A, B and the D-pad are the grid's and Android's. */
enum ListKeys {
    ACTIONS, ADD_HOST, SETTINGS,
    /** Kept from Android's stand-ins for it: Y would be a space, a press on the tile. */
    NOTHING,
    OTHER;

    static ListKeys of(int keyCode, boolean hosts) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_BUTTON_X:
                return ACTIONS;
            case KeyEvent.KEYCODE_BUTTON_Y:
                return hosts ? ADD_HOST : NOTHING;
            case KeyEvent.KEYCODE_BUTTON_START:
                return SETTINGS;
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_BUTTON_R1:
                return NOTHING;
            default:
                return OTHER;
        }
    }
}
