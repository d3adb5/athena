package com.limelight.stream;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Game's stream life cycle (docs/athena-background.md, athena-screen-off.md): the callbacks that change it come in
 *  as events, effects go out in order (CONTINUE = the caller's own code goes on); what only reads it asks the
 *  queries. Plain Java; main thread, but waitingForNetwork(). */
public final class StreamLifecycle {
    public enum State {
        /** Before the connection is up (or left before it came up). */
        CONNECTING,
        /** Resume only (a suspended stream, an old card): until a network and the host answer (B leaves). */
        WAITING_NETWORK,
        /** Resume only: connecting. */
        RESUMING,
        /** Connected, in front. */
        STREAMING,
        /** Connected behind another app: muted, microphone and sensors off, video parked. */
        BACKGROUND,
        /** BACKGROUND, and the Ares host stopped sending. */
        HOST_PAUSED,
        /** Disconnected without quitting at screen off, or left while continuing; the activity and its task wait for
         *  the return. */
        SUSPENDED,
        /** Being recreated to continue the suspended stream: nothing ends, clears or reconnects here. */
        RECREATING,
        /** Disconnected for good; the activity is finishing or shows why. */
        ENDED
    }

    /** How a Game came to be (OldCard). */
    public enum Start {
        /** The game was asked for: launch it, or resume it if it runs. */
        FRESH,
        /** From an old card in recents: resume its game only. Nothing was suspended: leaving before that ends it. */
        OLD_CARD,
        /** Continues a suspended stream (SuspendedStream matched): resume its game only. */
        SUSPENDED,
        /** Continues a stream whose connection was lost in front: its game only, if the host answers in time. */
        RECONNECTING
    }

    // DISCONNECT_KEEPING_GAME calls back stopConnection(true)
    public enum Effect {
        /** The caller's code goes on. */
        CONTINUE,
        START_CONNECTION,
        /** stopConnection(true): the host keeps the game, the session service stays. */
        DISCONNECT_KEEPING_GAME,
        ANNOUNCE_ACTIVE,
        ANNOUNCE_PAUSED,
        ANNOUNCE_SUSPENDED,
        SCHEDULE_HOST_PAUSE,
        CANCEL_HOST_PAUSE,
        SEND_HOST_RESUME,
        MUTE,
        UNMUTE,
        STOP_MIC,
        START_MIC,
        SENSORS_OFF,
        SENSORS_ON,
        HIDE_SYSTEM_UI,
        SUPPRESS_FAILURE_DIALOG,
        SAVE_RECORD,
        RELEASE_WIFI_LOCKS,
        /** The host paused: nothing to receive, the Wi-Fi locks go until WAKE_WIFI. */
        REST_WIFI,
        WAKE_WIFI,
        SERVICE_SUSPENDED,
        /** Left before the resume was up: stops the waits and the connection attempt, the host keeps the game. */
        ABANDON_RESUME,
        CURTAIN_CONTINUING,
        /** Before a disconnect with the surface up: it may go before the decoder does. */
        STOP_VIDEO,
        /** Notes the attempt (Reconnect), then resumed(): recreated to continue at once. */
        RECONNECT,
        RECREATE,
        FINISH,
        LOG_BACKGROUND("Stream continues in the background"),
        LOG_FOREGROUND("Stream back in the foreground"),
        LOG_SUSPENDING("Screen off: suspending the stream (disconnect without quitting)"),
        LOG_STILL_SUSPENDED("Left while continuing the suspended stream: it stays suspended"),
        LOG_CONTINUING("Back to the suspended stream: continuing it"),
        LOG_RECONNECTING("Connection lost: reconnecting"),
        LOG_LOST_SUSPENDING("Connection lost out of sight: suspending the stream"),
        LOG_ENDING_BEHIND("Screen off: ending the stream kept in the background");

        /** For the LOG_ effects: the info line. */
        public final String message;

        Effect() {
            this(null);
        }

        Effect(String message) {
            this.message = message;
        }
    }

    /** What Game knows from Android and the settings, read at each decision. */
    public interface Conditions {
        boolean backgroundSession();

        boolean suspendAtScreenOff();

        boolean externalDisplay();

        boolean finishing();

        boolean inPictureInPicture();

        boolean interactive();

        /** Below Android 15 (the Odin 3 keeps the old screen-off behaviour: untested there). */
        boolean suspendSupported();

        /** backgroundPauseSec set and the host takes the pause message (Ares). */
        boolean hostPausesInBackground();

        /** Setting: the Wi-Fi locks go and the pings slow down while the host is paused. */
        boolean wifiRestsWhilePaused();

        boolean changingConfigurations();

        /** Setting: a lost connection reconnects by itself. */
        boolean reconnectsWhenLost();

        /** Not too many attempts lately (Reconnect.allowed). */
        boolean mayReconnectNow();
    }

    // The control pings of a resting pause; Ares waits three of them for a silent client (never under its usual 10 s)
    private static final int RESTING_KEEPALIVE_SEC = 10;

    private static final List<Effect> NONE = Collections.emptyList();
    private static final List<Effect> CONTINUE = Collections.singletonList(Effect.CONTINUE);

    private final Conditions conditions;
    private final Start start;
    private volatile State state;
    // Another app is in front; outlives the connection into SUSPENDED and ENDED
    private boolean behind;
    // WAITING_NETWORK: the surface asked to connect, done once the host answers
    private boolean connectAsked;
    // HOST_PAUSED: REST_WIFI went out (the setting may change before the return)
    private boolean wifiRests;

    public StreamLifecycle(Conditions conditions, Start start) {
        this.conditions = conditions;
        this.start = start;
        state = resumeOnly() ? State.WAITING_NETWORK : State.CONNECTING;
    }

    public State state() {
        return state;
    }

    /** The connection may only resume the game: never launch it, never quit another. */
    public boolean resumeOnly() {
        return start != Start.FRESH;
    }

    public boolean connected() {
        return state == State.STREAMING || state == State.BACKGROUND || state == State.HOST_PAUSED;
    }

    /** Another app is in front (onStop kept the session). */
    public boolean behind() {
        return behind;
    }

    public boolean recreating() {
        return state == State.RECREATING;
    }

    /** Any thread: the host probe stops once this is false. */
    public boolean waitingForNetwork() {
        return state == State.WAITING_NETWORK;
    }

    /** Any thread: suspended, or about to be recreated from it; a connection coming up now is one too many. */
    public boolean keepsSuspended() {
        State now = state;
        return now == State.SUSPENDED || now == State.RECREATING;
    }

    /** Connecting, connected or suspended, or started to resume one: the task must stay. */
    public boolean holdsStream() {
        return connected() || state == State.SUSPENDED || resumeOnly()
                || state == State.CONNECTING && !conditions.finishing();
    }

    /** The surface goes: park the decoder (the session goes on) instead of stopping. */
    public boolean keepsVideo() {
        return behind || canKeepInBackground() || (!conditions.interactive() && canSuspend());
    }

    // Home, another app, or an opaque activity on top: the session stays up with video parked, sound muted and the
    // microphone off. Not when finishing, in PiP (closing it ends the stream) or with the screen off.
    private boolean canKeepInBackground() {
        return conditions.backgroundSession() && connected() && !conditions.finishing()
                && !conditions.externalDisplay() && !conditions.inPictureInPicture() && conditions.interactive();
    }

    // Screen off with the stream connected (in front or kept in the background), not in PiP or on an external
    // display.
    private boolean canSuspend() {
        return conditions.suspendAtScreenOff() && connected() && !conditions.finishing()
                && !conditions.externalDisplay() && conditions.suspendSupported() && !conditions.inPictureInPicture();
    }

    /** startConnection(): CONTINUE connects now; while waiting for the network it connects once that is up. A
     *  suspended instance started without a resume connects nothing: its successor does. */
    public List<Effect> connect() {
        if (keepsSuspended()) {
            return NONE;
        }
        if (state == State.WAITING_NETWORK) {
            connectAsked = true;
            return NONE;
        }
        return CONTINUE;
    }

    /** The host answered after the network came up (HostProbe), on the main thread. */
    public List<Effect> networkReady() {
        if (state != State.WAITING_NETWORK || conditions.finishing()) {
            return NONE;
        }
        state = State.RESUMING;
        if (connectAsked) {
            connectAsked = false;
            return effects(Effect.CURTAIN_CONTINUING, Effect.START_CONNECTION);
        }
        return effects(Effect.CURTAIN_CONTINUING);
    }

    /** connectionStarted(): connected, in front. */
    public void connectionStarted() {
        state = State.STREAMING;
    }

    /** The connection failed and the user is told why: a start or resume that failed isn't under way any more. */
    public void connectionFailed() {
        if (state == State.CONNECTING || state == State.RESUMING) {
            state = State.ENDED;
        }
    }

    /** The connection of a running stream was lost, the game presumably still runs on the host. In front: continue it
     *  at once; behind another app or with the screen going off: suspended until the return. CONTINUE: it ends. */
    public List<Effect> connectionLost() {
        if (!conditions.reconnectsWhenLost() || !connected() || conditions.finishing()
                || conditions.externalDisplay() || conditions.inPictureInPicture()) {
            return CONTINUE;
        }
        if (behind || (!conditions.interactive() && canSuspend())) {
            return suspend(Effect.LOG_LOST_SUSPENDING);
        }
        if (!conditions.interactive() || !conditions.mayReconnectNow()) {
            return CONTINUE;
        }
        return effects(Effect.LOG_RECONNECTING, Effect.SUPPRESS_FAILURE_DIALOG, Effect.SAVE_RECORD, Effect.STOP_VIDEO,
                Effect.DISCONNECT_KEEPING_GAME, Effect.RECONNECT);
    }

    /** "Start it" under the launch screen's answer: a new instance asks for the game afresh. */
    public List<Effect> startAsked() {
        if (state != State.ENDED || conditions.finishing()) {
            return NONE;
        }
        state = State.RECREATING;
        return effects(Effect.RECREATE);
    }

    /** RECONNECTING: the host didn't answer in time. CONTINUE tells the user what ended the stream. */
    public List<Effect> reconnectTimedOut() {
        if (state != State.WAITING_NETWORK || conditions.finishing()) {
            return NONE;
        }
        state = State.ENDED;
        return CONTINUE;
    }

    /** stopConnection(): true when there was a connection to stop, now suspended or ended for good. */
    public boolean stopConnection(boolean suspending) {
        if (!connected()) {
            return false;
        }
        state = suspending ? State.SUSPENDED : State.ENDED;
        return true;
    }

    /** onStop(): CONTINUE ends the stream (upstream's stop, then finish). */
    public List<Effect> stopped() {
        if (state == State.RECREATING || conditions.changingConfigurations()) {
            return NONE; // the new instance resumes the suspended stream
        }
        if (canKeepInBackground()) {
            return enterBackground();
        }
        if (canSuspend()) {
            return suspend(Effect.LOG_SUSPENDING);
        }
        if (!conditions.finishing()) {
            if (state == State.SUSPENDED) {
                return NONE; // started and stopped without a resume: still waiting for the return
            }
            if (staysSuspended() && (state == State.WAITING_NETWORK || state == State.RESUMING)) {
                return holdSuspended();
            }
        }
        return CONTINUE;
    }

    // Left before the resume was up: a stream that was suspended is again; one being reconnected only if leaving it
    // would have kept it.
    private boolean staysSuspended() {
        return start == Start.SUSPENDED || start == Start.RECONNECTING
                && (conditions.interactive() ? conditions.backgroundSession() : conditions.suspendAtScreenOff());
    }

    /** onStart(). */
    public List<Effect> started() {
        if (behind && state != State.SUSPENDED) {
            return leaveBackground();
        }
        return NONE;
    }

    /** onResume(), after onNewIntent, which may have ended the stream for another one. CONTINUE: none suspended. */
    public List<Effect> resumed() {
        if (state != State.SUSPENDED) {
            return CONTINUE;
        }
        if (conditions.finishing()) {
            return NONE;
        }
        state = State.RECREATING;
        behind = false;
        return effects(Effect.LOG_CONTINUING, Effect.RECREATE);
    }

    /** ACTION_SCREEN_OFF: as onStop does in front, the screen going off suspends or ends a stream kept behind. */
    public List<Effect> screenOff() {
        if (!behind || state == State.SUSPENDED) {
            return NONE; // in front onStop decides; a stream suspended behind another app waits for the return
        }
        if (canSuspend()) {
            return suspend(Effect.LOG_SUSPENDING);
        }
        return effects(Effect.LOG_ENDING_BEHIND, Effect.FINISH);
    }

    /** The keepalive to pause the host with, in seconds; 0 keeps the usual pings. */
    public int pauseKeepaliveSec() {
        return conditions.wifiRestsWhilePaused() ? RESTING_KEEPALIVE_SEC : 0;
    }

    /** The host took the pause message of the background pause timer. */
    public List<Effect> hostPaused() {
        if (state != State.BACKGROUND) {
            return NONE;
        }
        state = State.HOST_PAUSED;
        wifiRests = conditions.wifiRestsWhilePaused();
        return wifiRests ? effects(Effect.REST_WIFI) : NONE;
    }

    private List<Effect> enterBackground() {
        if (state == State.STREAMING) {
            state = State.BACKGROUND;
        }
        behind = true;
        List<Effect> out = new ArrayList<>();
        out.add(Effect.ANNOUNCE_PAUSED); // decoder parked
        if (conditions.hostPausesInBackground()) {
            out.add(Effect.SCHEDULE_HOST_PAUSE);
        }
        out.addAll(Arrays.asList(Effect.LOG_BACKGROUND, Effect.MUTE, Effect.STOP_MIC, Effect.SENSORS_OFF));
        return out;
    }

    private List<Effect> leaveBackground() {
        boolean hostPaused = state == State.HOST_PAUSED;
        if (state == State.BACKGROUND || hostPaused) {
            state = State.STREAMING;
        }
        behind = false;
        List<Effect> out = new ArrayList<>();
        out.add(Effect.CANCEL_HOST_PAUSE);
        if (hostPaused) {
            if (wifiRests) {
                wifiRests = false;
                out.add(Effect.WAKE_WIFI); // before the video comes
            }
            out.add(Effect.SEND_HOST_RESUME); // before the decoder restarts: the host's IDR is under way
        }
        out.addAll(Arrays.asList(Effect.ANNOUNCE_ACTIVE, Effect.LOG_FOREGROUND, Effect.UNMUTE, Effect.SENSORS_ON));
        if (connected()) {
            out.add(Effect.START_MIC);
        }
        out.add(Effect.HIDE_SYSTEM_UI);
        return out;
    }

    // Disconnects without quitting (the host keeps the game), lets Wi-Fi sleep and keeps the activity and its task
    // for the resume. DISCONNECT_KEEPING_GAME makes the state SUSPENDED.
    private List<Effect> suspend(Effect log) {
        return effects(log, Effect.SUPPRESS_FAILURE_DIALOG, Effect.SAVE_RECORD,
                Effect.DISCONNECT_KEEPING_GAME, Effect.RELEASE_WIFI_LOCKS, Effect.ANNOUNCE_SUSPENDED,
                Effect.SERVICE_SUSPENDED);
    }

    // Left (screen off, Home) before the resume was up: suspended again, as saved. The record and the service are still
    // the suspend's (only the connection coming up replaces them).
    private List<Effect> holdSuspended() {
        state = State.SUSPENDED;
        connectAsked = false;
        return effects(Effect.LOG_STILL_SUSPENDED, Effect.SUPPRESS_FAILURE_DIALOG, Effect.ABANDON_RESUME,
                Effect.RELEASE_WIFI_LOCKS, Effect.ANNOUNCE_SUSPENDED, Effect.SERVICE_SUSPENDED);
    }

    private static List<Effect> effects(Effect... effects) {
        return Arrays.asList(effects);
    }
}
