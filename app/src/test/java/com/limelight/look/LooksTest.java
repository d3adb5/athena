package com.limelight.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.SharedPreferences;
import android.os.Looper;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import local.retroid.client.PanelLookClient.Peer;
import local.retroid.client.protocol.PanelLook;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class LooksTest {
    private static final int PANELS = 0xFFF2B66D;

    private final Application app = ApplicationProvider.getApplicationContext();
    private final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(app);
    private FakeTools tools;

    @Before
    public void start() {
        tools = FakeTools.install(app);
    }

    private void follow(boolean on) {
        prefs.edit().putBoolean(Looks.FOLLOW, on).commit();
        idle();
    }

    private void answered() {
        tools.work();
        idle();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void offAfterAnUpdateAndRetroidToolsIsntAsked() {
        Looks.refresh();
        answered();
        assertEquals(0, tools.asked);
        assertEquals(Look.BUILT_IN, Looks.now());
    }

    @Test
    public void nothingWaitsForTheAnswer() {
        follow(true);
        assertEquals("its own meanwhile", Look.BUILT_IN, Looks.now());
        Looks.refresh();
        answered();
        assertEquals("one question at a time", 1, tools.asked);
        assertEquals(PANELS, Looks.now().accent);
        follow(false);
        assertEquals(Look.BUILT_IN, Looks.now());
    }

    @Test
    public void aFailureKeepsTheLastAnswerOrAthenasOwn() {
        tools.answer = null;
        follow(true);
        answered();
        assertEquals(Look.BUILT_IN, Looks.now());

        tools.answer = PanelLook.parse(LookTest.PANEL);
        Looks.refresh();
        answered();
        tools.answer = null;
        Looks.refresh();
        answered();
        assertEquals(PANELS, Looks.now().accent);
        tools.start(app);
        assertEquals("the next start has it at once", PANELS, Looks.now().accent);
    }

    @Test
    public void aCallThatThrowsIsAFailureAndTheNextIsAsked() {
        tools.broken = true;
        follow(true);
        answered();
        assertEquals(Look.BUILT_IN, Looks.now());
        tools.broken = false;
        Looks.refresh();
        answered();
        assertEquals(PANELS, Looks.now().accent);
    }

    @Test
    public void aCallThatNeverReturnsDoesntStopLaterOnes() {
        follow(true); // asked, and the answer doesn't come
        Looks.refresh();
        assertEquals("its own meanwhile", Look.BUILT_IN, Looks.now());
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(16));
        Looks.refresh();
        answered();
        assertEquals("the first and the one after the wait, not the one between", 2, tools.asked);
        assertEquals(PANELS, Looks.now().accent);
    }

    @Test
    public void anAbsentOrOlderRetroidToolsMeansAthenasOwn() {
        prefs.edit().putString("look_accent", "#80CBC4").commit();
        follow(true);
        answered();
        for (Peer peer : new Peer[]{Peer.OLDER, Peer.ABSENT}) {
            tools.peer = peer;
            int asked = tools.asked;
            Looks.refresh();
            answered();
            assertEquals(asked, tools.asked);
            assertEquals(0xFF80CBC4, Looks.now().accent);
            tools.start(app);
            assertEquals(0xFF80CBC4, Looks.now().accent);
        }
        tools.peer = Peer.READY;
        Looks.lookForTools();
        assertEquals("installed again: the last answer", PANELS, Looks.now().accent);
    }

    @Test
    public void aTriedColourIsNotSaved() {
        Looks.attempt(LookRow.ACCENT, 0xFF80CBC4);
        assertTrue(Looks.attempting());
        assertEquals(0xFF80CBC4, Looks.now().accent);
        Looks.attempt(null, 0);
        assertEquals(Look.BUILT_IN, Looks.now());
        assertTrue(prefs.getAll().isEmpty() || !prefs.contains("look_accent"));
    }

    @Test
    public void theSameAnswerIsTheSameLook() {
        follow(true);
        answered();
        Look first = Looks.now();
        Looks.refresh();
        answered();
        assertSame("nothing is drawn again", first, Looks.now());
    }
}
