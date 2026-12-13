package com.limelight.sessions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class StreamSessionTest {
    @Test
    public void theWholeState() {
        Bundle b = StreamSession.state(StreamSession.ACTIVE, "gilgamesh", "Portal 2", 120f, true, false, false);
        assertEquals("stream", b.getString("kind"));
        assertEquals("active", b.getString("state"));
        assertEquals("gilgamesh", b.getString("host"));
        assertEquals("Portal 2", b.getString("title"));
        assertEquals("Portal 2", b.getString("app"));
        assertEquals(120f, b.getFloat("fps"), 0);
        assertEquals("on", b.getString("mic"));
        assertFalse(b.getBoolean("background"));
    }

    @Test
    public void unknownsAreLeftOut() {
        Bundle b = StreamSession.state(StreamSession.SUSPENDED, null, "", 0, false, true, false);
        assertEquals("suspended", b.getString("state"));
        assertFalse(b.containsKey("host"));
        assertFalse(b.containsKey("title"));
        assertFalse(b.containsKey("fps"));
        assertEquals("off", b.getString("mic"));
        assertTrue(b.getBoolean("background"));
    }

    @Test
    public void longTitlesAreCut() {
        String name = new String(new char[100]).replace('\0', 'x');
        assertEquals(80, StreamSession.state("active", "h", name, 60, false, false, false)
                .getString("title").length());
    }
}
