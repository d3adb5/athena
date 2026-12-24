package com.limelight.binding.video;

/** The last statistics window as numbers, for what isn't the performance overlay. */
public final class StreamStats {
    public final long time;
    public final float fps;
    /** Negative: no frame to measure. */
    public final float decodeMs;
    /** The video as it arrives, without error correction and sound. */
    public final float mbps;

    public StreamStats(long time, float fps, float decodeMs, float mbps) {
        this.time = time;
        this.fps = fps;
        this.decodeMs = decodeMs;
        this.mbps = mbps;
    }

    /** Frame rate and decode time over both windows, as the overlay shows them; {@code bytes} are this window's. */
    static StreamStats of(VideoStats before, VideoStats window, long bytes, long now) {
        VideoStats both = new VideoStats();
        both.add(before);
        both.add(window);
        long elapsed = now - window.measurementStartTimestamp;
        return new StreamStats(now, both.getFps().totalFps,
                both.totalFramesReceived > 0 ? (float) both.decoderTimeMs / both.totalFramesReceived : -1,
                elapsed > 0 ? bytes * 8 / 1000f / elapsed : 0);
    }
}
