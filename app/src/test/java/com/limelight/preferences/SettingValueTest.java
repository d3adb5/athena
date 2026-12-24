package com.limelight.preferences;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SettingValueTest {
    @Test
    public void numbersReadAsDrawn() {
        assertEquals("50 Mbps", SettingValue.number(50000, 1000, "Mbps", false));
        assertEquals("42.5 Mbps", SettingValue.number(42500, 1000, "Mbps", false));
        assertEquals("7 %", SettingValue.number(7, 1, "%", false));
        assertEquals("-15 dB", SettingValue.number(-15, 1, "dB", false));
        assertEquals("+24 dB", SettingValue.number(24, 1, "dB", true));
        assertEquals("0 dB", SettingValue.number(0, 1, "dB", true));
        assertEquals("12", SettingValue.number(12, 1, null, false));
    }

    @Test
    public void categoriesGoAround() {
        assertEquals(11, SettingsCategories.step(0, -1, 12));
        assertEquals(0, SettingsCategories.step(11, 1, 12));
        assertEquals(12, SettingsCategories.step(11, 1, 13));
    }
}
