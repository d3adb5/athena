package com.limelight.preferences;

import java.util.Objects;

/**
 * Which explanations of a settings page are open. A touch starts between a finger's down and up, so it changes none:
 * rows stay as the pad left them. A page the pad never was on has all of them open, for reading by touch.
 */
final class Explanations {
    private boolean all = true;
    private String key;

    /** Another page came in. */
    void page(boolean touch) {
        all = touch;
        key = null;
    }

    /** Where the pad's focus went: a setting's row, or null for anything else. A touch moves no focus of the pad's. */
    void focused(String row, boolean touch) {
        if (!touch) {
            all = false;
            key = row;
        }
    }

    boolean open(String row, boolean focused, boolean focusable, boolean touch) {
        return focused || !focusable || touch && (all || key != null && Objects.equals(key, row));
    }
}
