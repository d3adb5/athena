package com.limelight.stream;

import android.content.Intent;

import com.limelight.Game;
import com.limelight.utils.StreamIdentity;

/**
 * The running stream as Athena's own code outside Game sees it (shortcut actions, the session notification, Cocoon's
 * launch): only what they ask of it. Backed by Game.instance, which upstream's code still reads. Main thread only,
 * as Game sets and clears it there; a Stream is for the call at hand, never kept.
 */
public final class StreamRegistry {
    public interface Stream {
        /** Connected and not finishing: Disconnect would end something. */
        boolean live();

        /** Its task must stay: connecting, connected, suspended, or continuing a suspended stream. */
        boolean holdsStream();

        int taskId();

        /** Whether it streams this app of this host (utils/StreamIdentity). */
        boolean shows(String pcUuid, String appUuid, int appId);

        /** Ends the stream; the game keeps running on the host. Main thread. */
        void disconnect();
    }

    private StreamRegistry() {}

    /** The stream's Game, connected or not; null without one. */
    public static Stream current() {
        Game game = Game.instance;
        return game == null ? null : new GameStream(game);
    }

    /** The stream if it is live, else null. */
    public static Stream live() {
        Stream stream = current();
        return stream != null && stream.live() ? stream : null;
    }

    private static final class GameStream implements Stream {
        private final Game game;

        GameStream(Game game) {
            this.game = game;
        }

        @Override
        public boolean live() {
            return game.connected && !game.isFinishing();
        }

        @Override
        public boolean holdsStream() {
            return game.holdsStream();
        }

        @Override
        public int taskId() {
            return game.getTaskId();
        }

        @Override
        public boolean shows(String pcUuid, String appUuid, int appId) {
            Intent current = game.getIntent();
            return StreamIdentity.same(pcUuid, current.getStringExtra(Game.EXTRA_PC_UUID),
                    appUuid, current.getStringExtra(Game.EXTRA_APP_UUID),
                    appId, current.getIntExtra(Game.EXTRA_APP_ID, 0));
        }

        @Override
        public void disconnect() {
            game.disconnect();
        }
    }
}
