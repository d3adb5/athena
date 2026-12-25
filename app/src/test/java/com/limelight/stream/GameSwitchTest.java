package com.limelight.stream;

import static com.limelight.stream.GameSwitch.Step.ASK;
import static com.limelight.stream.GameSwitch.Step.END_STREAM_FIRST;
import static com.limelight.stream.GameSwitch.Step.START;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GameSwitchTest {
    @Test
    public void nothingRunningStarts() {
        assertEquals(START, GameSwitch.onHostAnswer(0, null, -1, "B", false));
        assertEquals(START, GameSwitch.onHostAnswer(0, "", 7, "B", false));
    }

    @Test
    public void theRunningGameIsResumedWithoutAQuestion() {
        assertEquals(START, GameSwitch.onHostAnswer(5, "A", -1, "A", false)); // a shortcut has no id
        assertEquals(START, GameSwitch.onHostAnswer(5, null, 5, "A", false));
    }

    @Test
    public void anotherRunningGameIsAskedAboutOnce() {
        assertEquals(ASK, GameSwitch.onHostAnswer(5, "A", -1, "B", false));
        assertEquals(ASK, GameSwitch.onHostAnswer(5, "A", 7, "B", true)); // its stream is up
        assertEquals(END_STREAM_FIRST, GameSwitch.confirmed(true));
        assertEquals(START, GameSwitch.confirmed(false));
    }

    @Test
    public void aStreamWhoseGameEndedOrOfAnotherHostEndsWithoutAQuestion() {
        assertEquals(END_STREAM_FIRST, GameSwitch.onHostAnswer(0, null, -1, "B", true));
        assertEquals(END_STREAM_FIRST, GameSwitch.onHostAnswer(7, "B", -1, "B", true));
    }

    @Test
    public void cancelLeavesTheStreamBehindOnlyForALauncherThatKnows() {
        assertTrue(GameSwitch.goesBehind(true, 12, 12));
        assertFalse(GameSwitch.goesBehind(false, 12, 12)); // as before
        assertFalse(GameSwitch.goesBehind(true, 12, 13));
        assertFalse(GameSwitch.goesBehind(true, -1, -1));
    }
}
