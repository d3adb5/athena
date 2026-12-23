package com.limelight.suspend;

import static com.limelight.Game.EXTRA_HOST;
import static com.limelight.Game.EXTRA_PORT;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;

import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.stream.StreamLifecycle;

/** Game's wait before a resume: a network, then the host's port, with the curtain's text and B to leave meanwhile. */
public final class ResumeWait {
    private final Activity activity;
    private final StreamLifecycle lifecycle;
    // On the main thread, once the host was reached or its time is up
    private final Runnable networkReady;
    private NetworkWait networkWait;

    public ResumeWait(Activity activity, StreamLifecycle lifecycle, Runnable networkReady) {
        this.activity = activity;
        this.lifecycle = lifecycle;
        this.networkReady = networkReady;
    }

    public void waitForNetwork() {
        networkWait = new NetworkWait(activity);
        if (networkWait.ready()) {
            networkWait = null;
            probeHost();
            return;
        }
        showCurtainText(activity.getString(R.string.suspend_waiting_wifi));
        networkWait.start(this::probeHost);
    }

    // A network is up, but traffic may not flow yet: connect to the host's port every 250 ms before the resume
    private void probeHost() {
        Intent i = activity.getIntent();
        HostProbe.Connector connector = HostProbe.tcp(i.getStringExtra(EXTRA_HOST),
                i.getIntExtra(EXTRA_PORT, NvHTTP.DEFAULT_HTTP_PORT));
        long start = SystemClock.elapsedRealtime();
        new Thread(() -> {
            boolean reached;
            try {
                reached = HostProbe.waitReachable(connector, HostProbe.INTERVAL_MS, HostProbe.LIMIT_MS,
                        () -> !lifecycle.waitingForNetwork() || activity.isFinishing());
            } catch (InterruptedException e) {
                return;
            }
            LimeLog.info("Resume: host " + (reached ? "reachable" : "not reached") + " after "
                    + (SystemClock.elapsedRealtime() - start) + " ms");
            activity.runOnUiThread(networkReady);
        }, "HostProbe").start();
    }

    public void cancel() {
        if (networkWait != null) {
            networkWait.cancel();
        }
    }

    // B while waiting for Wi-Fi: leave; the game stays on the host (the running-game reminder offers it later)
    public boolean takesKey(KeyEvent event) {
        if (lifecycle.waitingForNetwork()) {
            int key = event.getKeyCode();
            if ((key == KeyEvent.KEYCODE_BACK || key == KeyEvent.KEYCODE_BUTTON_B)
                    && event.getAction() == KeyEvent.ACTION_UP) {
                LimeLog.info("Resume: left while waiting for Wi-Fi");
                activity.finish();
            }
            return true;
        }
        return false;
    }

    public void showCurtainText(String text) {
        TextView view = activity.findViewById(R.id.launchCurtainText);
        if (view != null) {
            view.setText(text);
            view.setVisibility(text == null ? View.GONE : View.VISIBLE);
        }
    }
}
