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
    private boolean wifiRests = true;

    private final StreamLifecycle.Conditions conditions = new StreamLifecycle.Conditions() {
        @Override public boolean backgroundSession() { return true; }
        @Override public boolean suspendAtScreenOff() { return true; }
        @Override public boolean externalDisplay() { return false; }
        @Override public boolean finishing() { return finishing; }
        @Override public boolean inPictureInPicture() { return false; }
        @Override public boolean interactive() { return interactive; }
        @Override public boolean suspendSupported() { return true; }
        @Override public boolean hostPausesInBackground() { return hostPauses; }
        @Override public boolean wifiRestsWhilePaused() { return wifiRests; }
        @Override public boolean changingConfigurations() { return false; }
        @Override public boolean reconnectsWhenLost() { return true; }
        @Override public boolean mayReconnectNow() { return true; }
    };

    private static final StreamLifecycle.Start FRESH = StreamLifecycle.Start.FRESH;
    private static final StreamLifecycle.Start SUSPENDED_START = StreamLifecycle.Start.SUSPENDED;

    private static List<StreamLifecycle.Effect> effects(StreamLifecycle.Effect... e) {
        return Arrays.asList(e);
    }

    private StreamLifecycle streaming() {
        StreamLifecycle l = new StreamLifecycle(conditions, FRESH);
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
        assertEquals(10, l.pauseKeepaliveSec());
        assertEquals(effects(REST_WIFI), l.hostPaused());
        assertEquals(HOST_PAUSED, l.state());
        assertEquals(effects(CANCEL_HOST_PAUSE, WAKE_WIFI, SEND_HOST_RESUME, ANNOUNCE_ACTIVE, LOG_FOREGROUND, UNMUTE,
                SENSORS_ON, START_MIC, HIDE_SYSTEM_UI), l.started());
        assertEquals(STREAMING, l.state());
        assertFalse(l.behind());
    }

    @Test
    public void wifiStaysAwakeWithTheSettingOff() {
        StreamLifecycle l = streaming();
        wifiRests = false;
        l.stopped();
        assertEquals(0, l.pauseKeepaliveSec());
        assertEquals(effects(), l.hostPaused());
        wifiRests = true; // turned on while paused: the locks were never released
        assertFalse(l.started().contains(WAKE_WIFI));
    }

    @Test
    public void restingWifiWakesWhateverTheSettingSaysAtTheReturn() {
        StreamLifecycle l = streaming();
        l.stopped();
        l.hostPaused();
        assertEquals(effects(), l.hostPaused()); // once
        wifiRests = false;
        assertTrue(l.started().contains(WAKE_WIFI));
    }

    @Test
    public void screenOffInFrontSuspendsThenRecreates() {
        StreamLifecycle l = streaming();
        interactive = false;
        assertTrue(l.keepsVideo()); // surfaceDestroyed comes first: park for the suspend
        assertEquals(effects(LOG_SUSPENDING, SUPPRESS_FAILURE_DIALOG, SAVE_RECORD, DISCONNECT_KEEPING_GAME,
                RELEASE_WIFI_LOCKS, ANNOUNCE_SUSPENDED, SERVICE_SUSPENDED), l.stopped());
        // DISCONNECT_KEEPING_GAME: Game's stopConnection(true)
        assertTrue(l.stopConnection(true));
        assertEquals(SUSPENDED, l.state());
        assertTrue(l.holdsStream());
        interactive = true;
        assertEquals(Collections.emptyList(), l.started());
        assertEquals(effects(LOG_CONTINUING, RECREATE), l.resumed());
        assertEquals(RECREATING, l.state());
        assertEquals(Collections.emptyList(), l.stopped());
        assertTrue(l.recreating());
    }

    @Test
    public void continuingWaitsForTheNetworkThenResumes() {
        StreamLifecycle l = new StreamLifecycle(conditions, SUSPENDED_START);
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
    public void aSecondScreenOffLeavesAStreamSuspendedBehindAnotherApp() {
        StreamLifecycle l = streaming();
        l.stopped();
        interactive = false;
        assertEquals(DISCONNECT_KEEPING_GAME, l.screenOff().get(3));
        l.stopConnection(true);
        assertEquals(SUSPENDED, l.state());
        assertEquals(Collections.emptyList(), l.screenOff());
        assertEquals(SUSPENDED, l.state());
        interactive = true;
        assertEquals(Collections.emptyList(), l.started());
        assertEquals(effects(LOG_CONTINUING, RECREATE), l.resumed());
    }

    @Test
    public void leftWhileContinuingIsSuspendedAgain() {
        for (StreamLifecycle.State from : new StreamLifecycle.State[] {WAITING_NETWORK, RESUMING}) {
            for (boolean screenOn : new boolean[] {false, true}) {
                StreamLifecycle l = new StreamLifecycle(conditions, SUSPENDED_START);
                if (from == RESUMING) {
                    l.networkReady();
                }
                assertEquals(from, l.state());
                interactive = screenOn; // screen off, or Home
                assertEquals(effects(LOG_STILL_SUSPENDED, SUPPRESS_FAILURE_DIALOG, ABANDON_RESUME,
                        RELEASE_WIFI_LOCKS, ANNOUNCE_SUSPENDED, SERVICE_SUSPENDED), l.stopped());
                assertEquals(SUSPENDED, l.state());
                assertTrue(l.keepsSuspended());
                assertFalse(l.waitingForNetwork()); // the host probe stops
                assertEquals(Collections.emptyList(), l.networkReady());
                assertEquals(Collections.emptyList(), l.connect());
                assertEquals(Collections.emptyList(), l.stopped());
                assertEquals(SUSPENDED, l.state());
                assertEquals(effects(LOG_CONTINUING, RECREATE), l.resumed());
                assertTrue(l.keepsSuspended());
            }
        }
    }

    @Test
    public void finishingOrAFailedResumeEndsWhenLeft() {
        StreamLifecycle left = new StreamLifecycle(conditions, SUSPENDED_START);
        finishing = true;
        assertEquals(effects(CONTINUE), left.stopped());
        finishing = false;
        StreamLifecycle failed = new StreamLifecycle(conditions, SUSPENDED_START);
        failed.networkReady();
        failed.connectionFailed();
        assertEquals(ENDED, failed.state());
        assertEquals(effects(CONTINUE), failed.stopped());
    }

    @Test
    public void anOldCardResumesOnlyAndEndsWhenLeft() {
        for (StreamLifecycle.State from : new StreamLifecycle.State[] {WAITING_NETWORK, RESUMING}) {
            StreamLifecycle l = new StreamLifecycle(conditions, StreamLifecycle.Start.OLD_CARD);
            assertTrue(l.resumeOnly());
            assertTrue(l.holdsStream());
            if (from == RESUMING) {
                l.networkReady();
            }
            assertEquals(from, l.state());
            assertEquals(effects(CONTINUE), l.stopped()); // nothing was suspended: no record to come back to
            assertFalse(l.keepsSuspended());
        }
    }

    @Test
    public void startItRecreatesARefusedResumeOnly() {
        StreamLifecycle l = new StreamLifecycle(conditions, StreamLifecycle.Start.OLD_CARD);
        assertTrue(l.startAsked().isEmpty()); // nothing has refused yet
        l.networkReady();
        l.connectionFailed();
        assertEquals(Collections.singletonList(StreamLifecycle.Effect.RECREATE), l.startAsked());
        assertTrue(l.recreating());
        assertTrue(l.startAsked().isEmpty());
    }

    @Test
    public void endedForGood() {
        StreamLifecycle l = streaming();
        assertTrue(l.stopConnection(false));
        assertEquals(ENDED, l.state());
        assertFalse(l.holdsStream());
        assertFalse(l.stopConnection(false));
        assertEquals(effects(CONTINUE), l.resumed());
    }

    @Test
    public void aConnectingStreamHoldsItsTaskUntilItFailsOrFinishes() {
        StreamLifecycle l = new StreamLifecycle(conditions, FRESH);
        assertTrue(l.holdsStream()); // before the surface asks to connect, too
        l.connect();
        assertTrue(l.holdsStream());
        finishing = true;
        assertFalse(l.holdsStream());
        finishing = false;
        l.connectionFailed();
        assertEquals(ENDED, l.state());
        assertFalse(l.holdsStream());
    }
}
