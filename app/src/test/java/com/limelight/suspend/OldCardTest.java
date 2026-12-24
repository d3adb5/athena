package com.limelight.suspend;

import static com.limelight.stream.StreamLifecycle.Start.FRESH;
import static com.limelight.stream.StreamLifecycle.Start.OLD_CARD;
import static com.limelight.stream.StreamLifecycle.Start.SUSPENDED;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;

import android.content.Intent;

import com.limelight.nvstream.StreamConfiguration;

import org.junit.Test;

public class OldCardTest {
    private static final int HISTORY = Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY | Intent.FLAG_ACTIVITY_NEW_TASK;
    private static final int NO_APP = StreamConfiguration.INVALID_APP_ID;

    @Test
    public void aLaunchIsFreshWhateverTheRecordSays() {
        assertEquals(FRESH, OldCard.start(false, Intent.FLAG_ACTIVITY_NEW_TASK, 7, false));
        assertEquals(FRESH, OldCard.start(false, Intent.FLAG_ACTIVITY_NEW_TASK, 7, true));
    }

    @Test
    public void restoredOrFromRecentsWithoutARecordIsAnOldCard() {
        assertEquals(OLD_CARD, OldCard.start(true, 0, 7, false)); // process death, same boot
        assertEquals(OLD_CARD, OldCard.start(false, HISTORY, 7, false)); // no saved state left
        assertEquals(OLD_CARD, OldCard.start(true, HISTORY, 7, false));
    }

    @Test
    public void aMatchingRecordContinuesTheSuspendedStream() {
        assertEquals(SUSPENDED, OldCard.start(true, 0, 7, true));
        assertEquals(SUSPENDED, OldCard.start(false, HISTORY, 7, true));
    }

    @Test
    public void aCardWithoutAnAppHasNothingToResume() {
        assertEquals(FRESH, OldCard.start(false, HISTORY, NO_APP, false));
        assertEquals(FRESH, OldCard.start(true, 0, NO_APP, false));
    }

    @Test
    public void startItAsksOnce() {
        assertFalse(OldCard.takeStartAsked());
        OldCard.askStart();
        assertTrue(OldCard.takeStartAsked());
        assertFalse(OldCard.takeStartAsked());
    }
}
