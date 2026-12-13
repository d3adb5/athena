package com.limelight.suspend;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;

import com.limelight.utils.StreamIdentity;

/**
 * The stream suspended at screen off (disconnected without quitting, the game left running on the host): which one,
 * and in which boot. Game resumes it when it comes back, recreated or restored after its process died.
 */
public final class SuspendedStream {
    private static final String PREFS = "suspended_stream";
    // A clock change may move "now" a little: a suspend this close to the boot counts as this boot
    private static final long BOOT_SLACK_MS = 60_000;

    public final String pcUuid;
    public final String pcName;
    public final String appUuid;
    public final int appId;
    public final String appName;
    public final long suspendedAt;
    /** Settings.Global.BOOT_COUNT at the suspend; -1 if unknown. */
    public final int bootCount;

    public SuspendedStream(String pcUuid, String pcName, String appUuid, int appId, String appName,
                           long suspendedAt, int bootCount) {
        this.pcUuid = pcUuid;
        this.pcName = pcName;
        this.appUuid = appUuid;
        this.appId = appId;
        this.appName = appName;
        this.suspendedAt = suspendedAt;
        this.bootCount = bootCount;
    }

    public static SuspendedStream now(Context context, String pcUuid, String pcName, String appUuid, int appId,
                                      String appName) {
        return new SuspendedStream(pcUuid, pcName, appUuid, appId, appName, System.currentTimeMillis(),
                bootCount(context));
    }

    public void save(Context context) {
        prefs(context).edit()
                .putString("pc_uuid", pcUuid).putString("pc_name", pcName)
                .putString("app_uuid", appUuid).putInt("app_id", appId).putString("app_name", appName)
                .putLong("at", suspendedAt).putInt("boot_count", bootCount)
                .apply();
    }

    /** The saved one, or null. */
    public static SuspendedStream load(Context context) {
        SharedPreferences p = prefs(context);
        if (!p.contains("pc_uuid")) {
            return null;
        }
        return new SuspendedStream(p.getString("pc_uuid", null), p.getString("pc_name", null),
                p.getString("app_uuid", null), p.getInt("app_id", 0), p.getString("app_name", null),
                p.getLong("at", 0), p.getInt("boot_count", -1));
    }

    public static void clear(Context context) {
        prefs(context).edit().clear().apply();
    }

    /** Whether a Game of this stream (pc, app) coming back in this boot should resume it. */
    public boolean resumes(Context context, String pc, String app, int id) {
        return pcUuid != null && StreamIdentity.same(pc, pcUuid, app, appUuid, id, appId)
                && sameBoot(bootCount, bootCount(context), suspendedAt,
                System.currentTimeMillis() - SystemClock.elapsedRealtime());
    }

    /** Boot counts decide when both are known; else whether the suspend came after this boot began. */
    static boolean sameBoot(int savedCount, int count, long suspendedAt, long bootStartedAt) {
        if (savedCount >= 0 && count >= 0) {
            return savedCount == count;
        }
        return suspendedAt >= bootStartedAt - BOOT_SLACK_MS;
    }

    private static int bootCount(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return -1;
        }
        return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
