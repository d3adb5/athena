package com.limelight.mic;

/**
 * Turning the microphone stream on and off (the setting checkbox_enable_microphone) from outside the settings: the
 * stream's menu and Retroid Tools (its shortcut action {@link MicActions#MIC}). Plain logic; {@link MicSetting}
 * applies it.
 */
public final class MicToggle {
    // Told to Retroid Tools on every change, so its switch shows the state without waking Athena.
    public static final String BROADCAST = "local.retroid.tools.action.ATHENA_MIC";
    public static final String PERMISSION = "local.retroid.tools.permission.ATHENA_MIC";
    public static final String EXTRA_ON = "on";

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
