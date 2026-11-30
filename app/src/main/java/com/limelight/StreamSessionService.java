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

/**
 * Keeps the process up while a stream runs, so another app in front doesn't get it cached and frozen:
 * the session stays connected in the background. Runs from connect to disconnect.
 */
public class StreamSessionService extends Service {
    private static final String CHANNEL_ID = "stream_session";
    private static final int NOTIFICATION_ID = 0x5e55;
    private static final String ACTION_DISCONNECT = "local.retroid.athena.action.DISCONNECT_STREAM";
    private static final String EXTRA_APP = "app";
    private static final String EXTRA_PC = "pc";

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

    public static void stop(Context context) {
        context.stopService(new Intent(context, StreamSessionService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_DISCONNECT.equals(intent.getAction())) {
            Game game = Game.instance;
            if (game != null) {
                game.runOnUiThread(game::disconnect);
            }
            else {
                stopSelf();
            }
            return START_NOT_STICKY;
        }

        String app = intent != null ? intent.getStringExtra(EXTRA_APP) : null;
        String pc = intent != null ? intent.getStringExtra(EXTRA_PC) : null;
        Notification notification = buildNotification(app != null ? app : getString(R.string.app_label),
                pc != null ? pc : "");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        }
        else {
            startForeground(NOTIFICATION_ID, notification);
        }
        return START_NOT_STICKY;
    }

    private Notification buildNotification(String app, String pc) {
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

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.app_icon)
                .setContentTitle(pc.isEmpty() ? app : getString(R.string.background_session_title, app, pc))
                .setContentText(getString(R.string.background_session_text))
                .setContentIntent(content)
                .addAction(0, getString(R.string.background_session_disconnect), disconnect)
                .setOngoing(true)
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
