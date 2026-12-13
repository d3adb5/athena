package com.limelight.mic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MicActionsTest {
    private static final List<String> NOISE = Arrays.asList("off", "standard", "deepfilter");

    @Test
    public void picksTheWantedOptionOnly() {
        assertEquals("standard", MicActions.pick(NOISE, "off", "standard", true));
        assertNull(MicActions.pick(NOISE, "off", "loud", true));
        assertNull(MicActions.pick(NOISE, "off", null, true)); // a value of another type
    }

    @Test
    public void withoutAValueTheNextOneWrapping() {
        assertEquals("standard", MicActions.pick(NOISE, "off", null, false));
        assertEquals("off", MicActions.pick(NOISE, "deepfilter", null, false));
        assertEquals("off", MicActions.pick(NOISE, "gone", null, false));
        assertNull(MicActions.pick(Collections.emptyList(), "off", null, false));
    }

    @Test
    public void rangesOnlyForVersion3() {
        assertFalse(MicActions.sendsRanges(1));
        assertFalse(MicActions.sendsRanges(2));
        assertTrue(MicActions.sendsRanges(3));
        assertEquals(36, MicActions.clamp(99, 0, 36));
        assertEquals(0, MicActions.clamp(-3, 0, 36));
    }
}
