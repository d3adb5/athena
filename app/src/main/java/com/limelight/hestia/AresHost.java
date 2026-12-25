package com.limelight.hestia;

import android.content.Context;
import android.content.SharedPreferences;

import com.limelight.nvstream.http.NvHTTP;

import java.io.IOException;

/**
 * What one stream asks of a host beyond GameStream, by whether the host is of Ares' family: a stock host gets no
 * Hestia requests once connected, a short wait before, and is told of a missing microphone once.
 *
 * Hosts seen to be of the family are remembered, for launches that start before the first probe (a shortcut).
 */
public final class AresHost {
    static final int UNKNOWN_WAIT_MS = 1000;
    private static final String PREFS = "ares_hosts";

    private volatile boolean family;
    private boolean micMissingSaid;

    public AresHost(boolean known) {
        family = known;
    }

    public static boolean remembered(Context context, String uuid) {
        return uuid != null && prefs(context).getBoolean(uuid, false);
    }

    public static void remember(Context context, String uuid, boolean isFamily) {
        if (uuid == null || remembered(context, uuid) == isFamily) {
            return;
        }
        SharedPreferences.Editor editor = prefs(context).edit();
        if (isFamily) {
            editor.putBoolean(uuid, true);
        } else {
            editor.remove(uuid);
        }
        editor.apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean isFamily() {
        return family;
    }

    /** Asked before the launch: an unknown host gets {@link #UNKNOWN_WAIT_MS} to answer. */
    public HestiaCapabilities capabilities(NvHTTP http) throws IOException {
        return capabilities(http, family ? 0 : UNKNOWN_WAIT_MS);
    }

    /**
     * Asked before a launch that prepares no session, only of a host of the family: null for any other, or without an
     * answer within {@link #UNKNOWN_WAIT_MS} (the launch goes on then).
     */
    public HestiaCapabilities streamCheck(NvHTTP http) {
        try {
            return family ? capabilities(http, UNKNOWN_WAIT_MS) : null;
        } catch (IOException e) {
            return null;
        }
    }

    private HestiaCapabilities capabilities(NvHTTP http, int timeoutMs) throws IOException {
        HestiaCapabilities caps = http.getHestiaCapabilities(timeoutMs);
        family |= caps.isHermes();
        return caps;
    }

    /** Null, with nothing asked, unless the host is of the family. */
    public HestiaStreamInfo streamInfo(NvHTTP http) throws IOException {
        return family ? http.getHestiaStreamInfo() : null;
    }

    /** True once: the microphone starts again at every return to the stream. */
    public boolean sayMicMissing() {
        boolean say = !micMissingSaid;
        micMissingSaid = true;
        return say;
    }

    /** The user turned the microphone on: a missing one is said again, as the answer to that. */
    public void micTurnedOn() {
        micMissingSaid = false;
    }
}
