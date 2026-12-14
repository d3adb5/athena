package com.limelight;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import com.limelight.R;
import com.limelight.stream.StreamRegistry;

/**
 * Keeps the process up while a stream runs, so another app in front doesn't get it cached and frozen:
 * the session stays connected in the background. Runs from connect to disconnect, and while a stream is suspended at
 * screen off (no connection, no wake lock: the task's process survives the night for the resume).
 */
public class StreamSessionService extends Service {
    private static final String CHANNEL_ID = "stream_session";
    private static final int NOTIFICATION_ID = 0x5e55;
    private static final String ACTION_DISCONNECT = "local.retroid.athena.action.DISCONNECT_STREAM";
    private static final String EXTRA_APP = "app";
    private static final String EXTRA_PC = "pc";
    private static StreamSessionService running;

    public static void start(Context context, String appName, String pcName) {
        Intent i = new Intent(context, StreamSessionService.class)
                .putExtra(EXTRA_APP, appName)
                .putExtra(EXTRA_PC, pcName);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i);
            }
            else {
                context.startService(i);
            }
        } catch (RuntimeException e) {
            // Not allowed from the background (Android 12+): the stream only loses its background keep-alive
            LimeLog.warning("Background session service not started: " + e);
        }
    }

    /** The running service's notification says the stream is suspended; false if it doesn't run. */
    public static boolean suspended(String appName, String pcName) {
        StreamSessionService service = running;
        if (service == null) {
            return false;
        }
        NotificationManager manager = (NotificationManager) service.getSystemService(NOTIFICATION_SERVICE);
        manager.notify(NOTIFICATION_ID, service.buildNotification(
                appName != null ? appName : service.getString(R.string.app_label),
                pcName != null ? pcName : "", true));
        return true;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = this;
    }

    @Override
    public void onDestroy() {
        if (running == this) {
            running = null;
        }
        super.onDestroy();
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, StreamSessionService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_DISCONNECT.equals(intent.getAction())) {
            StreamRegistry.Stream stream = StreamRegistry.current();
            if (stream != null) {
                stream.disconnect(); // onStartCommand runs on the main thread
            }
            else {
                stopSelf();
            }
            return START_NOT_STICKY;
        }

        String app = intent != null ? intent.getStringExtra(EXTRA_APP) : null;
        String pc = intent != null ? intent.getStringExtra(EXTRA_PC) : null;
        Notification notification = buildNotification(app != null ? app : getString(R.string.app_label),
                pc != null ? pc : "", false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        }
        else {
            startForeground(NOTIFICATION_ID, notification);
        }
        return START_NOT_STICKY;
    }

    private Notification buildNotification(String app, String pc, boolean suspended) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL_ID,
                    getString(R.string.background_session_channel), NotificationManager.IMPORTANCE_LOW));
        }

        int immutable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0;
        // Brings the running Game to the front; it ignores this intent's (missing) stream extras
        Intent back = new Intent(this, Game.class).putExtra(Game.EXTRA_RETURN_TO_STREAM, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent content = PendingIntent.getActivity(this, 0, back,
                PendingIntent.FLAG_UPDATE_CURRENT | immutable);
        PendingIntent disconnect = PendingIntent.getService(this, 1,
                new Intent(this, StreamSessionService.class).setAction(ACTION_DISCONNECT),
                PendingIntent.FLAG_UPDATE_CURRENT | immutable);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID);
        if (suspended) {
            builder.addAction(0, getString(R.string.suspend_continue), content);
        }
        return builder
                .setSmallIcon(R.drawable.app_icon)
                .setContentTitle(pc.isEmpty() ? app : getString(R.string.background_session_title, app, pc))
                .setContentText(getString(suspended ? R.string.suspend_notification_text
                        : R.string.background_session_text))
                .setContentIntent(content)
                .addAction(0, getString(R.string.background_session_disconnect), disconnect)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
