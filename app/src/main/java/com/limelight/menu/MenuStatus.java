package com.limelight.menu;

import com.limelight.binding.video.StreamStats;

import java.util.Locale;

/** The numbers of the menu's status line. */
public final class MenuStatus {
    static final String UNKNOWN = "–";
    // No statistics for this long: no frame arrives (they are renewed by frames, once a second)
    static final long STALE_MS = 2500;

    private MenuStatus() {}

    /**
     * Frame rate, network latency (ms), decode time (ms), bitrate (Mbps).
     *
     * @param rttInfo MoonBridge.getEstimatedRttInfo(): the round trip in the upper half, negative if unknown
     */
    public static String[] numbers(Locale locale, StreamStats stats, long rttInfo, long now) {
        String network = rttInfo < 0 ? UNKNOWN : String.valueOf(rttInfo >> 32);
        if (stats == null) {
            return new String[]{UNKNOWN, network, UNKNOWN, UNKNOWN};
        }
        if (now - stats.time > STALE_MS) {
            return new String[]{"0", network, UNKNOWN, "0"};
        }
        return new String[]{
                String.format(locale, "%.1f", stats.fps),
                network,
                stats.decodeMs < 0 ? UNKNOWN : String.format(locale, "%.1f", stats.decodeMs),
                String.format(locale, stats.mbps < 9.95f ? "%.1f" : "%.0f", stats.mbps)};
    }
}
