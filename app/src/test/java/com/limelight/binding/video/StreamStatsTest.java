package com.limelight.binding.video;

import static org.junit.Assert.assertEquals;

import android.os.SystemClock;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33})
public class StreamStatsTest {
    @Test
    public void ratesOverTheWindows() {
        SystemClock.setCurrentTimeMillis(10_000);
        long now = SystemClock.uptimeMillis();
        VideoStats before = window(now - 2000, 118, 200);
        VideoStats window = window(now - 1000, 122, 280);
        StreamStats stats = StreamStats.of(before, window, 6_000_000, now);
        assertEquals(now, stats.time);
        assertEquals(120f, stats.fps, .01f);
        assertEquals(2f, stats.decodeMs, .01f);
        assertEquals(48f, stats.mbps, .01f);
    }

    @Test
    public void noFramesIsNoDecodeTime() {
        long now = SystemClock.uptimeMillis();
        assertEquals(-1f, StreamStats.of(new VideoStats(), new VideoStats(), 0, now).decodeMs, 0f);
    }

    private static VideoStats window(long start, int frames, long decodeMs) {
        VideoStats stats = new VideoStats();
        stats.measurementStartTimestamp = start;
        stats.totalFrames = frames;
        stats.totalFramesReceived = frames;
        stats.decoderTimeMs = decodeMs;
        return stats;
    }
}
