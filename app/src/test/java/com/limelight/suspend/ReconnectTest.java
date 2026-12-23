package com.limelight.suspend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ReconnectTest {
    @Test
    public void onlyALostConnectionIsWorthIt() {
        assertTrue(Reconnect.worthIt(-1));
        assertTrue(Reconnect.worthIt(110)); // ETIMEDOUT
        assertFalse(Reconnect.worthIt(-100)); // no video traffic: never showed a frame
        assertFalse(Reconnect.worthIt(-101)); // no video frame
        assertFalse(Reconnect.worthIt(-102)); // ended by the host before a frame
        assertFalse(Reconnect.worthIt(0)); // graceful
        assertFalse(Reconnect.worthIt(-103)); // protected content
        assertFalse(Reconnect.worthIt(-104)); // frame conversion
    }

    @Test
    public void twoAttemptsAMinute() {
        Reconnect r = new Reconnect();
        assertTrue(r.allowed(1_000));
        r.begin(-1, 1_000, 10);
        assertTrue(r.allowed(20_000));
        r.begin(-1, 20_000, 10);
        assertFalse(r.allowed(20_001));
        assertFalse(r.allowed(60_999));
        assertTrue(r.allowed(61_000)); // the first is a minute old
        r.begin(-1, 61_000, 10);
        assertFalse(r.allowed(79_999));
        assertTrue(r.allowed(80_000));
    }

    @Test
    public void theAttemptIsTakenOnceWithItsDeadline() {
        Reconnect r = new Reconnect();
        assertNull(r.take());
        r.begin(-1, 5_000, 15);
        Reconnect.Attempt attempt = r.take();
        assertEquals(-1, attempt.errorCode);
        assertEquals(20_000, attempt.until);
        assertNull(r.take());
    }
}
