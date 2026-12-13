package com.limelight.mic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MicToggleTest {
    @Test
    public void flipsOrSets() {
        assertEquals(Boolean.TRUE, MicToggle.decide(false, null, true));
        assertEquals(Boolean.FALSE, MicToggle.decide(true, null, true));
        assertEquals(Boolean.TRUE, MicToggle.decide(true, true, true));
        assertEquals(Boolean.FALSE, MicToggle.decide(false, false, false));
    }

    @Test
    public void onNeedsThePermission() {
        assertNull(MicToggle.decide(false, null, false));
        assertNull(MicToggle.decide(true, true, false));
        assertEquals(Boolean.FALSE, MicToggle.decide(true, null, false));
    }

    @Test
    public void negotiatesOnceThePermissionIsGranted() {
        assertTrue(MicToggle.negotiate(true, false));
        assertTrue(MicToggle.negotiate(false, true));
        assertFalse(MicToggle.negotiate(false, false));
    }
}
