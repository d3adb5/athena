package com.limelight.nvstream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.R;
import com.limelight.nvstream.av.audio.AudioRenderer;
import com.limelight.nvstream.av.video.VideoDecoderRenderer;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.LimelightCryptoProvider;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.shadows.ShadowMoonBridge;
import com.limelight.suspend.ResumeCheck;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

import okhttp3.Protocol;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/** What a connection asks of the host: a resume-only one (a suspended stream, an old card) never /launch or /cancel. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class NvConnectionResumeOnlyTest {
    private static final int APP = 7;
    private static final String APP_UUID = "app-uuid";

    private final Context context = ApplicationProvider.getApplicationContext();
    private final MockWebServer server = new MockWebServer();
    private final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    private final List<String> messages = Collections.synchronizedList(new ArrayList<>());
    private X509Certificate cert;
    private LimelightCryptoProvider crypto;
    private volatile String serverInfo;
    private volatile int resumeCode = 200;
    private boolean keepOtherGame;
    private ResumeCheck.Result refused;

    @Before
    public void setUp() throws Exception {
        ShadowMoonBridge.reset();
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keys = generator.generateKeyPair();
        X500Name name = new X500Name("CN=host");
        long now = System.currentTimeMillis();
        cert = new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(name, BigInteger.ONE,
                new Date(now - 86_400_000L), new Date(now + 86_400_000L), name, keys.getPublic())
                .build(new JcaContentSignerBuilder("SHA256withRSA").build(keys.getPrivate())));
        crypto = mock(LimelightCryptoProvider.class);
        doAnswer(i -> cert).when(crypto).getClientCertificate();
        doAnswer(i -> keys.getPrivate()).when(crypto).getClientPrivateKey();

        KeyStore store = KeyStore.getInstance("PKCS12");
        store.load(null, null);
        store.setKeyEntry("host", keys.getPrivate(), new char[0], new X509Certificate[] {cert});
        KeyManagerFactory managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        managers.init(store, new char[0]);
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(managers.getKeyManagers(), null, null);
        server.setProtocols(Collections.singletonList(Protocol.HTTP_1_1)); // as the hosts
        server.useHttps(tls.getSocketFactory(), false);
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                String path = request.getRequestUrl().encodedPath();
                asked.add(path);
                switch (path) {
                    case "/serverinfo": return ok(serverInfo);
                    case "/resume":
                        if (resumeCode == 503) {
                            serverInfo = info(0, ""); // the code alone no longer says gone: the host is asked again
                        }
                        return resumeCode == 200 ? ok(root("<resume>1</resume>"))
                                : new MockResponse().setResponseCode(resumeCode);
                    case "/launch": return ok(root("<gamesession>1</gamesession>"));
                    case "/cancel":
                        serverInfo = info(0, "");
                        return ok(root("<cancel>1</cancel>"));
                    default: return new MockResponse().setResponseCode(404);
                }
            }
        });
        server.start();
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void resumesTheGameThatStillRuns() throws Exception {
        assertTrue(connect(true, info(APP, APP_UUID)));
        assertEquals(Arrays.asList("/serverinfo", "/resume"), asked);
    }

    @Test
    public void aGoneGameIsNotLaunched() throws Exception {
        connectRefused(info(0, ""), R.string.suspend_game_gone);
        assertEquals(Collections.singletonList("/serverinfo"), asked);
    }

    @Test
    public void anotherGameIsNotQuit() throws Exception {
        connectRefused(info(9, "other-uuid"), R.string.suspend_other_game);
        assertEquals(Collections.singletonList("/serverinfo"), asked);
    }

    @Test
    public void aGameGoneAtTheResumeIsNotLaunched() throws Exception {
        resumeCode = 503;
        connectRefused(info(APP, APP_UUID), R.string.suspend_game_gone);
        assertEquals(Arrays.asList("/serverinfo", "/resume", "/serverinfo"), asked);
    }

    @Test
    public void aGameAnotherDevicePlaysIsLeftToIt() throws Exception {
        resumeCode = 470;
        connectRefused(info(APP, APP_UUID), R.string.suspend_other_game);
        assertEquals(Arrays.asList("/serverinfo", "/resume"), asked);
    }

    // The same host, asked by a plain launch: the requests above would show here
    @Test
    public void aPlainLaunchLaunchesAndQuits() throws Exception {
        assertTrue(connect(false, info(0, "")));
        assertEquals(Arrays.asList("/serverinfo", "/launch"), asked);
        asked.clear();
        assertTrue(connect(false, info(9, "other-uuid")));
        assertEquals(Arrays.asList("/serverinfo", "/cancel", "/serverinfo", "/launch"), asked);
    }

    @Test
    public void whatRefusedAResumeIsToldApart() throws Exception {
        connectRefused(info(0, ""), R.string.suspend_game_gone);
        assertEquals(ResumeCheck.Result.GONE, refused);
        messages.clear();
        connectRefused(info(9, "other-uuid"), R.string.suspend_other_game);
        assertEquals(ResumeCheck.Result.OTHER, refused);
    }

    // "Start it": a launch, unless another game has started since it was offered
    @Test
    public void aStartThatKeepsOtherGamesNeverQuitsOne() throws Exception {
        keepOtherGame = true;
        assertTrue(connect(false, info(0, "")));
        assertEquals(Arrays.asList("/serverinfo", "/launch"), asked);
        asked.clear();
        assertEquals(false, connect(false, info(9, "other-uuid")));
        assertEquals(Collections.singletonList("/serverinfo"), asked);
        assertEquals(ResumeCheck.Result.OTHER, refused);
    }

    private void connectRefused(String info, int message) throws Exception {
        assertEquals(false, connect(true, info));
        assertEquals(Collections.singletonList(context.getString(message, "Game")), messages);
    }

    // Whether the app stage completed; false once it failed
    private boolean connect(boolean resumeOnly, String info) throws Exception {
        serverInfo = info;
        StreamConfiguration config = new StreamConfiguration.Builder()
                .setApp(new NvApp("Game", APP_UUID, APP, false))
                .setAudioConfiguration(new MoonBridge.AudioConfiguration(2, 0x3))
                .setRemoteConfiguration(StreamConfiguration.STREAM_CFG_LOCAL)
                .setResolution(1280, 720)
                .build();
        NvConnection conn = new NvConnection(context,
                new ComputerDetails.AddressTuple("127.0.0.1", server.getPort()), server.getPort(), "test-client", config,
                crypto, cert);
        conn.setResumeOnly(resumeOnly);
        conn.setKeepOtherGame(keepOtherGame);
        CountDownLatch over = new CountDownLatch(1);
        boolean[] completed = new boolean[1];
        NvConnectionListener listener = mock(NvConnectionListener.class);
        doAnswer(i -> messages.add(i.getArgument(0))).when(listener).displayMessage(any());
        doAnswer(i -> {
            completed[0] = true;
            over.countDown();
            return null;
        }).when(listener).stageComplete(any());
        doAnswer(i -> {
            over.countDown();
            return false;
        }).when(listener).stageFailed(any(), anyInt(), anyInt());
        conn.start(mock(AudioRenderer.class), mock(VideoDecoderRenderer.class), listener);
        assertTrue("no answer: " + asked + messages, over.await(20, TimeUnit.SECONDS));
        refused = conn.refusedGame();
        if (completed[0]) {
            conn.stop(); // gives the connection slot back
        }
        return completed[0];
    }

    private static String info(int currentGame, String currentUuid) {
        return root("<hostname>host</hostname><uniqueid>host-uuid</uniqueid><appversion>7.1.431.-1</appversion>"
                + "<GfeVersion>3.23.0.74</GfeVersion><PairStatus>1</PairStatus>"
                + "<ServerCodecModeSupport>1</ServerCodecModeSupport><currentgame>" + currentGame + "</currentgame>"
                + "<currentgameuuid>" + currentUuid + "</currentgameuuid><state>SUNSHINE_SERVER_"
                + (currentGame != 0 ? "BUSY" : "FREE") + "</state>");
    }

    private static String root(String body) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?><root status_code=\"200\">" + body + "</root>";
    }

    private static MockResponse ok(String body) {
        return new MockResponse().setBody(body);
    }
}
