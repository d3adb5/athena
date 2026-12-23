package com.limelight.stream;

import com.limelight.suspend.OldCard;

import java.util.List;

/**
 * Game's life-cycle code over {@link StreamLifecycle}, line for line: its callbacks send the events and ask the
 * queries, apply() runs the effects as Game does, recorded in the words of {@link LegacyGame}.
 */
class LifecycleGame extends LifecycleHarness {
    private final StreamLifecycle.Conditions conditions = new StreamLifecycle.Conditions() {
        @Override
        public boolean backgroundSession() {
            return backgroundSession;
        }

        @Override
        public boolean suspendAtScreenOff() {
            return suspendAtScreenOff;
        }

        @Override
        public boolean externalDisplay() {
            return externalDisplay;
        }

        @Override
        public boolean finishing() {
            return finishing;
        }

        @Override
        public boolean inPictureInPicture() {
            return pip;
        }

        @Override
        public boolean interactive() {
            return interactive;
        }

        @Override
        public boolean suspendSupported() {
            return !sdk35;
        }

        @Override
        public boolean hostPausesInBackground() {
            return backgroundPauseSec > 0 && hostPauseVersion >= 1;
        }

        @Override
        public boolean wifiRestsWhilePaused() {
            return wifiRestsWhilePaused;
        }

        @Override
        public boolean changingConfigurations() {
            return changingConfigurations;
        }

        @Override
        public boolean reconnectsWhenLost() {
            return reconnectWhenLost;
        }

        @Override
        public boolean mayReconnectNow() {
            return mayReconnect;
        }
    };
    private StreamLifecycle lifecycle;
    private boolean connected;

    // Game.apply
    private boolean apply(List<StreamLifecycle.Effect> effects) {
        boolean goOn = false;
        for (StreamLifecycle.Effect effect : effects) {
            if (effect.message != null) {
                log(effect.message);
                continue;
            }
            switch (effect) {
                case CONTINUE: goOn = true; break;
                case START_CONNECTION: startConnection(); break;
                case DISCONNECT_KEEPING_GAME: stopConnection(true); break;
                case ANNOUNCE_ACTIVE: announce("active"); break;
                case ANNOUNCE_PAUSED: announce("paused"); break;
                case ANNOUNCE_SUSPENDED: announce("suspended"); break;
                case SCHEDULE_HOST_PAUSE: did("schedule host pause"); break;
                case CANCEL_HOST_PAUSE: did("cancel host pause"); break;
                case SEND_HOST_RESUME: did("send host resume"); break;
                case MUTE: did("mute"); break;
                case UNMUTE: did("unmute"); break;
                case STOP_MIC: did("mic stop"); break;
                case START_MIC: did("mic start"); break;
                case SENSORS_OFF: did("sensors off"); break;
                case SENSORS_ON: did("sensors on"); break;
                case HIDE_SYSTEM_UI: did("hide system ui"); break;
                case SUPPRESS_FAILURE_DIALOG: displayedFailureDialog = true; break;
                case SAVE_RECORD: did("save record"); break;
                case RELEASE_WIFI_LOCKS: did("release wifi locks"); break;
                case REST_WIFI: did("rest wifi"); break;
                case WAKE_WIFI: did("wake wifi"); break;
                case SERVICE_SUSPENDED: did("service suspended"); break;
                case ABANDON_RESUME: abandonResume(); break;
                case CURTAIN_CONTINUING: did("curtain continuing"); break;
                case STOP_VIDEO: did("prepare for stop"); break;
                case RECONNECT:
                    did("note reconnect attempt");
                    apply(lifecycle.resumed());
                    break;
                case RECREATE: did("recreate"); break;
                case FINISH: finish(); break;
                default: throw new IllegalStateException("Unhandled " + effect);
            }
        }
        return goOn;
    }

    @Override
    void create(boolean restoredRecord) {
        create(restoredRecord ? StreamLifecycle.Start.SUSPENDED : StreamLifecycle.Start.FRESH);
    }

    @Override
    void createFromCard(boolean restored, int intentFlags, int appId) {
        create(OldCard.start(restored, intentFlags, appId, false));
    }

    private void create(StreamLifecycle.Start start) {
        lifecycle = new StreamLifecycle(conditions, start);
        if (start == StreamLifecycle.Start.RECONNECTING) {
            did("curtain reconnecting");
            did("probe host, limited");
        } else if (lifecycle.resumeOnly()) {
            did("curtain continuing");
            waitForNetwork();
        }
        did("resume only " + lifecycle.resumeOnly());
        announce(lifecycle.resumeOnly() ? "suspended" : "starting");
        did("load notice style");
    }

    @Override
    void createReconnecting() {
        create(StreamLifecycle.Start.RECONNECTING);
    }

    @Override
    void reconnectTimedOut() {
        if (apply(lifecycle.reconnectTimedOut())) {
            connectionTerminated(false);
        }
    }

    private void waitForNetwork() {
        if (networkReadyAtOnce) {
            did("probe host");
            return;
        }
        networkWaitAlive = true;
        did("curtain waiting for wifi");
        did("network wait");
    }

    @Override
    void networkReady() {
        apply(lifecycle.networkReady());
    }

    private void abandonResume() {
        if (networkWaitAlive) {
            networkWaitAlive = false;
            did("cancel network wait");
        }
        did("conn abandon");
        did("controller stop");
        did("notify stream ended");
    }

    @Override
    void backKey() {
        if (lifecycle.waitingForNetwork()) {
            log("Resume: left while waiting for Wi-Fi");
            finish();
            return;
        }
        did("key to the stream");
    }

    private void startConnection() {
        if (!apply(lifecycle.connect())) {
            return;
        }
        did("conn start");
    }

    @Override
    void surfaceChanged() {
        if (lifecycle.recreating()) {
            return;
        }
        if (!attemptedConnection) {
            attemptedConnection = true;
            did("notify connecting");
            did("render target");
            startConnection();
        } else if (parked) {
            parked = false;
            did("unpark");
        }
        did("pan zoom");
    }

    @Override
    void surfaceDestroyed() {
        if (lifecycle.recreating()) {
            return;
        }
        if (attemptedConnection && lifecycle.keepsVideo()) {
            parked = true;
            did("park");
        } else if (attemptedConnection) {
            did("prepare for stop");
            if (connected) {
                stopConnection(false);
            }
        }
    }

    @Override
    void connectionStarted() {
        if (!finishing && lifecycle.keepsSuspended()) {
            log("Connected after leaving: the stream stays suspended");
            did("conn stop");
            return;
        }
        if (finishing || destroyed) {
            log("Connected after leaving: stopping the stream");
            lifecycle.connectionStarted();
            connected = true;
            stopConnection(false);
            return;
        }
        lifecycle.connectionStarted();
        connected = true;
        upstreamConnected();
        did("mic start");
        if (backgroundSession && !externalDisplay) {
            did("service start");
            listInRecents(true);
            did("ask notifications");
        }
    }

    @Override
    void connectionTerminated(boolean graceful) {
        did("controller stop, ungrab");
        if (!displayedFailureDialog) {
            displayedFailureDialog = true;
            did("severe terminated");
            if (!graceful && !apply(lifecycle.connectionLost())) {
                return;
            }
            stopConnection(false);
            if (lifecycle.behind()) {
                did("toast background session ended");
                finish();
                return;
            }
            upstreamTerminated(graceful);
        }
    }

    @Override
    void stageFailed() {
        if (!displayedFailureDialog) {
            displayedFailureDialog = true;
            lifecycle.connectionFailed();
            did(resumeFailure != null ? "dialog cannot continue" : "dialog connection error");
        }
    }

    @Override
    void displayMessage(String message) {
        if (lifecycle.resumeOnly()) {
            resumeFailure = message;
            return;
        }
        notice();
    }

    @Override
    void notice() {
        did(!lifecycle.behind() && !finishing ? "notice pill" : "notice toast");
    }

    @Override
    void permissionResult() {
        if (connected && backgroundSession && notificationsGranted) {
            did("service start");
        }
    }

    @Override
    void start() {
        apply(lifecycle.started());
    }

    @Override
    void resume() {
        if (apply(lifecycle.resumed())) {
            did("load notice style");
        }
    }

    @Override
    boolean holdsStream() {
        return lifecycle.holdsStream();
    }

    @Override
    void screenOffBroadcast() {
        apply(lifecycle.screenOff());
    }

    // pauseHost
    @Override
    void pauseTimer() {
        if (!lifecycle.behind() || !connected) {
            return;
        }
        sendHostPause(lifecycle.pauseKeepaliveSec());
        if (pauseResult == 0) {
            apply(lifecycle.hostPaused());
            did("audio pause now");
        }
    }

    @Override
    void newIntent(boolean same) {
        if (same) {
            return;
        }
        log("Another stream was launched: ending this one first");
        relaunch = true;
        finish();
    }

    @Override
    void stop() {
        if (!apply(lifecycle.stopped())) {
            return;
        }
        upstreamStop();
    }

    @Override
    void destroy() {
        if (networkWaitAlive) {
            did("cancel network wait");
        }
        if (finishing && !lifecycle.recreating()) {
            did("clear record");
            endSession();
            did("service stop");
        }
        did("mic stop");
        stopConnection(false);
        if (relaunch) {
            relaunch = false;
            did("relaunch");
        }
        did("release wifi locks");
        destroyed = true;
    }

    @Override
    void stopConnection(boolean suspending) {
        did("mic stop");
        did("cancel host pause");
        if (lifecycle.stopConnection(suspending)) {
            connected = false;
            upstreamDisconnect(suspending);
        }
    }

    @Override
    void micSetting(boolean on) {
        if (enableMicrophone == on) {
            return;
        }
        enableMicrophone = on;
        log("Microphone turned " + (on ? "on" : "off") + (connected ? " in the stream" : ""));
        notice();
        if (sessionState != null) {
            announce(sessionState);
        }
        if (!connected || lifecycle.behind()) {
            return;
        }
        did(on ? "mic start" : "mic stop");
    }

    @Override
    void backgroundSetting(boolean on) {
        boolean backgroundTurned = readBackgroundSettings(on);
        if (backgroundTurned && connected && !externalDisplay) {
            if (backgroundSession) {
                did("service start");
                listInRecents(true);
            } else {
                did("service stop");
            }
        }
    }

    @Override
    boolean connected() {
        return connected;
    }

    @Override
    boolean behind() {
        return lifecycle.behind();
    }

    @Override
    boolean waiting() {
        return lifecycle.waitingForNetwork();
    }

    @Override
    boolean recreating() {
        return lifecycle.recreating();
    }

    @Override
    boolean resumeOnly() {
        return lifecycle.resumeOnly();
    }
}
