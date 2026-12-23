package com.limelight.binding.video;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.junit.Test;

public class ParkGateTest {
    // Blocked in wait() with no timeout: WAITING, never TIMED_WAITING
    private static void awaitUntimed(Thread thread) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (thread.getState() != Thread.State.WAITING && System.nanoTime() < end) {
            Thread.sleep(1);
        }
        assertEquals(Thread.State.WAITING, thread.getState());
    }

    @Test(timeout = 30000)
    public void twentyParksWaitUntimedAndResume() throws Exception {
        ParkGate gate = new ParkGate();
        Semaphore go = new Semaphore(0);
        Semaphore resumed = new Semaphore(0);
        Thread renderer = new Thread(() -> {
            try {
                for (int i = 0; i < 20; i++) {
                    go.acquireUninterruptibly();
                    gate.await();
                    resumed.release();
                }
            } catch (InterruptedException ignored) {
            }
        });
        renderer.start();
        for (int i = 0; i < 20; i++) {
            gate.park();
            go.release();
            // The semaphore parks untimed too: wait until the permit is taken
            while (go.availablePermits() > 0) {
                Thread.sleep(1);
            }
            awaitUntimed(renderer);
            assertEquals(0, resumed.availablePermits());
            gate.unpark();
            resumed.acquire();
        }
        renderer.join();
    }

    @Test(timeout = 30000)
    public void stopReleasesAParkedThread() throws Exception {
        ParkGate gate = new ParkGate();
        gate.park();
        Thread renderer = new Thread(() -> {
            try {
                gate.await();
            } catch (InterruptedException ignored) {
            }
        });
        renderer.start();
        awaitUntimed(renderer);
        gate.stop();
        renderer.join(5000);
        assertFalse(renderer.isAlive());
    }
}
