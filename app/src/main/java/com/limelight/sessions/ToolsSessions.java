package com.limelight.sessions;

import android.content.BroadcastReceiver;
import android.content.ContentProviderClient;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;

import androidx.core.content.ContextCompat;

import com.limelight.LimeLog;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tells Retroid Tools what runs here (its SESSIONS.md, after its sample ExampleSessions): one sending thread keeps
 * calls in order; open sessions are sent again on its RESYNC or when its process dies. Without Retroid Tools, or while
 * it isn't listening, every call is dropped: nothing waits for it.
 */
public final class ToolsSessions {
    private static final String AUTHORITY = "local.retroid.tools.sessions";
    private static final String ACTION_RESYNC = "local.retroid.tools.action.SESSIONS_RESYNC";
    private static final String PERMISSION_HOST = "local.retroid.tools.permission.SESSIONS_HOST";
    private static final int VERSION = 1;

    private static ToolsSessions instance;

    private final Context app;
    private final ExecutorService sender = Executors.newSingleThreadExecutor();
    // This process's token: Retroid Tools closes our sessions when it dies
    private final Binder token = new Binder();
    // Sender thread only
    private final Map<String, Bundle> open = new LinkedHashMap<>();
    private long seq;
    private IBinder toolsToken;
    private boolean listening;

    private final IBinder.DeathRecipient toolsDied = () -> sender.execute(() -> {
        toolsToken = null;
        resendAll("Retroid Tools' process died");
    });

    private final BroadcastReceiver resync = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            sender.execute(() -> resendAll("asked by Retroid Tools"));
        }
    };

    private ToolsSessions(Context context) {
        app = context.getApplicationContext();
    }

    public static synchronized ToolsSessions get(Context context) {
        if (instance == null) {
            instance = new ToolsSessions(context);
        }
        return instance;
    }

    /** Opens session {@code id}, or replaces its whole state. */
    public void set(String id, Bundle state) {
        Bundle copy = new Bundle(state);
        sender.execute(() -> {
            open.put(id, copy);
            listen();
            send("set", id, copy);
        });
    }

    public void close(String id) {
        sender.execute(() -> {
            if (open.remove(id) != null) {
                send("close", id, new Bundle());
            }
            listen();
        });
    }

    private void resendAll(String why) {
        if (!open.isEmpty()) {
            LimeLog.info("Sessions: " + why + ", sending " + open.size() + " again");
        }
        for (Map.Entry<String, Bundle> e : open.entrySet()) {
            send("set", e.getKey(), e.getValue());
        }
    }

    // RESYNC only while a session is open: registered in code, so it never starts this process
    private void listen() {
        boolean want = !open.isEmpty();
        if (want == listening) {
            return;
        }
        if (want) {
            ContextCompat.registerReceiver(app, resync, new IntentFilter(ACTION_RESYNC), PERMISSION_HOST, null,
                    ContextCompat.RECEIVER_EXPORTED);
        } else {
            app.unregisterReceiver(resync);
        }
        listening = want;
    }

    private void send(String method, String id, Bundle extras) {
        Bundle call = new Bundle(extras);
        call.putInt("version", VERSION);
        call.putLong("seq", ++seq);
        call.putBinder("token", token);
        ContentProviderClient client;
        try {
            // Unstable: Retroid Tools dying mid-call must not take Athena down. Null: not installed or not listening.
            client = app.getContentResolver().acquireUnstableContentProviderClient(AUTHORITY);
        } catch (SecurityException e) {
            return;
        }
        if (client == null) {
            return;
        }
        try {
            Bundle reply = client.call(method, id, call);
            if (reply != null && !reply.getBoolean("ok")) {
                LimeLog.warning("Sessions: " + method + " " + id + " refused: " + reply.getString("error"));
            }
            watch(reply == null ? null : reply.getBinder("token"));
        } catch (RemoteException | RuntimeException e) {
            LimeLog.warning("Sessions: " + method + " " + id + ": " + e);
        } finally {
            client.close();
        }
    }

    private void watch(IBinder tools) {
        if (tools == null || tools == toolsToken) {
            return;
        }
        if (toolsToken != null) {
            toolsToken.unlinkToDeath(toolsDied, 0);
        }
        try {
            tools.linkToDeath(toolsDied, 0);
            toolsToken = tools;
        } catch (RemoteException e) {
            toolsToken = null; // already gone: its restart asks for our sessions
        }
    }
}
