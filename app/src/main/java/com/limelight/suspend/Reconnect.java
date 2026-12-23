package com.limelight.suspend;

import com.limelight.nvstream.jni.MoonBridge;

import java.util.ArrayDeque;

/**
 * Reconnecting by itself after a lost connection: which terminations are worth it, at most two attempts a minute, and
 * the attempt handed from the Game that lost its stream to the one recreated to resume it. Lives with the process: a
 * new process resumes without a time limit, as after a screen-off. Main thread; times are elapsedRealtime().
 */
public final class Reconnect {
    /** The process's own. */
    public static final Reconnect INSTANCE = new Reconnect();

    static final int MAX_ATTEMPTS = 2;
    static final long WINDOW_MS = 60_000;

    public static final class Attempt {
        /** The termination's error code, for the dialog if the host doesn't come back. */
        public final int errorCode;
        /** The host must answer by then. */
        public final long until;

        Attempt(int errorCode, long until) {
            this.errorCode = errorCode;
            this.until = until;
        }
    }

    private final ArrayDeque<Long> attempts = new ArrayDeque<>();
    private Attempt pending;

    /** Not when the host ended the stream, for a stream that never showed a frame (blocked ports, a host that can't
     *  encode: the dialog says which), nor for an error that a new connection only repeats. */
    public static boolean worthIt(int errorCode) {
        return errorCode != MoonBridge.ML_ERROR_GRACEFUL_TERMINATION
                && errorCode != MoonBridge.ML_ERROR_NO_VIDEO_TRAFFIC
                && errorCode != MoonBridge.ML_ERROR_NO_VIDEO_FRAME
                && errorCode != MoonBridge.ML_ERROR_UNEXPECTED_EARLY_TERMINATION
                && errorCode != MoonBridge.ML_ERROR_PROTECTED_CONTENT
                && errorCode != MoonBridge.ML_ERROR_FRAME_CONVERSION;
    }

    public boolean allowed(long now) {
        while (!attempts.isEmpty() && now - attempts.peek() >= WINDOW_MS) {
            attempts.remove();
        }
        return attempts.size() < MAX_ATTEMPTS;
    }

    public void begin(int errorCode, long now, int limitSec) {
        attempts.add(now);
        pending = new Attempt(errorCode, now + limitSec * 1000L);
    }

    /** The attempt this Game was recreated for, once; null for any other start. */
    public Attempt take() {
        Attempt attempt = pending;
        pending = null;
        return attempt;
    }
}
