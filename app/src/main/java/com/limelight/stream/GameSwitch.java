package com.limelight.stream;

import java.util.Objects;

/**
 * What a shortcut's launch does with the game and the stream that are there already: at most one question
 * (RunningGameReminder), asked only where the host would quit a running game. Plain Java.
 */
public final class GameSwitch {
    public enum Step {
        /** Start it: nothing is in the way, or it is the game that runs. */
        START,
        /** Start it once the stream of the other game has ended, behind the black launch screen. */
        END_STREAM_FIRST,
        /** The host runs another game: Continue it, Quit it and start the new one, or Cancel. */
        ASK
    }

    private GameSwitch() {}

    /** The host answered: what it runs (id 0 = nothing), what was asked for, whether a stream of another game is up. */
    public static Step onHostAnswer(int runningId, String runningUuid, int appId, String appUuid,
                                    boolean otherStream) {
        boolean free = runningId == 0 || runningId == appId || Objects.equals(runningUuid, appUuid);
        return free ? confirmed(otherStream) : Step.ASK;
    }

    /** "Quit it and start": never a second question. */
    public static Step confirmed(boolean otherStream) {
        return otherStream ? Step.END_STREAM_FIRST : Step.START;
    }

    /**
     * Cancelled: whether the task goes behind instead of showing the stream under the question. Only for a launcher
     * that left the stream alone ({@code offersKept}, it is what to return to), with the stream in this task.
     */
    public static boolean goesBehind(boolean offersKept, int streamTask, int ownTask) {
        return offersKept && streamTask != -1 && streamTask == ownTask;
    }
}
