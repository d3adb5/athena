package com.limelight.suspend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

public class HostProbeTest {
    @Test
    public void triesUntilTheHostAnswers() throws Exception {
        AtomicInteger tries = new AtomicInteger();
        boolean reached = HostProbe.waitReachable(timeout -> {
            if (tries.incrementAndGet() < 3) {
                throw new IOException("ENETUNREACH");
            }
        }, 1, 10_000, () -> false);
        assertTrue(reached);
        assertEquals(3, tries.get());
    }

    @Test
    public void givesUpAtTheLimit() throws Exception {
        assertFalse(HostProbe.waitReachable(timeout -> {
            throw new IOException("refused");
        }, 1, 20, () -> false));
    }

    @Test
    public void stopsWhenCancelled() throws Exception {
        AtomicInteger tries = new AtomicInteger();
        assertFalse(HostProbe.waitReachable(timeout -> tries.incrementAndGet(), 1, 10_000, () -> true));
        assertEquals(0, tries.get());
    }
}
