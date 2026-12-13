package com.limelight.suspend;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * Whether the host answers on its port: Android reports a Wi-Fi network (with an address) a moment before traffic
 * flows, and the first request then fails, costing a slow retry. Tries every interval until it connects, the time is
 * up or the wait is cancelled.
 */
public final class HostProbe {
    public interface Connector {
        /** Connects within {@code timeoutMs}; throws if it can't. */
        void connect(int timeoutMs) throws IOException;
    }

    public interface Cancelled {
        boolean now();
    }

    public static final long INTERVAL_MS = 250;
    public static final int CONNECT_TIMEOUT_MS = 500;
    public static final long LIMIT_MS = 20_000;

    private HostProbe() {}

    public static Connector tcp(String host, int port) {
        return timeoutMs -> {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(host, port), timeoutMs);
            }
        };
    }

    /** True once it connected; false when the time is up or cancelled (the caller connects anyway, or not). */
    public static boolean waitReachable(Connector connector, long intervalMs, long limitMs, Cancelled cancelled)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + limitMs;
        while (!cancelled.now()) {
            try {
                connector.connect(CONNECT_TIMEOUT_MS);
                return true;
            } catch (IOException | RuntimeException e) {
                if (System.currentTimeMillis() >= deadline) {
                    return false;
                }
            }
            Thread.sleep(intervalMs);
        }
        return false;
    }
}
