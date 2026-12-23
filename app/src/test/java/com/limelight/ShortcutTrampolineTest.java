package com.limelight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.computers.ComputerManagerService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** Whether a game's shortcut asks the host (binds the computer manager) or goes straight back to its live stream. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = com.limelight.shadows.ShadowMoonBridge.class)
public class ShortcutTrampolineTest {
    private static final String PC = "11111111-1111-1111-1111-111111111111";
    private static final String GAME = "22222222-2222-2222-2222-222222222222";
    private static final String OTHER = "33333333-3333-3333-3333-333333333333";

    private Game game;

    @Before
    public void liveStream() {
        game = Robolectric.buildActivity(Game.class, new Intent().putExtra(Game.EXTRA_PC_UUID, PC)
                .putExtra(Game.EXTRA_APP_UUID, GAME).putExtra(Game.EXTRA_APP_ID, 5)).get();
        game.connected = true;
        Game.instance = game;
    }

    @After
    public void noStream() {
        Game.instance = null;
    }

    private static ShortcutTrampoline launch(String app) {
        return Robolectric.buildActivity(ShortcutTrampoline.class, new Intent()
                .putExtra(AppView.UUID_EXTRA, PC).putExtra(Game.EXTRA_APP_UUID, app)).create().get();
    }

    private static void assertPolls(ShortcutTrampoline trampoline) {
        assertNull(Shadows.shadowOf(trampoline).getNextStartedActivity());
        assertEquals(1, Shadows.shadowOf(trampoline.getApplication()).getBoundServiceConnections().size());
    }

    @Test
    public void theLiveStreamsShortcutGoesBackWithoutAPoll() {
        ShortcutTrampoline trampoline = launch(GAME);
        Intent started = Shadows.shadowOf(trampoline).getNextStartedActivity();
        assertEquals(Game.class.getName(), started.getComponent().getClassName());
        assertTrue(started.getBooleanExtra(Game.EXTRA_RETURN_TO_STREAM, false));
        assertTrue(trampoline.isFinishing());
        assertTrue(Shadows.shadowOf(trampoline.getApplication()).getBoundServiceConnections().isEmpty());
    }

    @Test
    public void anotherGameAsksTheHostForTheReminder() {
        assertPolls(launch(OTHER));
    }

    @Test
    public void aStreamThatIsNotConnectedAsksTheHost() {
        game.connected = false;
        assertPolls(launch(GAME));
    }

    @Test
    public void theLocalFallbackAsksTheHost() {
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext()).edit()
                .putString("list_local_fallback", "gamenative").commit();
        assertPolls(launch(GAME));
    }
}
