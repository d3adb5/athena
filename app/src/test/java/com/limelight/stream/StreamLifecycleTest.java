package com.limelight.stream;

import static com.limelight.stream.StreamLifecycle.Effect.*;
import static com.limelight.stream.StreamLifecycle.State.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The states behind lifecycle-table.txt (LifecycleTableTest holds every transition with its effects). */
public class StreamLifecycleTest {
    private boolean interactive = true;
    private boolean finishing;
    private boolean hostPauses = true;

    private final StreamLifecycle.Conditions conditions = new StreamLifecycle.Conditions() {
        @Override public boolean backgroundSession() { return true; }
        @Override public boolean suspendAtScreenOff() { return true; }
        @Override public boolean externalDisplay() { return false; }
        @Override public boolean finishing() { return finishing; }
        @Override public boolean inPictureInPicture() { return false; }
        @Override public boolean interactive() { return interactive; }
        @Override public boolean suspendSupported() { return true; }
        @Override public boolean hostPausesInBackground() { return hostPauses; }
        @Override public boolean changingConfigurations() { return false; }
    };

    private static List<StreamLifecycle.Effect> effects(StreamLifecycle.Effect... e) {
        return Arrays.asList(e);
    }

    private StreamLifecycle streaming() {
        StreamLifecycle l = new StreamLifecycle(conditions, false);
        assertEquals(CONNECTING, l.state());
        assertEquals(effects(CONTINUE), l.connect());
        l.connectionStarted();
        assertEquals(STREAMING, l.state());
        return l;
    }

    @Test
    public void backgroundHostPauseAndReturn() {
        StreamLifecycle l = streaming();
        assertEquals(effects(ANNOUNCE_PAUSED, SCHEDULE_HOST_PAUSE, LOG_BACKGROUND, MUTE, STOP_MIC, SENSORS_OFF),
                l.stopped());
        assertEquals(BACKGROUND, l.state());
        assertTrue(l.keepsVideo());
        assertEquals(effects(SEND_HOST_PAUSE), l.pauseDue());
        assertEquals(effects(PAUSE_AUDIO), l.hostPaused());
        assertEquals(HOST_PAUSED, l.state());
        assertEquals(effects(CANCEL_HOST_PAUSE, SEND_HOST_RESUME, ANNOUNCE_ACTIVE, LOG_FOREGROUND, UNMUTE,
                SENSORS_ON, START_MIC, HIDE_SYSTEM_UI), l.started());
        assertEquals(STREAMING, l.state());
        assertFalse(l.behind());
    }

    @Test
    public void screenOffInFrontSuspendsThenRecreates() {
        StreamLifecycle l = streaming();
        interactive = false;
        assertTrue(l.keepsVideo()); // surfaceDestroyed comes first: park for the suspend
        assertEquals(effects(LOG_SUSPENDING, SUPPRESS_FAILURE_DIALOG, SAVE_RECORD, DISCONNECT_KEEPING_GAME,
                RELEASE_WIFI_LOCKS, ANNOUNCE_SUSPENDED, SERVICE_SUSPENDED), l.stopped());
        // DISCONNECT_KEEPING_GAME: Game's stopConnection(true)
        assertEquals(effects(STOP_MIC, CANCEL_HOST_PAUSE, CONTINUE), l.stopConnection(true));
        assertEquals(SUSPENDED, l.state());
        assertTrue(l.holdsStream());
        interactive = true;
        assertEquals(Collections.emptyList(), l.started());
        assertEquals(effects(LOG_CONTINUING, RECREATE), l.resumed());
        assertEquals(RECREATING, l.state());
        assertEquals(Collections.emptyList(), l.stopped());
        finishing = false;
        assertEquals(Collections.emptyList(), l.destroyed());
    }

    @Test
    public void continuingWaitsForTheNetworkThenResumes() {
        StreamLifecycle l = new StreamLifecycle(conditions, true);
        assertEquals(WAITING_NETWORK, l.state());
        assertTrue(l.holdsStream());
        assertEquals(Collections.emptyList(), l.connect()); // the surface is ready first
        assertEquals(effects(CURTAIN_CONTINUING, START_CONNECTION), l.networkReady());
        assertEquals(RESUMING, l.state());
        assertEquals(effects(CONTINUE), l.connect());
        l.connectionStarted();
        assertEquals(STREAMING, l.state());
        assertTrue(l.resumeOnly());
    }

    @Test
    public void aSecondScreenOffEndsAStreamSuspendedBehindAnotherApp() {
        StreamLifecycle l = streaming();
        l.stopped();
        interactive = false;
        assertEquals(DISCONNECT_KEEPING_GAME, l.screenOff().get(3));
        l.stopConnection(true);
        assertEquals(SUSPENDED, l.state());
        assertEquals(effects(LOG_ENDING_BEHIND, FINISH), l.screenOff()); // today's behaviour, kept
    }

    @Test
    public void endedForGood() {
        StreamLifecycle l = streaming();
        assertEquals(effects(STOP_MIC, CANCEL_HOST_PAUSE, CONTINUE), l.stopConnection(false));
        assertEquals(ENDED, l.state());
        assertFalse(l.holdsStream());
        assertEquals(effects(STOP_MIC, CANCEL_HOST_PAUSE), l.stopConnection(false));
        finishing = true;
        assertEquals(effects(CLEAR_RECORD, CLOSE_SESSION, STOP_SERVICE), l.destroyed());
    }

    @Test
    public void connectingHoldsNoStreamAsBefore() {
        // The old `connecting` flag was never set: a plain launch holds no stream until it is connected
        StreamLifecycle l = new StreamLifecycle(conditions, false);
        l.connect();
        assertFalse(l.holdsStream());
    }
}
