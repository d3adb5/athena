package com.limelight.preferences;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ReconnectLimitTest {
    @Test
    public void secondsOrTheDefault() {
        assertEquals(15, PreferenceConfiguration.reconnectLimit("15"));
        assertEquals(30, PreferenceConfiguration.reconnectLimit("30"));
        assertEquals(10, PreferenceConfiguration.reconnectLimit("0"));
        assertEquals(10, PreferenceConfiguration.reconnectLimit("soon"));
        assertEquals(10, PreferenceConfiguration.reconnectLimit(null));
    }
}
