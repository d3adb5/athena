package com.limelight.stream;

/**
 * When the launch screen lifts: asked for every frame that arrives while it is up. An Ares host says whether it
 * holds the picture back (a blank one until the game's own window shows) and for how long at most; others don't.
 */
public final class LaunchCurtain {
    /** The host's states (athena-core LI_CURTAIN_*); NONE before it said anything, or a host without the message. */
    public static final int NONE = 0, HELD_BACK = 1, SHOWN = 2;
    /** Without the host's word, a frame this large is a real picture: blank ones are a few hundred bytes. */
    public static final int PICTURE_BYTES = 6000;
    /** Past the host's own limit by this much, its "shown" got lost. */
    public static final long HOST_LIMIT_SLACK_MS = 3000;
    /** The longest the screen stays over a stream that plays. */
    public static final long MAX_MS = 45000;

    private long firstFrameMs = -1;

    /** state: MoonBridge.getHostStreamCurtain(); bytes: the frame's size; nowMs: a monotonic clock. True = lift. */
    public boolean frame(int state, int bytes, long nowMs) {
        if (firstFrameMs < 0) {
            firstFrameMs = nowMs;
        }
        long shownFor = nowMs - firstFrameMs;
        switch (state & 0xff) {
            case SHOWN:
                return true;
            case HELD_BACK:
                int limitS = (state >>> 8) & 0xffff;
                return shownFor >= (limitS > 0 ? limitS * 1000L + HOST_LIMIT_SLACK_MS : MAX_MS);
            default:
                return bytes >= PICTURE_BYTES || shownFor >= MAX_MS;
        }
    }
}
