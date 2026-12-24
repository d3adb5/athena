package com.limelight.lists;

import android.content.Context;
import android.os.SystemClock;

import com.limelight.R;
import com.limelight.hestia.HestiaHostStatus;
import com.limelight.hestia.HestiaStatusUi;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.utils.RunningGameReminder;

import java.util.HashMap;
import java.util.Map;

/** The line under a host's name: what it plays, whether it is ready, asleep or needs a look. */
public final class HostLine {
    enum Kind { REFRESHING, ASLEEP, NOT_PAIRED, TROUBLE, PLAYING, READY }

    // The name comes from the host's app list in a file, and the hosts are redrawn with every poll
    private static final long ASK_AGAIN_MS = 10_000;
    private static final Map<String, String> names = new HashMap<>();
    private static final Map<String, Long> missing = new HashMap<>();

    private HostLine() {}

    static Kind of(ComputerDetails.State state, boolean paired, boolean trouble, int runningGameId) {
        if (state == ComputerDetails.State.UNKNOWN) {
            return Kind.REFRESHING;
        }
        if (state == ComputerDetails.State.OFFLINE) {
            return Kind.ASLEEP;
        }
        if (!paired) {
            return Kind.NOT_PAIRED;
        }
        return trouble ? Kind.TROUBLE : runningGameId != 0 ? Kind.PLAYING : Kind.READY;
    }

    /** Ares says something is wrong: its line and its badge on the host's picture. */
    public static boolean trouble(ComputerDetails host) {
        return HestiaStatusUi.shouldShow(host) && host.hestiaStatus != null
                && (host.hestiaStatus.getLevel() == HestiaHostStatus.Level.ERROR
                || host.hestiaStatus.getLevel() == HestiaHostStatus.Level.WARNING);
    }

    public static String text(Context context, ComputerDetails host) {
        switch (of(host.state, host.pairState == PairingManager.PairState.PAIRED, trouble(host),
                host.runningGameId)) {
            case REFRESHING:
                return context.getString(R.string.pcview_menu_header_unknown);
            case ASLEEP:
                return context.getString(R.string.host_asleep);
            case NOT_PAIRED:
                return context.getString(R.string.host_not_paired);
            case TROUBLE:
                return HestiaStatusUi.badgeLabel(context, host.hestiaStatus);
            case PLAYING:
                String name = runningName(context, host);
                return name == null ? context.getString(R.string.host_playing_unknown)
                        : context.getString(R.string.host_playing, name);
            default:
                return context.getString(R.string.host_ready);
        }
    }

    private static String runningName(Context context, ComputerDetails host) {
        String key = host.uuid + '/' + host.runningGameId;
        String name = names.get(key);
        long now = SystemClock.elapsedRealtime();
        Long asked = missing.get(key);
        if (name == null && (asked == null || now - asked > ASK_AGAIN_MS)) {
            NvApp app = RunningGameReminder.runningApp(context, host.uuid, host.runningGameId, null);
            name = app == null ? null : app.getAppName();
            if (name == null || name.isEmpty()) {
                missing.put(key, now);
                return null;
            }
            names.put(key, name);
        }
        return name;
    }
}
