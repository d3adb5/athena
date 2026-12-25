package com.limelight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.os.Looper;
import android.view.View;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.computers.ComputerManagerService;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.stream.GameSwitch;
import com.limelight.utils.Cocoon;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.time.Duration;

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

    /** A launch of {@code app} by a launcher of package {@code creator} that adds Cocoon's "kept" intent. */
    private static ActivityController<ShortcutTrampoline> launchFrom(String creator, String app) {
        Application context = ApplicationProvider.getApplicationContext();
        PendingIntent kept = PendingIntent.getBroadcast(context, 0, new Intent("kept"), PendingIntent.FLAG_IMMUTABLE);
        Shadows.shadowOf(kept).setCreatorPackage(creator);
        return Robolectric.buildActivity(ShortcutTrampoline.class, new Intent().putExtra(AppView.UUID_EXTRA, PC)
                .putExtra(Game.EXTRA_APP_UUID, app).putExtra(Cocoon.EXTRA_KEPT, kept)).create();
    }

    // Never created here, as in the other tests: only what Disconnect reads
    private void liveStreamCanEnd() throws Exception {
        Field prefs = Game.class.getDeclaredField("prefConfig");
        prefs.setAccessible(true);
        prefs.set(game, PreferenceConfiguration.readPreferences(game));
    }

    private static long toldKept() {
        Application context = ApplicationProvider.getApplicationContext();
        return Shadows.shadowOf(context).getBroadcastIntents().stream()
                .filter(i -> "kept".equals(i.getAction())).count();
    }

    @Test
    public void cocoonHearsWhenThePickedGameDoesNotStart() {
        ActivityController<ShortcutTrampoline> launch = launchFrom(Cocoon.PACKAGES.get(0), OTHER);
        launch.get().cancelled();
        assertTrue(launch.get().isFinishing());
        assertFalse("The stream stays as it was", game.isFinishing());
        launch.destroy();
        assertEquals(1, toldKept());
    }

    @Test
    public void cocoonHearsNothingOnceAGameIsInFront() {
        launchFrom(Cocoon.PACKAGES.get(0), GAME).destroy(); // back to its live stream
        assertEquals(0, toldKept());
    }

    @Test
    public void onlyACocoonIsTold() {
        ActivityController<ShortcutTrampoline> launch = launchFrom("com.example.other", OTHER);
        launch.get().cancelled();
        launch.destroy();
        assertEquals(0, toldKept());
    }

    @Test
    public void theOtherStreamEndsBeforeTheNewGameStarts() throws Exception {
        liveStreamCanEnd();
        ActivityController<ShortcutTrampoline> launch = launchFrom(Cocoon.PACKAGES.get(0), OTHER);
        launch.get().startGame(GameSwitch.Step.END_STREAM_FIRST, new Intent(launch.get(), Game.class));
        assertTrue(game.isFinishing());
        assertFalse("Black until it is gone", launch.get().isFinishing());
        assertNull(Shadows.shadowOf(launch.get()).getNextStartedActivity());
        Game.instance = null;
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        assertEquals(Game.class.getName(),
                Shadows.shadowOf(launch.get()).getNextStartedActivity().getComponent().getClassName());
        assertTrue(launch.get().isFinishing());
        launch.destroy();
        assertEquals(0, toldKept());
    }

    @Test
    public void aStreamThatDoesNotEndHoldsNothingUpForLong() throws Exception {
        liveStreamCanEnd();
        ActivityController<ShortcutTrampoline> launch = launchFrom(Cocoon.PACKAGES.get(0), OTHER);
        launch.get().startGame(GameSwitch.Step.END_STREAM_FIRST, new Intent(launch.get(), Game.class));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));
        assertTrue(launch.get().isFinishing());
        assertEquals(Game.class.getName(),
                Shadows.shadowOf(launch.get()).getNextStartedActivity().getComponent().getClassName());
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
