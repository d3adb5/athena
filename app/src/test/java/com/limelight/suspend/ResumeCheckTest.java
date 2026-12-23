package com.limelight.suspend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ResumeCheckTest {
    private static final String UUID = "5354454D-0000-4000-8000-00000000026C";

    @Test
    public void nothingRunningIsGone() {
        assertEquals(ResumeCheck.Result.GONE, ResumeCheck.of(0, null, 12, UUID));
        assertEquals(ResumeCheck.Result.GONE, ResumeCheck.of(0, "", 12, UUID));
    }

    @Test
    public void theSameGameResumes() {
        assertEquals(ResumeCheck.Result.RESUME, ResumeCheck.of(12, null, 12, null));
        assertEquals(ResumeCheck.Result.RESUME, ResumeCheck.of(99, UUID, -1, UUID)); // a .art launch: UUID only
    }

    @Test
    public void anotherGameIsNeverQuit() {
        assertEquals(ResumeCheck.Result.OTHER, ResumeCheck.of(13, "OTHER", 12, UUID));
        assertEquals(ResumeCheck.Result.OTHER, ResumeCheck.of(13, null, -1, null));
    }

    @Test
    public void onlyThePendingHandshakeIsRetried() {
        assertTrue(ResumeCheck.isHandshakePending(
                "Another client is still completing its RTSP handshake. Please retry."));
        assertFalse(ResumeCheck.isHandshakePending("Failed to initialize video capture/encoding."));
        assertFalse(ResumeCheck.isHandshakePending(""));
        assertFalse(ResumeCheck.isHandshakePending(null));
    }
}
