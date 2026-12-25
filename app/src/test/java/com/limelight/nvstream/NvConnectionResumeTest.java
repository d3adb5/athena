package com.limelight.nvstream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.limelight.R;
import com.limelight.hestia.StreamProtocol;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.HostHttpResponseException;
import com.limelight.nvstream.http.LimelightCryptoProvider;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import okhttp3.HttpUrl;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;

/** What a 503 on /resume leads to: the host's /serverinfo decides, not the status code. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class NvConnectionResumeTest {
    private static final int GAME = 12;
    private static final String UUID = "5354454D-0000-4000-8000-00000000026C";
    private static final String HANDSHAKE =
            "Another client is still completing its RTSP handshake. Please retry.";
    private static final String ENCODER = "Failed to initialize video capture/encoding.";

    private final MockWebServer server = new MockWebServer();
    private final NvConnectionListener listener = mock(NvConnectionListener.class);

    @Before
    public void setUp() throws IOException {
        server.start();
    }

    @After
    public void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    public void runningGameIsNotLaunchedAndTheHostSaysWhy() throws Exception {
        serverInfo(GAME, UUID);
        refuseResume(ENCODER);
        serverInfo(GAME, UUID);

        HostHttpResponseException e = assertThrows(HostHttpResponseException.class,
                () -> connection(false).startApp());

        assertEquals(ENCODER, e.getErrorMessage());
        assertEquals(List.of("serverinfo", "resume", "serverinfo"), requests());
    }

    @Test
    public void suspendedGameStillRunningIsNotCalledGone() throws Exception {
        serverInfo(GAME, UUID);
        refuseResume(ENCODER);
        serverInfo(GAME, UUID);

        HostHttpResponseException e = assertThrows(HostHttpResponseException.class,
                () -> connection(true).startApp());

        assertEquals(ENCODER, e.getErrorMessage());
        verify(listener, never()).displayMessage(anyString());
        assertEquals(List.of("serverinfo", "resume", "serverinfo"), requests());
    }

    @Test
    public void pendingHandshakeIsRetried() throws Exception {
        for (boolean resumeOnly : new boolean[] {false, true}) {
            serverInfo(GAME, UUID);
            refuseResume(HANDSHAKE);
            serverInfo(GAME, UUID);
            answer("<resume>1</resume>");

            assertTrue(connection(resumeOnly).startApp());
            assertEquals(List.of("serverinfo", "resume", "serverinfo", "resume"), requests());
        }
    }

    @Test
    public void noGameLaunchesTheApp() throws Exception {
        serverInfo(GAME, UUID);
        refuseResume("No running app to resume");
        serverInfo(0, "");
        answer("<gamesession>1</gamesession>");

        assertTrue(connection(false).startApp());
        assertEquals(List.of("serverinfo", "resume", "serverinfo", "launch"), requests());
    }

    @Test
    public void resumeAndLaunchNameTheStreamProtocol() throws Exception {
        serverInfo(GAME, UUID);
        refuseResume("No running app to resume");
        serverInfo(0, "");
        answer("<gamesession>1</gamesession>");
        assertTrue(connection(false).startApp());

        for (String path : List.of("serverinfo", "resume", "serverinfo", "launch")) {
            HttpUrl url = server.takeRequest().getRequestUrl();
            assertEquals(path, url.encodedPathSegments().get(0));
            assertEquals(path.equals("serverinfo") ? null : StreamProtocol.VERSION, url.queryParameter("aresProtocol"));
        }
    }

    @Test
    public void noGameIsGoneWhenResumeOnly() throws Exception {
        serverInfo(GAME, UUID);
        refuseResume("No running app to resume");
        serverInfo(0, "");

        assertFalse(connection(true).startApp());
        verify(listener).displayMessage(gone());
        assertEquals(List.of("serverinfo", "resume", "serverinfo"), requests());
    }

    @Test
    public void anotherGameCountsAsThisOneGone() throws Exception {
        serverInfo(GAME, UUID);
        refuseResume(ENCODER);
        serverInfo(13, "OTHER");
        answer("<gamesession>1</gamesession>");

        assertTrue(connection(false).startApp());
        assertEquals(List.of("serverinfo", "resume", "serverinfo", "launch"), requests());

        serverInfo(GAME, UUID);
        refuseResume(ENCODER);
        serverInfo(13, "OTHER");

        assertFalse(connection(true).startApp());
        verify(listener).displayMessage(gone());
        assertEquals(List.of("serverinfo", "resume", "serverinfo"), requests());
    }

    @Test
    public void unansweredServerInfoNeitherLaunchesNorSaysGone() throws Exception {
        for (boolean resumeOnly : new boolean[] {false, true}) {
            serverInfo(GAME, UUID);
            refuseResume(ENCODER);
            server.enqueue(new MockResponse().setResponseCode(500));

            HostHttpResponseException e = assertThrows(HostHttpResponseException.class,
                    () -> connection(resumeOnly).startApp());

            assertEquals(503, e.getErrorCode());
            assertEquals(ENCODER, e.getErrorMessage());
            assertEquals(List.of("serverinfo", "resume", "serverinfo"), requests());
        }
        verify(listener, never()).displayMessage(anyString());
    }

    @Test
    public void serverInfoAsAnUnpairedClientNeitherLaunchesNorSaysGone() throws Exception {
        for (boolean resumeOnly : new boolean[] {false, true}) {
            serverInfo(GAME, UUID);
            refuseResume("No running app to resume");
            // What a host tells a client it doesn't know: no game, whatever runs
            answer("<appversion>7.1.431.0</appversion><PairStatus>0</PairStatus><currentgame>0</currentgame>"
                    + "<state>SUNSHINE_SERVER_FREE</state>");

            HostHttpResponseException e = assertThrows(HostHttpResponseException.class,
                    () -> connection(resumeOnly).startApp());

            assertEquals(503, e.getErrorCode());
            assertEquals(List.of("serverinfo", "resume", "serverinfo"), requests());
        }
        verify(listener, never()).displayMessage(anyString());
    }

    private String gone() {
        return RuntimeEnvironment.getApplication().getString(R.string.suspend_game_gone, "Game");
    }

    private void serverInfo(int game, String uuid) {
        answer("<appversion>7.1.431.0</appversion><uniqueid>host</uniqueid><PairStatus>1</PairStatus>"
                + "<currentgame>" + game + "</currentgame><currentgameuuid>" + uuid + "</currentgameuuid>"
                + "<state>SUNSHINE_SERVER_" + (game != 0 ? "BUSY" : "FREE") + "</state>");
    }

    private void refuseResume(String message) {
        server.enqueue(new MockResponse().setBody("<root status_code=\"503\" status_message=\"" + message
                + "\"><resume>0</resume></root>"));
    }

    private void answer(String body) {
        server.enqueue(new MockResponse().setBody("<root status_code=\"200\">" + body + "</root>"));
    }

    // The paths asked for since the last call
    private final List<String> seen = new ArrayList<>();

    private List<String> requests() throws InterruptedException {
        List<String> paths = new ArrayList<>();
        while (seen.size() < server.getRequestCount()) {
            String path = server.takeRequest().getRequestUrl().encodedPathSegments().get(0);
            seen.add(path);
            paths.add(path);
        }
        return paths;
    }

    // HTTPS requests go to the plain mock server too
    private NvConnection connection(boolean resumeOnly) {
        ComputerDetails.AddressTuple address = new ComputerDetails.AddressTuple("127.0.0.1", server.getPort());
        LimelightCryptoProvider crypto = mock(LimelightCryptoProvider.class);
        StreamConfiguration config = new StreamConfiguration.Builder()
                .setApp(new NvApp("Game", UUID, GAME, false))
                .setRemoteConfiguration(StreamConfiguration.STREAM_CFG_LOCAL)
                .setAudioConfiguration(new MoonBridge.AudioConfiguration(2, 0x3))
                .build();
        NvConnection connection = new NvConnection(RuntimeEnvironment.getApplication(), address, 0, "test-client",
                config, crypto, null) {
            @Override
            NvHTTP newHttp() throws IOException {
                return new NvHTTP(address, 0, "test-client", null, crypto) {
                    @Override
                    public HttpUrl getHttpsUrl(boolean likelyOnline) {
                        return server.url("/");
                    }
                };
            }
        };
        connection.context.connListener = listener;
        connection.setResumeOnly(resumeOnly);
        return connection;
    }
}
