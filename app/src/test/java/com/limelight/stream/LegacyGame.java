package com.limelight.stream;

/**
 * Game's life-cycle code as of 8d19d962f (before StreamLifecycle), line for line with its booleans: the oracle of
 * the transition table. Android calls are the harness's conditions and trace entries.
 */
class LegacyGame extends LifecycleHarness {
    private boolean connecting = false;
    // Not 8d19d962f: a start under way holds its task, so shared scenarios keep one flag line
    private boolean starting;
    private boolean backgrounded = false;
    private boolean suspended;
    private boolean resumeOnly;
    private boolean hostPaused;
    private boolean recreating;
    private boolean waitingForNetwork;
    private boolean connectWhenNetwork;
    public boolean connected = false;

    // onCreate: the parts touching the life cycle, in their order
    @Override
    void create(boolean restoredRecord) {
        resumeOnly = restoredRecord;
        starting = true;
        if (resumeOnly) {
            did("curtain continuing");
            waitForNetwork();
        }
        did("resume only " + resumeOnly);
        announce("starting");
        did("load notice style");
    }

    // No record: a plain launch, however it was opened
    @Override
    void createFromCard(boolean restored, int intentFlags, int appId) {
        create(false);
    }

    private void waitForNetwork() {
        waitingForNetwork = true;
        if (networkReadyAtOnce) {
            probeHost();
            return;
        }
        networkWaitAlive = true;
        did("curtain waiting for wifi");
        did("network wait");
    }

    private void probeHost() {
        did("probe host");
    }

    // probeHost's thread, back on the UI thread
    @Override
    void networkReady() {
        if (!waitingForNetwork || finishing) {
            return;
        }
        waitingForNetwork = false;
        did("curtain continuing");
        if (connectWhenNetwork) {
            connectWhenNetwork = false;
            startConnection();
        }
    }

    @Override
    void backKey() {
        if (waitingForNetwork) {
            log("Resume: left while waiting for Wi-Fi");
            finish();
            return;
        }
        did("key to the stream");
    }

    private void startConnection() {
        if (waitingForNetwork) {
            connectWhenNetwork = true;
            return;
        }
        did("conn start");
    }

    @Override
    void surfaceChanged() {
        if (recreating) {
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
        if (recreating) {
            return;
        }
        if (attemptedConnection && (backgrounded || canKeepInBackground() || (screenOff() && canSuspend()))) {
            parked = true;
            did("park");
        } else if (attemptedConnection) {
            did("prepare for stop");
            if (connected) {
                stopConnection();
            }
        }
    }

    @Override
    void connectionStarted() {
        starting = false;
        if (finishing || destroyed) {
            log("Connected after leaving: stopping the stream");
            connected = true;
            stopConnection();
            return;
        }
        connected = true;
        connecting = false;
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
            stopConnection();
            if (backgrounded) {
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
            starting = false;
            did(resumeFailure != null ? "dialog cannot continue" : "dialog connection error");
        }
    }

    @Override
    void displayMessage(String message) {
        if (resumeOnly) {
            resumeFailure = message;
            return;
        }
        notice();
    }

    @Override
    void notice() {
        did(!backgrounded && !finishing ? "notice pill" : "notice toast");
    }

    private boolean canKeepInBackground() {
        if (!backgroundSession || !connected || finishing || externalDisplay) {
            return false;
        }
        if (pip) {
            return false;
        }
        return interactive;
    }

    @Override
    void permissionResult() {
        if (connected && backgroundSession && notificationsGranted) {
            did("service start");
        }
    }

    private void enterBackground() {
        backgrounded = true;
        announce("paused");
        if (backgroundPauseSec > 0 && hostPauseVersion >= 1) {
            did("schedule host pause");
        }
        log("Stream continues in the background");
        did("mute");
        did("mic stop");
        did("sensors off");
    }

    private void leaveBackground() {
        backgrounded = false;
        resumeHost();
        announce("active");
        log("Stream back in the foreground");
        did("unmute");
        did("sensors on");
        if (connected) {
            did("mic start");
        }
        did("hide system ui");
    }

    @Override
    void start() {
        if (backgrounded && !suspended) {
            leaveBackground();
        }
    }

    @Override
    void resume() {
        if (!suspended) {
            did("load notice style");
        }
        if (suspended && !finishing) {
            log("Back to the suspended stream: continuing it");
            suspended = false;
            backgrounded = false;
            recreating = true;
            did("recreate");
        }
    }

    private boolean screenOff() {
        return !interactive;
    }

    private boolean canSuspend() {
        if (!suspendAtScreenOff || !connected || finishing || externalDisplay || sdk35) {
            return false;
        }
        return !pip;
    }

    private void suspendStream() {
        log("Screen off: suspending the stream (disconnect without quitting)");
        suspended = true;
        displayedFailureDialog = true;
        did("save record");
        stopConnection(true);
        did("release wifi locks");
        announce("suspended");
        did("service suspended");
    }

    @Override
    boolean holdsStream() {
        return connected || connecting || starting && !finishing || suspended || resumeOnly;
    }

    // screenOffReceiver
    @Override
    void screenOffBroadcast() {
        if (backgrounded) {
            if (canSuspend()) {
                suspendStream();
            } else {
                log("Screen off: ending the stream kept in the background");
                finish();
            }
        }
    }

    // pauseHost
    @Override
    void pauseTimer() {
        if (!backgrounded || !connected) {
            return;
        }
        sendHostPause(0);
        if (pauseResult == 0) {
            hostPaused = true;
            did("audio pause now");
        }
    }

    private void resumeHost() {
        did("cancel host pause");
        if (hostPaused) {
            hostPaused = false;
            if (connected) {
                did("send host resume");
            }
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
        if (recreating || changingConfigurations) {
            return;
        }
        if (canKeepInBackground()) {
            enterBackground();
            return;
        }
        if (canSuspend()) {
            suspendStream();
            return;
        }
        upstreamStop();
    }

    @Override
    void destroy() {
        if (networkWaitAlive) {
            did("cancel network wait");
        }
        if (finishing && !recreating) {
            did("clear record");
            endSession();
            did("service stop");
        }
        did("mic stop");
        stopConnection();
        if (relaunch) {
            relaunch = false;
            did("relaunch");
        }
        did("release wifi locks");
        destroyed = true;
    }

    private void stopConnection() {
        stopConnection(false);
    }

    @Override
    void stopConnection(boolean suspending) {
        did("mic stop");
        did("cancel host pause");
        hostPaused = false;
        if (connecting || connected) {
            connecting = connected = false;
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
        if (!connected || backgrounded) {
            return;
        }
        did(on ? "mic start" : "mic stop");
    }

    // applyCaptureSettings' background part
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
        return backgrounded;
    }

    @Override
    boolean waiting() {
        return waitingForNetwork;
    }

    @Override
    boolean recreating() {
        return recreating;
    }

    @Override
    boolean resumeOnly() {
        return resumeOnly;
    }
}
