package com.limelight.suspend;

import android.content.Intent;

import com.limelight.nvstream.StreamConfiguration;
import com.limelight.stream.StreamLifecycle.Start;

/**
 * A stream's card in recents outlives its process and the stream itself. Opening it isn't asking for the game again:
 * such a Game only resumes what the host still runs, it never launches or quits anything there.
 */
public final class OldCard {
    private OldCard() {}

    // "Start it" was pressed: the Game recreated next asks for the game afresh. Lost with the process, as it must be.
    private static boolean startAsked;

    public static void askStart() {
        startAsked = true;
    }

    /** Once: whether the Game now being created is the one "Start it" asked for. */
    public static boolean takeStartAsked() {
        boolean asked = startAsked;
        startAsked = false;
        return asked;
    }

    /**
     * How a Game being created starts. It comes from its card when Android restored it, or started it over from
     * recents with no state left (a crash, a force-stop, a reboot).
     *
     * @param suspended SuspendedStream's record is this stream's, from this boot
     */
    public static Start start(boolean restored, int intentFlags, int appId, boolean suspended) {
        if (!restored && (intentFlags & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            return Start.FRESH;
        }
        if (suspended) {
            return Start.SUSPENDED;
        }
        // Android keeps no extras over a reboot: such a card names no app, Game closes by itself
        return appId != StreamConfiguration.INVALID_APP_ID ? Start.OLD_CARD : Start.FRESH;
    }
}
