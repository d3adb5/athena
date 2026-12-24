package com.limelight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.view.View;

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

    // Android draws no starting window for a translucent or preview-less theme: the frontend would show meanwhile.
    private static void assertCoversTheFrontend(android.app.Activity activity) {
        int[] attrs = {android.R.attr.windowIsTranslucent, android.R.attr.windowDisablePreview,
                android.R.attr.windowSplashScreenBackground};
        for (int i = 0; i < attrs.length; i++) {
            TypedArray value = activity.obtainStyledAttributes(new int[]{attrs[i]});
            if (i == 2) {
                assertEquals(Color.BLACK, value.getColor(0, Color.RED));
            } else {
                assertFalse(value.getBoolean(0, false));
            }
            value.recycle();
        }
    }

    @Test
    public void theFrontendIsCoveredFromTheStart() {
        ShortcutTrampoline trampoline = launch(OTHER);
        assertCoversTheFrontend(trampoline);
        assertCoversTheFrontend(game);
        TypedArray background = trampoline.obtainStyledAttributes(new int[]{android.R.attr.windowBackground});
        assertEquals(Color.BLACK, background.getColor(0, Color.RED));
        background.recycle();
    }

    @Test
    public void theLogoWaitsAndLeavesForADialog() {
        ShortcutTrampoline trampoline = launch(OTHER);
        View logo = trampoline.findViewById(R.id.launchCurtainLogo);
        assertEquals(View.VISIBLE, logo.getVisibility());
        assertEquals(0f, logo.getAlpha(), 0f);
        trampoline.onWindowFocusChanged(false);
        assertEquals(View.INVISIBLE, logo.getVisibility());
        trampoline.onWindowFocusChanged(true);
        assertEquals(View.VISIBLE, logo.getVisibility());
        trampoline.finish();
        trampoline.onWindowFocusChanged(false);
        assertEquals("Kept until Game has drawn", View.VISIBLE, logo.getVisibility());
    }

    @Test
    public void theLogoSettingOffLeavesBlackAlone() {
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext()).edit()
                .putBoolean("checkbox_launch_animation", false).commit();
        ShortcutTrampoline trampoline = launch(OTHER);
        trampoline.onWindowFocusChanged(true);
        assertEquals(View.GONE, trampoline.findViewById(R.id.launchCurtainLogo).getVisibility());
        assertEquals(View.GONE, trampoline.findViewById(R.id.launchCurtainRing).getVisibility());
    }
}
