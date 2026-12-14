package com.limelight.stream;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Game's stream life cycle (docs/athena-background.md, athena-screen-off.md): callbacks in as events, effects out
 *  in order; CONTINUE last = the caller's own code goes on. Plain Java; main thread, but waitingForNetwork(). */
public final class StreamLifecycle {
    public enum State {
        /** Before the connection is up (or left before it came up). */
        CONNECTING,
        /** Continuing a suspended stream: until a network and the host answer (B leaves). */
        WAITING_NETWORK,
        /** Continuing a suspended stream: connecting, resume only. */
        RESUMING,
        /** Connected, in front. */
        STREAMING,
        /** Connected behind another app: muted, microphone and sensors off, video parked. */
        BACKGROUND,
        /** BACKGROUND, and the Ares host stopped sending. */
        HOST_PAUSED,
        /** Disconnected without quitting at screen off; the activity and its task wait for the return. */
        SUSPENDED,
        /** Being recreated to continue the suspended stream: nothing ends, clears or reconnects here. */
        RECREATING,
        /** Disconnected for good; the activity is finishing or shows why. */
        ENDED
    }

    // STOP_CONNECTION and DISCONNECT_KEEPING_GAME call back stopConnection(), SEND_HOST_PAUSE hostPaused()
    public enum Effect {
        /** The caller's code goes on. */
        CONTINUE,
        START_CONNECTION,
        STOP_CONNECTION,
        /** stopConnection(true): the host keeps the game, the session service stays. */
        DISCONNECT_KEEPING_GAME,
        ANNOUNCE_ACTIVE,
        ANNOUNCE_PAUSED,
        ANNOUNCE_SUSPENDED,
        CLOSE_SESSION,
        SCHEDULE_HOST_PAUSE,
        CANCEL_HOST_PAUSE,
        SEND_HOST_PAUSE,
        SEND_HOST_RESUME,
        PAUSE_AUDIO,
        MUTE,
        UNMUTE,
        STOP_MIC,
        START_MIC,
        SENSORS_OFF,
        SENSORS_ON,
        HIDE_SYSTEM_UI,
        SUPPRESS_FAILURE_DIALOG,
        SAVE_RECORD,
        CLEAR_RECORD,
        RELEASE_WIFI_LOCKS,
        START_SERVICE,
        STOP_SERVICE,
        SERVICE_SUSPENDED,
        LIST_IN_RECENTS,
        ASK_NOTIFICATIONS,
        CURTAIN_CONTINUING,
        TOAST_ENDED_BEHIND,
        LOAD_NOTICE_STYLE,
        RECREATE,
        FINISH,
        LOG_BACKGROUND("Stream continues in the background"),
        LOG_FOREGROUND("Stream back in the foreground"),
        LOG_SUSPENDING("Screen off: suspending the stream (disconnect without quitting)"),
        LOG_CONTINUING("Back to the suspended stream: continuing it"),
        LOG_ENDING_BEHIND("Screen off: ending the stream kept in the background"),
        LOG_ANOTHER_STREAM("Another stream was launched: ending this one first"),
        LOG_CONNECTED_AFTER_LEAVING("Connected after leaving: stopping the stream");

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

        boolean changingConfigurations();
    }

    private static final List<Effect> NONE = Collections.emptyList();
    private static final List<Effect> CONTINUE = Collections.singletonList(Effect.CONTINUE);

    private final Conditions conditions;
    private final boolean resumeOnly;
    private volatile State state;
    // Another app is in front; outlives the connection into SUSPENDED and ENDED (a later screen off ends those)
    private boolean behind;
    // WAITING_NETWORK: the surface asked to connect, done once the host answers
    private boolean connectAsked;

    /** @param resumeOnly continues a suspended stream (SuspendedStream matched): resume its game only */
    public StreamLifecycle(Conditions conditions, boolean resumeOnly) {
        this.conditions = conditions;
        this.resumeOnly = resumeOnly;
        state = resumeOnly ? State.WAITING_NETWORK : State.CONNECTING;
    }

    public State state() {
        return state;
    }

    public boolean resumeOnly() {
        return resumeOnly;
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

    /** Connected or suspended, or continuing a suspended stream: the task must stay. */
    public boolean holdsStream() {
        return connected() || state == State.SUSPENDED || resumeOnly;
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

    /** startConnection(): CONTINUE connects now; while waiting for the network it connects once that is up. */
    public List<Effect> connect() {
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

    /** connectionStarted() while finishing or destroyed: stop what has just come up. */
    public List<Effect> connectedAfterLeaving() {
        state = State.STREAMING;
        return effects(Effect.LOG_CONNECTED_AFTER_LEAVING, Effect.STOP_CONNECTION);
    }

    /** connectionStarted(): connected, in front. */
    public List<Effect> connectionStarted() {
        state = State.STREAMING;
        return NONE;
    }

    /** The end of connectionStarted(): the session service keeps a stream that may go behind another app. */
    public List<Effect> streamStarted() {
        if (conditions.backgroundSession() && !conditions.externalDisplay()) {
            return effects(Effect.START_SERVICE, Effect.LIST_IN_RECENTS, Effect.ASK_NOTIFICATIONS);
        }
        return NONE;
    }

    /** stopConnection(): CONTINUE while there is a connection to stop (upstream's part). */
    public List<Effect> stopConnection(boolean suspending) {
        if (!connected()) {
            return effects(Effect.STOP_MIC, Effect.CANCEL_HOST_PAUSE);
        }
        state = suspending ? State.SUSPENDED : State.ENDED;
        return effects(Effect.STOP_MIC, Effect.CANCEL_HOST_PAUSE, Effect.CONTINUE);
    }

    /** connectionTerminated(), after its stopConnection(): CONTINUE shows upstream's dialog or finishes. */
    public List<Effect> terminated() {
        if (behind) {
            // Nobody sees a dialog behind another app: say so and let Cocoon see the game end
            return effects(Effect.TOAST_ENDED_BEHIND, Effect.FINISH);
        }
        return CONTINUE;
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
            return suspend();
        }
        return CONTINUE;
    }

    /** onStart(). */
    public List<Effect> started() {
        if (behind && state != State.SUSPENDED) {
            return leaveBackground();
        }
        return NONE;
    }

    /** onResume(), after onNewIntent, which may have ended the stream for another one. */
    public List<Effect> resumed() {
        if (state != State.SUSPENDED) {
            return effects(Effect.LOAD_NOTICE_STYLE);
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
        if (!behind) {
            return NONE;
        }
        if (canSuspend()) {
            return suspend();
        }
        return effects(Effect.LOG_ENDING_BEHIND, Effect.FINISH);
    }

    /** The background pause timer: SEND_HOST_PAUSE while still behind. */
    public List<Effect> pauseDue() {
        return behind && connected() ? effects(Effect.SEND_HOST_PAUSE) : NONE;
    }

    /** The host took the pause message. */
    public List<Effect> hostPaused() {
        if (state == State.BACKGROUND) {
            state = State.HOST_PAUSED;
        }
        return effects(Effect.PAUSE_AUDIO);
    }

    /** onNewIntent(): another stream ends this one (CONTINUE: relaunch it after onDestroy and finish). */
    public List<Effect> launched(boolean sameStream) {
        return sameStream ? NONE : effects(Effect.LOG_ANOTHER_STREAM, Effect.CONTINUE);
    }

    /** onDestroy(): ended for good (Disconnect, swiped away, another stream), which a recreate() isn't. */
    public List<Effect> destroyed() {
        if (conditions.finishing() && state != State.RECREATING) {
            return effects(Effect.CLEAR_RECORD, Effect.CLOSE_SESSION, Effect.STOP_SERVICE);
        }
        return NONE;
    }

    /** The background session setting changed during the stream: the service keeps the process behind apps. */
    public List<Effect> backgroundSettingChanged() {
        if (!connected() || conditions.externalDisplay()) {
            return NONE;
        }
        return conditions.backgroundSession() ? effects(Effect.START_SERVICE, Effect.LIST_IN_RECENTS)
                : effects(Effect.STOP_SERVICE);
    }

    /** The notification permission's answer: the service posted its notification before the grant, unseen. */
    public List<Effect> notificationsAnswered(boolean granted) {
        return connected() && conditions.backgroundSession() && granted ? effects(Effect.START_SERVICE) : NONE;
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
    private List<Effect> suspend() {
        return effects(Effect.LOG_SUSPENDING, Effect.SUPPRESS_FAILURE_DIALOG, Effect.SAVE_RECORD,
                Effect.DISCONNECT_KEEPING_GAME, Effect.RELEASE_WIFI_LOCKS, Effect.ANNOUNCE_SUSPENDED,
                Effect.SERVICE_SUSPENDED);
    }

    private static List<Effect> effects(Effect... effects) {
        return Arrays.asList(effects);
    }
}
