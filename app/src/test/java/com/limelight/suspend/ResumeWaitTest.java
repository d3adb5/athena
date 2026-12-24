package com.limelight.suspend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.app.Activity;
import android.content.Intent;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;

import com.limelight.Game;
import com.limelight.stream.StreamLifecycle;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ResumeWaitTest {
    private final AtomicInteger ready = new AtomicInteger();
    private final AtomicInteger late = new AtomicInteger();
    private ServerSocket host;
    private Activity activity;
    private ResumeWait wait;

    @Before
    public void setUp() throws Exception {
        host = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
        activity = Robolectric.buildActivity(Activity.class, new Intent().putExtra(Game.EXTRA_HOST, "127.0.0.1")
                .putExtra(Game.EXTRA_PORT, host.getLocalPort())).setup().get();
        StreamLifecycle lifecycle = mock(StreamLifecycle.class);
        when(lifecycle.waitingForNetwork()).thenReturn(true);
        wait = new ResumeWait(activity, lifecycle, ready::incrementAndGet);
    }

    @After
    public void tearDown() throws Exception {
        host.close();
    }

    private void waitForHost() throws Exception {
        wait.waitForHost(SystemClock.elapsedRealtime() + 30_000, late::incrementAndGet);
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.getName().equals("HostProbe")) {
                thread.join(5000);
            }
        }
    }

    private static void pass(long ms) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    @Test
    public void theHostAnswers() throws Exception {
        waitForHost();
        pass(100);
        assertEquals(1, ready.get());
    }

    @Test
    public void anAnswerAfterItWasCancelledStartsNothing() throws Exception {
        waitForHost();
        wait.cancel();
        pass(60_000);
        assertEquals(0, ready.get());
        assertEquals(0, late.get());
    }

    @Test
    public void bLeaves_notOneHeldFromBefore() throws Exception {
        long before = SystemClock.uptimeMillis();
        waitForHost();
        pass(2000);
        assertTrue(wait.takesKey(new KeyEvent(before, before, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_B, 0)));
        assertFalse(activity.isFinishing());
        long now = SystemClock.uptimeMillis();
        assertTrue(wait.takesKey(new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_B, 0)));
        assertTrue(activity.isFinishing());
    }
}
