package com.limelight.utils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Cocoon Imago's side of the contracts (retroid-client's docs/CONTRACTS.md): its packages and Athena's intents. */
public final class Cocoon {
    /** Cocoon Imago (the patched Cocoon beside the official one), then the patched Cocoon of older installs. */
    public static final List<String> PACKAGES =
            Collections.unmodifiableList(Arrays.asList("rip.moth.cocoonshell.imago", "rip.moth.cocoonshell"));
    /** Broadcast: rescan and scrape the platform of a folder (SteamLibrarySync); nothing without the patch. */
    public static final String LIBRARY_CHANGED = "net.d3adb5.cocoon.action.LIBRARY_CHANGED";
    /** Activity: launch a game's .art as its tile would (CocoonLaunch), with this permission. */
    public static final String LAUNCH_GAME = "net.d3adb5.cocoon.action.LAUNCH_GAME";
    public static final String LAUNCH_GAME_PERMISSION = "net.d3adb5.cocoon.permission.LAUNCH_GAME";

    private Cocoon() {}
}
