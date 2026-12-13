package com.limelight.utils;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import com.limelight.Game;
import com.limelight.LimeLog;
import com.limelight.nvstream.http.NvApp;

import java.util.List;

/**
 * Continues a game through Cocoon Imago (its patch "Launch a game for another app"): Cocoon launches the game's .art
 * as its tile would, so its tracking and activity log count the session. Cocoon sends {@code fallback} (the direct
 * resume) when it can't: no such game, its player still bound to another game, a failed launch.
 */
public final class CocoonLaunch {
    public static final String ACTION = "net.d3adb5.cocoon.action.LAUNCH_GAME";
    public static final String PERMISSION = "net.d3adb5.cocoon.permission.LAUNCH_GAME";
    // Cocoon Imago first, then the older patched Cocoon
    static final String[] COCOONS = {"rip.moth.cocoonshell.imago", "rip.moth.cocoonshell"};

    private CocoonLaunch() {}

    /**
     * Asks Cocoon to launch {@code app} of host {@code pcUuid}; true if Cocoon took it (the caller just finishes),
     * false if Athena should resume directly. {@code direct} is that resume's intent, Cocoon's fallback.
     */
    public static boolean start(Activity parent, String pcUuid, String pcName, List<NvApp> apps, NvApp app,
                                Intent direct) {
        Uri folder = SteamLibrarySync.folder(parent);
        if (folder == null || app == null
                || parent.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        String file = artFile(pcUuid, pcName, apps, app);
        Intent launch = request(parent, folder, file);
        if (launch == null) {
            return false;
        }
        int immutable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0;
        launch.putExtra("fallback", PendingIntent.getActivity(parent, 0,
                new Intent(direct).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | immutable));
        closeStaleGameTasks(parent);
        try {
            parent.startActivity(launch);
            LimeLog.info("Continuing " + file + " through " + launch.getPackage());
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            LimeLog.warning("Cocoon's launch refused: " + e);
            return false;
        }
    }

    /**
     * Cocoon refuses a launch while the player has a task it can't identify ("Player already running"): Game tasks
     * left in recents without a live stream (after a force-stop or a reboot) are removed first. Never the caller's
     * own task, never the stream's.
     */
    static void closeStaleGameTasks(Activity parent) {
        ActivityManager am = (ActivityManager) parent.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) {
            return;
        }
        Game live = Game.instance;
        int liveTask = live != null && live.holdsStream() ? live.getTaskId() : -1;
        try {
            for (ActivityManager.AppTask task : am.getAppTasks()) {
                ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                int id = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? info.taskId : info.persistentId;
                ComponentName base = info.baseIntent != null ? info.baseIntent.getComponent() : null;
                if (stale(id, base != null ? base.getClassName() : null, parent.getTaskId(), liveTask)) {
                    LimeLog.info("Removing a stale stream task before Cocoon's launch: " + id);
                    task.finishAndRemoveTask();
                }
            }
        } catch (RuntimeException e) {
            LimeLog.warning("Stale stream tasks: " + e);
        }
    }

    /** A task of Game that is neither the caller's nor the live stream's. */
    static boolean stale(int task, String baseClass, int callerTask, int liveTask) {
        return Game.class.getName().equals(baseClass) && task != callerTask && task != liveTask;
    }

    /** The .art the Steam library folder holds for it, else the name a manual export gives it (Cocoon checks). */
    static String artFile(String pcUuid, String pcName, List<NvApp> apps, NvApp app) {
        String file = SteamLibraryExport.fileFor(pcUuid, pcName, apps, app.getAppUUID());
        if (file != null) {
            return file;
        }
        String name = app.getAppName();
        return name == null || name.trim().isEmpty() ? null : name.trim() + SteamLibraryExport.EXTENSION;
    }

    /** Cocoon's launch request for {@code file} in {@code folder}, to the first Cocoon offering it; null if none. */
    static Intent request(Context context, Uri folder, String file) {
        if (folder == null || file == null) {
            return null;
        }
        PackageManager pm = context.getPackageManager();
        for (String cocoon : COCOONS) {
            Intent launch = new Intent(ACTION).setPackage(cocoon);
            if (pm.resolveActivity(launch, 0) != null) {
                return launch.putExtra("folder", folder.toString()).putExtra("path", file)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
        }
        return null;
    }
}
