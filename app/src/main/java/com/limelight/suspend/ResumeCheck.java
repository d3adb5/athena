package com.limelight.suspend;

import java.util.Objects;

/** What a resume-only connection (a suspended stream coming back) does with the host's current game. */
public final class ResumeCheck {
    public enum Result { RESUME, GONE, OTHER }

    private ResumeCheck() {}

    /** A 503 to retry: the host is still admitting another client's stream (Sunshine, Ares and their forks). */
    public static boolean isHandshakePending(String hostMessage) {
        return hostMessage != null && hostMessage.contains("RTSP handshake");
    }

    /** {@code currentId} 0 and no {@code currentUuid}: nothing runs. Never launches or quits. */
    public static Result of(int currentId, String currentUuid, int appId, String appUuid) {
        boolean running = currentId != 0 || (currentUuid != null && !currentUuid.isEmpty());
        if (!running) {
            return Result.GONE;
        }
        boolean same = (currentId != 0 && currentId == appId)
                || (appUuid != null && !appUuid.isEmpty() && Objects.equals(currentUuid, appUuid));
        return same ? Result.RESUME : Result.OTHER;
    }
}
