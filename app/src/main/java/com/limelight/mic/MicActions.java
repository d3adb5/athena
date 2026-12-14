package com.limelight.mic;

import java.util.List;

/**
 * Retroid Tools' shortcut action API, version 3 (its SHORTCUT_ACTIONS.md): the keys for choices and ranges, the ids
 * of Athena's actions beside {@link MicToggle#ACTION_ID}, and the plain logic of their values.
 */
public final class MicActions {
    public static final int VERSION = 3;
    public static final String KEY_VERSION = "version";
    public static final String KEY_KIND = "kind";
    public static final String KIND_CHOICE = "choice";
    public static final String KIND_RANGE = "range";
    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_VALUE = "value";
    public static final String KEY_OPTIONS = "options";
    public static final String KEY_MIN = "min";
    public static final String KEY_MAX = "max";
    public static final String KEY_STEP = "step";
    public static final String KEY_UNIT = "unit";
    /** To Retroid Tools when a listed state changed other than by its RUN: it lists again. */
    public static final String CHANGED = "local.retroid.tools.action.SHORTCUT_ACTIONS_CHANGED";
    public static final String EXTRA_PACKAGE = "package";

    public static final String ECHO = "mic.echo";
    public static final String NOISE = "mic.noise";
    public static final String BOOST = "mic.boost";
    public static final String DEVICE = "mic.device";
    public static final String DISCONNECT = "stream.disconnect";
    public static final String PAUSE_AFTER = "stream.pause_after";
    public static final String SUSPEND = "stream.suspend";
    public static final String KEEP_BACKGROUND = "stream.keep_background";
    public static final String KEY_ON = "on";

    private MicActions() {}

    /** Ranges only for a LIST of version 3 or more: older ones would list it as an action that only fails. */
    public static boolean sendsRanges(int version) {
        return version >= VERSION;
    }

    /** The option to set: {@code wanted} if it is one, null if it isn't; absent, the one after {@code now}. */
    public static String pick(List<String> values, String now, String wanted, boolean hasWanted) {
        if (values.isEmpty()) {
            return null;
        }
        if (hasWanted) {
            return values.contains(wanted) ? wanted : null;
        }
        int i = values.indexOf(now);
        return values.get((i + 1) % values.size());
    }

    /** {@code value} within {@code min}..{@code max}. */
    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
