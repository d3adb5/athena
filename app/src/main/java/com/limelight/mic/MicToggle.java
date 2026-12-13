package com.limelight.mic;

/**
 * Turning the microphone stream on and off (the setting checkbox_enable_microphone) from outside the settings: the
 * stream's menu and Retroid Tools (its shortcut action API, SHORTCUT_ACTIONS.md there, version 2: toggle states).
 * Plain logic; {@link MicSetting} applies it.
 */
public final class MicToggle {
    public static final String PREF = "checkbox_enable_microphone";

    // Retroid Tools' shortcut action protocol.
    public static final String SERVICE_ACTION = "local.retroid.tools.action.SHORTCUT_ACTIONS";
    public static final int MSG_LIST = 1;
    public static final int MSG_RUN = 2;
    public static final int MSG_ACTIONS = 100;
    public static final int MSG_DONE = 101;
    public static final String KEY_ACTIONS = "actions";
    public static final String KEY_ID = "id";
    public static final String KEY_LABEL = "label";
    public static final String KEY_SUMMARY = "summary";
    public static final String KEY_OK = "ok";
    public static final String KEY_MESSAGE = "message";
    public static final String KEY_ON = "on";
    public static final String ACTION_ID = "mic";

    // Told to Retroid Tools on every change, so its switch shows the state without waking Athena.
    public static final String TOOLS_PACKAGE = "local.retroid.tools";
    public static final String BROADCAST = "local.retroid.tools.action.ATHENA_MIC";
    public static final String PERMISSION = "local.retroid.tools.permission.ATHENA_MIC";

    private MicToggle() {}

    /**
     * The state after a request: {@code wanted}, or the other one when null. Null if refused: on needs the
     * RECORD_AUDIO permission, which only the settings can ask for.
     */
    public static Boolean decide(boolean now, Boolean wanted, boolean permission) {
        boolean on = wanted != null ? wanted : !now;
        return on && !permission ? null : on;
    }

    /**
     * Whether a stream sets up the microphone channel with the host: when it's on, and also when it's off but the
     * permission was granted (it was on once), so turning it on mid-stream works. Nothing is sent while off.
     */
    public static boolean negotiate(boolean on, boolean permission) {
        return on || permission;
    }
}
