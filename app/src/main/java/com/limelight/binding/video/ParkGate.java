package com.limelight.binding.video;

// The decoder's parked state: its output thread waits here without a timer until unpark() or stop()
final class ParkGate {
    private volatile boolean parked;
    private boolean stopped;

    boolean parked() {
        return parked;
    }

    synchronized void park() {
        parked = true;
    }

    synchronized void unpark() {
        parked = false;
        notifyAll();
    }

    // For good: nobody waits any more
    synchronized void stop() {
        stopped = true;
        notifyAll();
    }

    synchronized void await() throws InterruptedException {
        while (parked && !stopped) {
            wait();
        }
    }
}
