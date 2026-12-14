package com.limelight.utils;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;

import java.util.Collections;
import java.util.List;

/** This app's own tasks in recents. */
public final class Tasks {
    private Tasks() {}

    /** Every task of this app (none if the system won't say). */
    public static List<ActivityManager.AppTask> all(Context context) {
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        return am == null ? Collections.emptyList() : am.getAppTasks();
    }

    /** This app's task {@code taskId}, or null. */
    public static ActivityManager.AppTask find(Context context, int taskId) {
        for (ActivityManager.AppTask task : all(context)) {
            if (id(task.getTaskInfo()) == taskId) {
                return task;
            }
        }
        return null;
    }

    /** A task's id as Activity.getTaskId() gives it. */
    public static int id(ActivityManager.RecentTaskInfo info) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? info.taskId : info.persistentId;
    }
}
