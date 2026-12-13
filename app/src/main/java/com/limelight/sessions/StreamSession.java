package com.limelight.sessions;

import android.os.Bundle;

/** The `stream` session's state (SESSIONS.md, kind `stream`): host label and game title, never an address. */
public final class StreamSession {
    public static final String ID = "stream";
    public static final String STARTING = "starting";
    public static final String ACTIVE = "active";
    public static final String PAUSED = "paused";
    public static final String SUSPENDED = "suspended";
    private static final int MAX_TITLE = 80;

    private StreamSession() {}

    /** The complete state; null strings and a zero fps are left out (unknown). */
    public static Bundle state(String state, String host, String game, float fps, boolean mic, boolean background,
                               boolean pip) {
        Bundle b = new Bundle();
        b.putString("kind", "stream");
        b.putString("state", state);
        if (game != null && !game.isEmpty()) {
            b.putString("title", game.length() > MAX_TITLE ? game.substring(0, MAX_TITLE) : game);
            b.putString("app", game);
        }
        if (host != null && !host.isEmpty()) {
            b.putString("host", host);
        }
        if (fps > 0) {
            b.putFloat("fps", fps);
        }
        b.putString("mic", mic ? "on" : "off");
        b.putBoolean("background", background);
        b.putBoolean("pip", pip);
        return b;
    }
}
