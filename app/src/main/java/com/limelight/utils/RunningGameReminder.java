package com.limelight.utils;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.net.Uri;

import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;

import java.io.StringReader;
import java.util.List;
import java.util.Objects;

/**
 * Starting a stream while the host still runs another game (left running by a suspended or ended stream, a power-off):
 * "<game> is still running": Continue <game> / Quit it and start <new> / Cancel.
 */
public final class RunningGameReminder {
    private RunningGameReminder() {}

    public static void show(Activity parent, String running, String next, Runnable onContinue,
                            Runnable onQuitAndStart, Runnable onCancel) {
        String[] items = {
                parent.getString(R.string.running_game_continue, running),
                parent.getString(R.string.running_game_quit_and_start, next),
                parent.getString(R.string.cancel)
        };
        Runnable[] actions = {onContinue, onQuitAndStart, onCancel};
        new AlertDialog.Builder(parent)
                .setTitle(parent.getString(R.string.running_game_title, running))
                .setItems(items, (dialog, which) -> {
                    if (actions[which] != null) {
                        actions[which].run();
                    }
                })
                .setOnCancelListener(dialog -> {
                    if (onCancel != null) {
                        onCancel.run();
                    }
                })
                .show();
    }

    /** The host's running app from its cached app list, by UUID or id; null if it isn't there. */
    public static NvApp runningApp(Context context, String pcUuid, int runningId, String runningUuid) {
        for (NvApp app : cachedApps(context, pcUuid)) {
            if ((runningUuid != null && !runningUuid.isEmpty() && Objects.equals(runningUuid, app.getAppUUID()))
                    || (runningId != 0 && runningId == app.getAppId())) {
                return app;
            }
        }
        return null;
    }

    /** {@code app}'s name, or "A game". */
    public static String name(Context context, NvApp app) {
        String name = app != null ? app.getAppName() : null;
        return name != null && !name.isEmpty() ? name : context.getString(R.string.running_game_unknown);
    }

    /**
     * Continue through Cocoon Imago, so its activity log counts the session. Not yet: Cocoon has no way in (a Morphe
     * patch "Launch a game for Athena" will add one); until then false, and the caller resumes directly.
     */
    public static boolean continueThroughCocoon(Activity parent, String pcUuid, String pcName, NvApp app) {
        // TODO(cocoon-launch): with the patch, start Cocoon's LaunchGame activity (platform athena, this .art) for
        // a result and return true when it resolves; fall back to the direct resume on RESULT_CANCELED.
        Uri folder = SteamLibrarySync.folder(parent);
        String file = folder == null || app == null ? null
                : SteamLibraryExport.fileFor(pcUuid, pcName, cachedApps(parent, pcUuid), app.getAppUUID());
        if (file != null) {
            LimeLog.info("Running game's .art: " + file + " in " + folder);
        }
        return false;
    }

    private static List<NvApp> cachedApps(Context context, String pcUuid) {
        try {
            String raw = CacheHelper.readInputStreamToString(
                    CacheHelper.openCacheFileForInput(context.getCacheDir(), "applist", pcUuid));
            return NvHTTP.getAppListByReader(new StringReader(raw));
        } catch (Exception e) {
            return java.util.Collections.emptyList();
        }
    }
}
