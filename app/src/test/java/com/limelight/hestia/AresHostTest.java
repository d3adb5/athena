package com.limelight.hestia;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;

import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.LimelightCryptoProvider;
import com.limelight.nvstream.http.NvHTTP;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.security.cert.X509Certificate;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.SocketPolicy;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class AresHostTest {
    private static final String ARES = "{\"ok\":true,\"server_name\":\"Ares\"}";
    private static final String INFO = "{\"ok\":true,\"readiness\":{\"ok\":true,\"capture\":\"kms\"}}";

    private final MockWebServer server = new MockWebServer();

    @Before
    public void setUp() throws IOException {
        server.start();
    }

    @After
    public void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    public void aStockHostGetsNoHestiaRequestAfterConnecting() throws Exception {
        assertNull(new AresHost(false).streamInfo(http()));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    public void aStockHostIsAskedOnlyForCapabilitiesBeforeTheLaunch() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(404));
        AresHost host = new AresHost(false);
        assertFalse(host.capabilities(http()).isHermes());
        assertNull(host.streamInfo(http()));
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void aKnownHostIsAskedForStreamInfo() throws Exception {
        server.enqueue(new MockResponse().setBody(INFO));
        assertNotNull(new AresHost(true).streamInfo(http()));
    }

    @Test
    public void capabilitiesMakeAnUnknownHostKnown() throws Exception {
        server.enqueue(new MockResponse().setBody(ARES));
        server.enqueue(new MockResponse().setBody(INFO));
        AresHost host = new AresHost(false);
        host.capabilities(http());
        assertTrue(host.isFamily());
        assertNotNull(host.streamInfo(http()));
    }

    @Test
    public void anUnknownHostIsNotWaitedForLong() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
        NvHTTP http = http();
        long start = System.nanoTime();
        assertThrows(IOException.class, () -> new AresHost(false).capabilities(http));
        long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        assertTrue(ms + " ms", ms >= AresHost.UNKNOWN_WAIT_MS - 100 && ms < 2500);
    }

    @Test
    public void aKnownHostKeepsTheUsualTimeouts() throws Exception {
        server.enqueue(new MockResponse().setBody(ARES).setHeadersDelay(1500, TimeUnit.MILLISECONDS));
        assertTrue(new AresHost(true).capabilities(http()).isHermes());
    }

    @Test
    public void theMissingMicrophoneIsSaidOnceOverThreeReturns() {
        AresHost host = new AresHost(false);
        assertTrue(host.sayMicMissing()); // the start
        for (int i = 0; i < 3; i++) {
            assertFalse(host.sayMicMissing());
        }
    }

    @Test
    public void turningTheMicrophoneOnSaysItAgainOnce() {
        AresHost host = new AresHost(false);
        assertTrue(host.sayMicMissing());
        host.micTurnedOn();
        assertTrue(host.sayMicMissing());
        assertFalse(host.sayMicMissing()); // the next return from the background
    }

    @Test
    public void hostsOfTheFamilyAreRemembered() {
        android.content.Context context = RuntimeEnvironment.getApplication();
        assertFalse(AresHost.remembered(context, "a"));
        AresHost.remember(context, "a", true);
        assertTrue(AresHost.remembered(context, "a"));
        assertFalse(AresHost.remembered(context, "b"));
        AresHost.remember(context, "a", false);
        assertFalse(AresHost.remembered(context, "a"));
        assertFalse(AresHost.remembered(context, null));
    }

    // The Hestia API served in the clear by the mock server
    private NvHTTP http() throws IOException {
        ComputerDetails.AddressTuple address = new ComputerDetails.AddressTuple("127.0.0.1", server.getPort());
        return new NvHTTP(address, 0, "test-client", mock(X509Certificate.class),
                mock(LimelightCryptoProvider.class)) {
            @Override
            protected HttpUrl getHestiaBaseUrl() {
                return server.url("/");
            }
        };
    }
}
