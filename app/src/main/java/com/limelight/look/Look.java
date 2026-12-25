package com.limelight.look;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import local.retroid.client.protocol.PanelLook;

/**
 * How Athena's menu, settings, lists and dialogs look, resolved: Retroid Tools' Quick Panel's values while following
 * it, else those of Settings > Look, and what is worked out from them. Never changes; {@link Looks} holds the one in
 * force. Colours are ARGB, sizes dp (text in sp).
 */
public final class Look {
    /** Nothing changed and not following. */
    public static final Look BUILT_IN = resolve(Collections.emptyMap(), null);

    private static final int WHITE = 0xFFFFFFFF;
    private static final int DIALOG_CORNER = 16;

    private final Map<LookRow, Integer> rows = new EnumMap<>(LookRow.class);
    private final PanelLook panel;
    private final List<Object> all;

    /** Follows the panel, or the user changed something: Android's own dialogs are painted too. */
    public final boolean styled;
    public final boolean light;

    public final int background;
    public final int text;
    public final int text2;
    public final int accent;
    public final int onAccent;
    /** Behind the menu. */
    public final int shade;
    /** The menu's background: the game may show through it. */
    public final int sheet;
    /** A dialog's background, and the lists' round button's. */
    public final int surface;
    public final int focus;
    public final int chip;
    public final int selected;
    public final int button;
    public final int field;
    public final int track;
    public final int line;
    /** Over the background, behind the settings' categories. */
    public final int nav;
    public final int ring;
    public final int redText;
    public final int red;
    public final int onRed;
    public final int redButton;
    public final int redArea;

    public final int focusCorner;
    public final int fieldCorner;
    public final int buttonCorner;
    public final int dialogCorner;
    /** Of the menu's two corners away from the screen's edge. */
    public final int menuCorner;
    public final int menuWidth;
    public final int titleSp;

    /** Off: nothing glides, blinks or grows. */
    public final boolean motion;
    public final int menuInMs;
    public final int menuOutMs;
    /** One of PanelLook's easings, as {@link #pageEasing}. */
    public final String menuEasing;
    public final int pageInMs;
    public final int pageOutMs;
    public final int pageShift;
    public final String pageEasing;

    /** {@code panel} null: not following, or no answer to follow. */
    public static Look resolve(Map<String, ?> saved, PanelLook panel) {
        return new Look(saved, panel);
    }

    private Look(Map<String, ?> saved, PanelLook panel) {
        this.panel = panel;
        boolean changed = false;
        for (LookRow row : LookRow.values()) {
            int own = row.own(saved);
            changed |= own != row.builtIn;
            rows.put(row, panel == null ? own : row.from(panel, own));
        }
        styled = panel != null || changed;

        background = value(LookRow.BACKGROUND);
        text = value(LookRow.TEXT);
        text2 = value(LookRow.TEXT_2);
        accent = value(LookRow.ACCENT);
        light = luminance(background) > .5;
        onAccent = accent == LookRow.ACCENT.builtIn ? 0xFF381E72 : readableOn(accent);
        shade = alpha(0x0A090C, value(LookRow.MENU_DIM));
        sheet = alpha(background, value(LookRow.MENU_OPACITY));
        surface = mix(background, text, 9);
        focus = alpha(accent, value(LookRow.FOCUS_TINT));
        chip = alpha(accent, 12);
        selected = alpha(accent, 11);
        button = alpha(text, 10);
        field = alpha(text, 8);
        track = alpha(text, 20);
        line = alpha(text, 16);
        nav = alpha(light ? 0x49454F : 0, 16);
        ring = colour(PanelLook.Key.FOCUS_RING, 0xFF64B5F6);
        red = colour(PanelLook.Key.DANGER, 0xFFE53935);
        redText = redText(red, light);
        onRed = light || readableOn(red) != WHITE ? readableOn(red) : text;
        redButton = alpha(red, 40);
        redArea = alpha(red, 14);

        focusCorner = value(LookRow.FOCUS_CORNER);
        fieldCorner = number(PanelLook.Key.FIELD_CORNER, 12);
        buttonCorner = number(PanelLook.Key.BUTTON_CORNER, 14);
        menuCorner = value(LookRow.MENU_CORNER);
        // One row for both; a straight menu is no reason for a square dialog
        int own = LookRow.MENU_CORNER.own(saved);
        dialogCorner = number(PanelLook.Key.CORNER, own == 0 ? DIALOG_CORNER : own);
        menuWidth = value(LookRow.MENU_WIDTH);
        titleSp = value(LookRow.TITLE_SIZE);

        motion = value(LookRow.MOTION) == 1;
        // The panel itself still slides with its motion switched off: its times say how
        boolean slides = motion || panel != null;
        menuInMs = slides ? value(LookRow.MENU_ENTER) : 0;
        menuOutMs = slides ? value(LookRow.MENU_EXIT) : 0;
        menuEasing = choice(PanelLook.Key.EASING, PanelLook.SHARP);
        pageInMs = motion ? number(PanelLook.Key.PAGE_ENTER_MS, 240) : 0;
        pageOutMs = motion ? number(PanelLook.Key.PAGE_EXIT_MS, 220) : 0;
        pageShift = number(PanelLook.Key.PAGE_SHIFT, 32);
        pageEasing = choice(PanelLook.Key.PAGE_EASING, PanelLook.EMPHASIZED);

        all = Arrays.asList(rows, panel == null ? "" : panel.format(), dialogCorner, styled);
    }

    /** What {@code row} is now, whoever set it: a colour, a number, or 1 for on. */
    public int value(LookRow row) {
        return rows.get(row);
    }

    /** The Quick Panel decides {@code row} now, not Athena's own setting. */
    public boolean fromPanel(LookRow row) {
        return panel != null && row.panel != null && panel.has(row.panel);
    }

    private int colour(PanelLook.Key key, int own) {
        return panel == null ? own : panel.color(key, own);
    }

    private int number(PanelLook.Key key, int own) {
        return panel == null ? own : panel.number(key, own);
    }

    private String choice(PanelLook.Key key, String own) {
        return panel == null ? own : panel.choice(key, own);
    }

    /** A system bar's colour, {@code own} being the theme's; its icons are dark where {@link #light}. */
    public int bar(int own) {
        return styled ? background : own;
    }

    /** {@code colour}, made for a dark background, darker where this one is light. */
    public int legible(int colour) {
        return light ? mix(colour, 0xFF000000, 50) : colour;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Look && all.equals(((Look) other).all);
    }

    @Override
    public int hashCode() {
        return all.hashCode();
    }

    static int alpha(int colour, int percent) {
        return Math.round(percent * 255 / 100f) << 24 | colour & 0xFFFFFF;
    }

    /** Opaque: {@code percent} of the way from one to the other. */
    static int mix(int from, int to, int percent) {
        int mixed = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = from >> shift & 0xFF;
            int b = to >> shift & 0xFF;
            mixed = mixed << 8 | Math.round(a + (b - a) * percent / 100f);
        }
        return mixed;
    }

    /** Dark or light words, whichever reads better, as on the panel's round switches. */
    static int readableOn(int colour) {
        return luminance(colour) > .4 ? 0xDE000000 : WHITE;
    }

    private static int redText(int red, boolean light) {
        if (red == 0xFFE53935) {
            return light ? 0xFFB3261E : 0xFFF28B82;
        }
        return light ? mix(red, 0xFF000000, 25) : mix(red, WHITE, 40);
    }

    static double luminance(int colour) {
        return .2126 * linear(colour >> 16 & 0xFF) + .7152 * linear(colour >> 8 & 0xFF)
                + .0722 * linear(colour & 0xFF);
    }

    private static double linear(int channel) {
        double part = channel / 255.0;
        return part <= .03928 ? part / 12.92 : Math.pow((part + .055) / 1.055, 2.4);
    }
}
