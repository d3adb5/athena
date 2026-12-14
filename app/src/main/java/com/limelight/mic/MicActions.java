package com.limelight.mic;

/**
 * The ids of Athena's shortcut actions (retroid-client's docs/SHORTCUT_ACTIONS.md): saved with Retroid Tools'
 * shortcuts and named by its Athena submenu, so they never change.
 */
public final class MicActions {
    public static final String MIC = "mic";
    public static final String ECHO = "mic.echo";
    public static final String NOISE = "mic.noise";
    public static final String BOOST = "mic.boost";
    public static final String DEVICE = "mic.device";
    public static final String DISCONNECT = "stream.disconnect";
    public static final String PAUSE_AFTER = "stream.pause_after";
    public static final String SUSPEND = "stream.suspend";
    public static final String KEEP_BACKGROUND = "stream.keep_background";

    private MicActions() {}
}
