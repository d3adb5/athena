package com.limelight.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import local.retroid.client.protocol.PanelLook;

public class LookTest {
    // An invented panel look, the one of PANEL_LOOK.md
    static final String PANEL = "background = #10242B\ntext = #E3F1F2\ntext_secondary = #A9C4C8\naccent = #F2B66D\n"
            + "danger = #E53935\nfocus_ring = #F2B66D\nopacity = 84\ndim = 25\nmenu_corner_dp = 24\ncorner_dp = 20\n"
            + "field_corner_dp = 18\nbutton_corner_dp = 22\nfocus_opacity = 26\nfocus_corner_dp = 14\ntitle_sp = 17\n"
            + "enter_ms = 320\nexit_ms = 230\neasing = gentle\nmotion = true\npage_enter_ms = 300\npage_exit_ms = 250\n"
            + "page_shift_dp = 40\npage_easing = sharp\n";

    private static Look own(Object... saved) {
        Map<String, Object> prefs = new HashMap<>();
        for (int i = 0; i < saved.length; i += 2) {
            prefs.put((String) saved[i], saved[i + 1]);
        }
        return Look.resolve(prefs, null);
    }

    /** What the menu, settings and lists were drawn with before there was a look: an update changes nothing. */
    @Test
    public void theBuiltInLookIsTheOneOfOldToTheBit() {
        Look look = own();
        assertEquals(0xFF1C1B1F, look.background);
        assertEquals(0xFF1C1B1F, look.sheet);
        assertEquals(0xFFE6E1E5, look.text);
        assertEquals(0xFFCAC4D0, look.text2);
        assertEquals(0xFFD0BCFF, look.accent);
        assertEquals(0xFF381E72, look.onAccent);
        assertEquals(0x730A090C, look.shade);
        assertEquals(0x38D0BCFF, look.focus);
        assertEquals(0x1FD0BCFF, look.chip);
        assertEquals(0x1CD0BCFF, look.selected);
        assertEquals(0x1AE6E1E5, look.button);
        assertEquals(0x14E6E1E5, look.field);
        assertEquals(0x33E6E1E5, look.track);
        assertEquals(0x29E6E1E5, look.line);
        assertEquals(0x29000000, look.nav);
        assertEquals(0xFF64B5F6, look.ring);
        assertEquals(0xFFF28B82, look.redText);
        assertEquals(0xFFE53935, look.red);
        assertEquals(look.text, look.onRed);
        assertEquals(0x66E53935, look.redButton);
        assertEquals(0x24E53935, look.redArea);
        assertEquals(360, look.menuWidth);
        assertEquals(0, look.menuCorner);
        assertEquals(8, look.focusCorner);
        assertEquals(12, look.fieldCorner);
        assertEquals(14, look.buttonCorner);
        assertEquals(16, look.titleSp);
        assertEquals(220, look.menuInMs);
        assertEquals(180, look.menuOutMs);
        assertEquals(PanelLook.SHARP, look.menuEasing);
        assertEquals(240, look.pageInMs);
        assertEquals(220, look.pageOutMs);
        assertEquals(32, look.pageShift);
        assertEquals(PanelLook.EMPHASIZED, look.pageEasing);
        assertTrue(look.motion);
        assertFalse(look.light);
        assertFalse("Android's dialogs stay as they are", look.styled);
        assertEquals(0xFF123456, look.legible(0xFF123456));
        assertEquals(Look.BUILT_IN, look);
    }

    @Test
    public void savedDefaultsChangeNothing() {
        Look look = own("look_motion", true, "look_menu_dim", 45, "look_accent", "#D0BCFF", "look_follow", false);
        assertFalse(look.styled);
        assertEquals(Look.BUILT_IN, look);
    }

    @Test
    public void theSystemBarsAreTheThemesUntilTheLookIsStyled() {
        assertEquals(0xFF1A1A1A, own().bar(0xFF1A1A1A));
        Look light = own("look_background", "#FAFAFA");
        assertEquals(0xFFFAFAFA, light.bar(0xFF1A1A1A));
        assertTrue("dark icons", light.light);
        Look dark = own("look_background", "#000000");
        assertEquals(0xFF000000, dark.bar(0xFF1A1A1A));
        assertFalse(dark.light);
    }

    @Test
    public void theUsersOwnValuesCount() {
        Look look = own("look_accent", "#80CBC4", "look_menu_opacity", 80, "look_menu_corner", 24,
                "look_menu_width", 400);
        assertTrue(look.styled);
        assertEquals(0xFF80CBC4, look.accent);
        assertEquals("dark words on a bright accent", 0xDE000000, look.onAccent);
        assertEquals(0x3880CBC4, look.focus);
        assertEquals(0xCC1C1B1F, look.sheet);
        assertEquals("nothing is behind a full screen", 0xFF1C1B1F, look.background);
        assertEquals(24, look.menuCorner);
        assertEquals(24, look.dialogCorner);
        assertEquals(400, look.menuWidth);
        assertEquals("a straight menu, a round dialog", 16, own("look_accent", "#80CBC4").dialogCorner);
    }

    @Test
    public void whatCantBeReadIsTheBuiltIn() {
        assertEquals(Look.BUILT_IN, own("look_accent", "lilac", "look_text", 5, "look_menu_dim", "45",
                "look_motion", 1));
        assertEquals(90, own("look_menu_dim", 400).value(LookRow.MENU_DIM));
        assertEquals(12, own("look_title_size", -1).titleSp);
    }

    @Test
    public void whileFollowingThePanelReplacesAthenasOwn() {
        Map<String, Object> saved = new HashMap<>();
        saved.put("look_accent", "#F48FB1");
        saved.put("look_menu_width", 420);
        saved.put("look_motion", false);
        Look look = Look.resolve(saved, PanelLook.parse(PANEL));
        assertTrue(look.styled);
        assertEquals(0xFF10242B, look.background);
        assertEquals(0xD610242B, look.sheet);
        assertEquals(0xFFF2B66D, look.accent);
        assertEquals(0xFFF2B66D, look.ring);
        assertEquals(0x400A090C, look.shade);
        assertEquals(24, look.menuCorner);
        assertEquals(20, look.dialogCorner);
        assertEquals(18, look.fieldCorner);
        assertEquals(22, look.buttonCorner);
        assertEquals(17, look.titleSp);
        assertEquals(320, look.menuInMs);
        assertEquals(230, look.menuOutMs);
        assertEquals(PanelLook.GENTLE, look.menuEasing);
        assertEquals(300, look.pageInMs);
        assertEquals(40, look.pageShift);
        assertEquals(PanelLook.SHARP, look.pageEasing);
        assertTrue(look.motion);
        assertEquals("the panel has no width for it", 420, look.menuWidth);
        for (LookRow row : LookRow.values()) {
            assertEquals(row.name(), row != LookRow.MENU_WIDTH, look.fromPanel(row));
        }
    }

    @Test
    public void whatThePanelDoesntSendStaysAthenas() {
        Look look = Look.resolve(Collections.singletonMap("look_title_size", 20), PanelLook.parse("accent = #00FF00"));
        assertEquals(0xFF00FF00, look.accent);
        assertEquals(20, look.titleSp);
        assertFalse(look.fromPanel(LookRow.TITLE_SIZE));
        assertEquals(LookRow.BACKGROUND.builtIn, look.background);
    }

    @Test
    public void aLightPanelMakesItLight() {
        Look look = Look.resolve(Collections.emptyMap(),
                PanelLook.parse("background = #F7F2FA\ntext = #1D1B20\ntext_secondary = #49454F\naccent = #6750A4"));
        assertTrue(look.light);
        assertEquals("light words on a dark accent", 0xFFFFFFFF, look.onAccent);
        assertEquals(0xFFB3261E, look.redText);
        assertEquals(0xFFFFFFFF, look.onRed);
        assertEquals(0x2949454F, look.nav);
        assertEquals(0x1A1D1B20, look.button);
        assertTrue("a host's green is readable on it", Look.luminance(look.legible(0xFF66BB6A)) < .1);
    }

    @Test
    public void withoutAnimationsEverythingChangesAtOnce() {
        Look look = own("look_motion", false);
        assertEquals(0, look.menuInMs);
        assertEquals(0, look.menuOutMs);
        assertEquals(0, look.pageInMs);
        assertEquals("the row still says what is saved", 220, look.value(LookRow.MENU_ENTER));
        Look panel = Look.resolve(Collections.emptyMap(), PanelLook.parse("motion = false\nenter_ms = 300"));
        assertEquals(0, panel.pageInMs);
        assertEquals("the panel's own surface still slides", 300, panel.menuInMs);
    }

    @Test
    public void onlyADifferentLookIsAnother() {
        assertEquals(own("look_accent", "#80CBC4"), own("look_accent", "#80cbc4"));
        assertNotEquals(own("look_accent", "#80CBC4"), own());
        assertNotEquals("following a panel with the built-in look paints the dialogs",
                Look.BUILT_IN, Look.resolve(Collections.emptyMap(), PanelLook.parse("accent = #D0BCFF")));
        assertNotEquals(Look.resolve(Collections.emptyMap(), PanelLook.parse("easing = sharp")),
                Look.resolve(Collections.emptyMap(), PanelLook.parse("easing = gentle")));
    }
}
