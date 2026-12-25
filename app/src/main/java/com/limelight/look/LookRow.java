package com.limelight.look;

import java.util.Locale;
import java.util.Map;

import local.retroid.client.protocol.PanelLook;

/** The values Settings > Look sets: each one's preference, Athena's built-in value, and the Quick Panel's own key. */
public enum LookRow {
    BACKGROUND("look_background", PanelLook.Key.BACKGROUND, 0xFF1C1B1F),
    TEXT("look_text", PanelLook.Key.TEXT, 0xFFE6E1E5),
    TEXT_2("look_text_secondary", PanelLook.Key.TEXT_SECONDARY, 0xFFCAC4D0),
    ACCENT("look_accent", PanelLook.Key.ACCENT, 0xFFD0BCFF),
    FOCUS_TINT("look_focus_tint", PanelLook.Key.FOCUS_OPACITY, 22, 0, 60),
    FOCUS_CORNER("look_focus_corner", PanelLook.Key.FOCUS_CORNER, 8, 0, 24),
    TITLE_SIZE("look_title_size", PanelLook.Key.TITLE_SIZE, 16, 12, 22),
    MENU_OPACITY("look_menu_opacity", PanelLook.Key.OPACITY, 100, 40, 100),
    MENU_CORNER("look_menu_corner", PanelLook.Key.MENU_CORNER, 0, 0, 40),
    MENU_DIM("look_menu_dim", PanelLook.Key.DIM, 45, 0, 90),
    /** Always Athena's own: the panel's width would not fit the menu. */
    MENU_WIDTH("look_menu_width", null, 360, 300, 480),
    MENU_ENTER("look_menu_enter", PanelLook.Key.ENTER_MS, 220, 0, 600),
    MENU_EXIT("look_menu_exit", PanelLook.Key.EXIT_MS, 180, 0, 600),
    MOTION("look_motion", PanelLook.Key.MOTION, true);

    enum Kind { COLOUR, NUMBER, SWITCH }

    /** Its preference: a colour as "#RRGGBB", a number, or a switch. */
    public final String key;
    /** Null: the panel has none. */
    final PanelLook.Key panel;
    final Kind kind;
    /** A colour as 0xFFRRGGBB, a switch as 0 or 1. */
    public final int builtIn;
    private final int min;
    private final int max;

    LookRow(String key, PanelLook.Key panel, int colour) {
        this(key, panel, Kind.COLOUR, colour, 0, 0);
    }

    LookRow(String key, PanelLook.Key panel, int number, int min, int max) {
        this(key, panel, Kind.NUMBER, number, min, max);
    }

    LookRow(String key, PanelLook.Key panel, boolean on) {
        this(key, panel, Kind.SWITCH, on ? 1 : 0, 0, 1);
    }

    LookRow(String key, PanelLook.Key panel, Kind kind, int builtIn, int min, int max) {
        this.key = key;
        this.panel = panel;
        this.kind = kind;
        this.builtIn = builtIn;
        this.min = min;
        this.max = max;
    }

    /** The row {@code key} belongs to, or null. */
    public static LookRow of(String key) {
        for (LookRow row : values()) {
            if (row.key.equals(key)) {
                return row;
            }
        }
        return null;
    }

    /** What the user set, or the built-in value: nothing saved, or nothing that can be read. */
    int own(Map<String, ?> saved) {
        Object value = saved.get(key);
        switch (kind) {
            case COLOUR:
                return value instanceof String ? colour((String) value, builtIn) : builtIn;
            case SWITCH:
                return value instanceof Boolean ? (Boolean) value ? 1 : 0 : builtIn;
            default:
                return value instanceof Integer ? Math.max(min, Math.min(max, (Integer) value)) : builtIn;
        }
    }

    /** The panel's, or {@code own} where it sent none. */
    int from(PanelLook look, int own) {
        if (panel == null) {
            return own;
        }
        switch (kind) {
            case COLOUR:
                return look.color(panel, own);
            case SWITCH:
                return look.on(panel, own == 1) ? 1 : 0;
            default:
                return look.number(panel, own);
        }
    }

    /** "#RRGGBB" as an opaque colour. */
    static int colour(String text, int otherwise) {
        if (!text.matches("#[0-9A-Fa-f]{6}")) {
            return otherwise;
        }
        return 0xFF000000 | Integer.parseInt(text.substring(1), 16);
    }

    public static String hex(int colour) {
        return String.format(Locale.ROOT, "#%06X", colour & 0xFFFFFF);
    }
}
