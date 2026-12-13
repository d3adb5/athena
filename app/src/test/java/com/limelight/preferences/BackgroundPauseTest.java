package com.limelight.preferences;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BackgroundPauseTest {
    @Test
    public void secondsOrTheDefault() {
        assertEquals(0, PreferenceConfiguration.backgroundPause("0"));
        assertEquals(300, PreferenceConfiguration.backgroundPause("300"));
        assertEquals(30, PreferenceConfiguration.backgroundPause("soon"));
        assertEquals(30, PreferenceConfiguration.backgroundPause(null));
        assertEquals(0, PreferenceConfiguration.backgroundPause("-5"));
    }
}
