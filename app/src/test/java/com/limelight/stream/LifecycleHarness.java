package com.limelight.stream;

import java.util.ArrayList;
import java.util.List;

/**
 * Game reduced to its stream life cycle: the Android conditions are fields, every effect is written to a trace.
 * The effect bodies here are Game's own and the same for every adapter; subclasses hold the decisions.
 */
abstract class LifecycleHarness {
    // Conditions: settings (PreferenceConfiguration: the last two need backgroundSession) and Android state
    boolean backgroundSession = true;
    boolean suspendAtScreenOff = true;
    boolean externalDisplay;
    boolean finishing;
    boolean destroyed;
    boolean pip;
    boolean interactive = true;
    boolean sdk35;
    boolean changingConfigurations;
    boolean taskRoot = true;
    boolean networkReadyAtOnce;
    boolean notificationsGranted = true;
    boolean enableMicrophone = true;
    int backgroundPauseSec = 30;
    boolean wifiRestsWhilePaused = true;
    int hostPauseVersion = 1;
    int pauseResult;
    // On by default in the settings; off here for the scenarios it doesn't change (LegacyGame has none)
    boolean reconnectWhenLost;
    boolean mayReconnect = true;

    // Game's upstream and effect-side fields
    boolean displayedFailureDialog;
    boolean attemptedConnection;
    boolean parked;
    boolean networkWaitAlive;
    boolean relaunch;
    String resumeFailure;
    String sessionState;
    boolean listedInRecents;

    final List<String> trace = new ArrayList<>();

    void did(String effect) {
        trace.add(effect);
    }

    void log(String message) {
        did("log \"" + message + "\"");
    }

    // Game's entry points
    abstract void create(boolean resumeOnly);

    /** onCreate from the stream's card in recents, without a record of a suspended stream. */
    abstract void createFromCard(boolean restored, int intentFlags, int appId);

    /** Recreated after its connection was lost. */
    void createReconnecting() {
        throw new UnsupportedOperationException();
    }

    void reconnectTimedOut() {
        throw new UnsupportedOperationException();
    }

    abstract void surfaceChanged();

    abstract void surfaceDestroyed();

    abstract void networkReady();

    abstract void backKey();

    abstract void connectionStarted();

    abstract void connectionTerminated(boolean graceful);

    abstract void stageFailed();

    abstract void stop();

    abstract void start();

    abstract void resume();

    abstract void screenOffBroadcast();

    abstract void pauseTimer();

    abstract void newIntent(boolean same);

    abstract void destroy();

    abstract void micSetting(boolean on);

    abstract void backgroundSetting(boolean on);

    abstract void permissionResult();

    abstract void displayMessage(String message);

    abstract void notice();

    // Queries
    abstract boolean connected();

    abstract boolean behind();

    abstract boolean holdsStream();

    abstract boolean waiting();

    abstract boolean recreating();

    abstract boolean resumeOnly();

    abstract void stopConnection(boolean suspending);

    String flags() {
        StringBuilder s = new StringBuilder();
        if (connected()) s.append(" connected");
        if (behind()) s.append(" behind");
        if (holdsStream()) s.append(" holds");
        if (waiting()) s.append(" waiting");
        if (recreating()) s.append(" recreating");
        if (resumeOnly()) s.append(" resumeOnly");
        return s.length() == 0 ? "-" : s.substring(1);
    }

    // Game.announce / endSession
    void announce(String state) {
        sessionState = state;
        did("announce " + state + (behind() ? " behind" : "") + (pip ? " pip" : ""));
    }

    void endSession() {
        if (sessionState != null) {
            sessionState = null;
            did("close session");
        }
    }

    // Game.listInRecents (the task is found)
    void listInRecents(boolean listed) {
        if (listed == listedInRecents || (listed && !taskRoot)) {
            return;
        }
        listedInRecents = listed;
        log(listed ? "Stream task listed in recents" : "Stream task excluded from recents");
    }

    // Game.finish
    void finish() {
        listInRecents(false);
        did("finish");
        finishing = true;
    }

    // Game.disconnect: the stream menu's, the notification's and Retroid Tools' Disconnect
    void disconnect() {
        finish();
    }

    // onStop's upstream path: close dialogs, stop, latency toast, then finish
    void upstreamStop() {
        did("close dialogs");
        displayedFailureDialog = true;
        stopConnection(false);
        did("latency toast");
        finish();
    }

    // stopConnection's upstream body, run while connected
    void upstreamDisconnect(boolean suspending) {
        did("update pip");
        did("controller stop");
        if (!suspending) {
            did("service stop");
            endSession();
        }
        did("tell tools");
        did("notify stream ended");
        did("conn stop");
    }

    // connectionStarted's lines after the state change, up to the microphone
    void upstreamConnected() {
        did("update pip");
        did("tell tools");
        did("clear record");
        announce("active");
        did("grab input, keep screen on, notify connected, hide system ui");
    }

    // connectionTerminated's upstream dialog part
    void upstreamTerminated(boolean graceful) {
        if (!graceful) {
            did("dialog terminated");
        } else {
            finish();
        }
    }

    // applyCaptureSettings: the Stream tab's settings, read again (PreferenceConfiguration.readPreferences)
    boolean readBackgroundSettings(boolean background) {
        boolean turned = background != backgroundSession;
        backgroundSession = background;
        suspendAtScreenOff = background;
        backgroundPauseSec = background ? 30 : 0;
        return turned;
    }

    void sendHostPause(int keepaliveSec) {
        did("send host pause" + (keepaliveSec > 0 ? " keepalive " + keepaliveSec : ""));
        log("Background pause: " + (pauseResult == 0 ? "host paused" : "not sent (" + pauseResult + ")"));
    }
}
