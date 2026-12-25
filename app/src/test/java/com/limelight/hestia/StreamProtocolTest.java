package com.limelight.hestia;

import static com.limelight.hestia.StreamProtocol.Match.COMPATIBLE;
import static com.limelight.hestia.StreamProtocol.Match.UPDATE_CLIENT;
import static com.limelight.hestia.StreamProtocol.Match.UPDATE_HOST;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class StreamProtocolTest {
    @Test public void onlyTheMajorDecides() {
        assertEquals(COMPATIBLE, StreamProtocol.match("1.6.0", "1.0.0"));
        assertEquals(COMPATIBLE, StreamProtocol.match("1.6.0", "1.6.3"));
        assertEquals(COMPATIBLE, StreamProtocol.match("1.6.0", "1.40.0"));
        assertEquals(UPDATE_CLIENT, StreamProtocol.match("1.6.0", "2.0.0"));
        assertEquals(UPDATE_HOST, StreamProtocol.match("2.0.0", "1.6.0"));
        assertEquals(UPDATE_CLIENT, StreamProtocol.match("9.0.0", "10.0.0"));
    }

    @Test public void aHostThatSaysNothingIsTheOldestCompatibleOne() {
        for (String said : new String[] {null, "", "2", "2.0", "2.0.0-rc1", "v2.0.0", "2.0.0.0", "2.0.0\n",
                "99999999999.0.0"}) {
            assertEquals(String.valueOf(said), StreamProtocol.UNANNOUNCED, StreamProtocol.announced(said));
            assertEquals(String.valueOf(said), COMPATIBLE, StreamProtocol.match("1.6.0", said));
        }
        assertEquals("2.0.0", StreamProtocol.announced("2.0.0"));
    }

    @Test public void ourOwnVersionIsWellFormed() {
        assertEquals(StreamProtocol.VERSION, StreamProtocol.announced(StreamProtocol.VERSION));
        assertEquals(COMPATIBLE, StreamProtocol.match(StreamProtocol.VERSION, StreamProtocol.UNANNOUNCED));
    }
}
