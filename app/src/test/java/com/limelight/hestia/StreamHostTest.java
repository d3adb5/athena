package com.limelight.hestia;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.Intent;

import com.limelight.Game;
import com.limelight.R;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Whether a stream starts, by the version of the stream protocol its host announces. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class StreamHostTest {
    private static final class Outcome {
        final String notice;
        final boolean starts;

        Outcome(String notice, boolean starts) {
            this.notice = notice;
            this.starts = starts;
        }
    }

    private final Context context = RuntimeEnvironment.getApplication();
    private final NvHTTP http = mock(NvHTTP.class);

    @Test public void anotherMajorStartsNoStreamAndNamesTheSideToUpdate() throws Exception {
        announces("2.0.0");
        String message = context.getString(R.string.hestia_stream_update_athena, StreamProtocol.VERSION, "2.0.0");
        for (boolean isolated : new boolean[] {false, true}) {
            Outcome outcome = prepare(isolated, true);
            assertFalse(outcome.starts);
            assertEquals(message, outcome.notice);
        }
        verify(http, never()).prepareHestiaSession(any());
    }

    @Test public void anOlderMajorAsksForAnUpdateOfAres() {
        assertEquals(context.getString(R.string.hestia_stream_update_ares, StreamProtocol.VERSION, "0.9.0"),
                HestiaStatusUi.streamIncompatible(context, "0.9.0"));
    }

    @Test public void theSameMajorStartsQuietly() throws Exception {
        for (String version : new String[] {null, "1.0.0", "1.99.0"}) {
            announces(version);
            Outcome outcome = prepare(false, true);
            assertTrue(version, outcome.starts);
            assertNull(version, outcome.notice);
        }
    }

    @Test public void aHostWithoutAnAnswerStartsQuietly() throws Exception {
        when(http.getHestiaCapabilities(anyInt())).thenThrow(new IOException("timeout"));
        Outcome outcome = prepare(false, true);
        assertTrue(outcome.starts);
        assertNull(outcome.notice);
    }

    @Test public void aStockHostIsAskedNothingWithoutAnIsolatedSession() throws Exception {
        assertFalse(host(false).asks(false));
        assertTrue(host(false).asks(true));
        assertTrue(host(true).asks(false));
        assertTrue(prepare(false, false).starts);
        verify(http, never()).getHestiaCapabilities(anyInt());
    }

    private void announces(String protocol) throws IOException {
        String json = HestiaHostStatusTest.CAPS;
        if (protocol != null) {
            json = json.replace("\"limits\":", "\"ares\":{\"version\":1,\"protocol\":\"" + protocol + "\"},\"limits\":");
        }
        when(http.getHestiaCapabilities(anyInt())).thenReturn(HestiaCapabilities.parse(json));
    }

    private Outcome prepare(boolean isolated, boolean known) throws Exception {
        CompletableFuture<Outcome> outcome = new CompletableFuture<>();
        host(known).prepare(isolated, (notice, starts) -> outcome.complete(new Outcome(notice, starts)));
        return outcome.get(5, TimeUnit.SECONDS);
    }

    private StreamHost host(boolean known) {
        Game game = mock(Game.class);
        when(game.getIntent()).thenReturn(new Intent());
        when(game.getString(anyInt(), any(Object[].class))).thenAnswer(call -> {
            Object[] all = call.getArguments();
            return context.getString((int) all[0], java.util.Arrays.copyOfRange(all, 1, all.length));
        });
        doAnswer(call -> {
            ((Runnable) call.getArgument(0)).run();
            return null;
        }).when(game).runOnUiThread(any());
        return new StreamHost(game, http, new AresHost(known), null, mock(PreferenceConfiguration.class), null, null, 1);
    }
}
