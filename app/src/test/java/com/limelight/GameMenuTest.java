package com.limelight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import android.content.Context;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.binding.input.GameInputDevice;
import com.limelight.menu.MenuItem;
import com.limelight.menu.MenuNavigator;
import com.limelight.menu.MenuPage;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** What the stream's menu holds; how it moves and closes: menu/MenuNavigatorTest and StreamMenuTest. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33}, shadows = {ShadowMoonBridge.class})
public class GameMenuTest {
    private Context app;
    private Game game;

    @Before
    public void setUp() {
        app = ApplicationProvider.getApplicationContext();
        // A stream that only answers as a context
        game = mock(Game.class, call -> {
            try {
                return Context.class.getMethod(call.getMethod().getName(), call.getMethod().getParameterTypes())
                        .invoke(app, call.getRawArguments());
            } catch (NoSuchMethodException e) {
                return Mockito.RETURNS_DEFAULTS.answer(call);
            }
        });
        game.allowChangeMouseMode = true;
        doReturn(true).when(game).hasWindowFocus();
        doReturn("Copper Lighthouse").when(game).getAppName();
    }

    private MenuPage open(GameInputDevice device) {
        return new GameMenu(game).firstPage(device);
    }

    private static List<String> labels(List<MenuItem> items) {
        return items.stream().map(item -> item.label).collect(Collectors.toList());
    }

    private static MenuItem named(MenuPage page, String label) {
        return page.rows.stream().filter(item -> item.label.equals(label)).findFirst().get();
    }

    @Test
    public void theFirstPage() {
        doReturn(new ArrayList<>(List.of("Night mode"))).when(game).getServerCmds();
        MenuPage page = open(null);
        assertEquals(List.of("Microphone", "Statistics", "Keyboard", "Zoom"), labels(page.rounds));
        assertEquals(List.of("Clipboard", "Send keys", "Server commands", "More"), labels(page.rows));
        assertEquals(List.of("Disconnect", "Quit the game"), labels(page.last));
        assertEquals("Quit Copper Lighthouse?", page.last.get(1).question);
        assertEquals("Microphone", new MenuNavigator(page).focus().label);
    }

    @Test
    public void whatHasNothingToOfferIsHidden() {
        PreferenceManager.getDefaultSharedPreferences(app).edit()
                .putBoolean("checkbox_enable_clear_default_special_button", true).commit();
        assertEquals(List.of("Clipboard", "More"), labels(open(null).rows)); // the host sent no commands
        assertFalse(labels(named(open(null), "More").page.rows).contains("Controller as mouse"));
    }

    @Test
    public void theSecondOfTwoEqualCommandsRunsAsTheSecond() {
        doReturn(new ArrayList<>(List.of("Same", "Same"))).when(game).getServerCmds();
        MenuPage page = open(null);
        MenuNavigator menu = new MenuNavigator(page);
        menu.tap(named(page, "Server commands"));
        menu.move(0, 1);
        assertEquals(MenuNavigator.Step.RUN, menu.press());
        verify(game, never()).sendExecServerCmd(anyInt());
        menu.picked().run();
        verify(game).sendExecServerCmd(1);
    }

    @Test
    public void aControllersOptionIsASwitchWithItsState() {
        boolean[] mouse = {false};
        MenuPage more = named(open(() -> List.of(new GameMenu.MenuOption("Controller as mouse", () -> mouse[0],
                () -> mouse[0] = !mouse[0]))), "More").page;
        MenuItem item = named(more, "Controller as mouse");
        MenuNavigator menu = new MenuNavigator(more);
        assertEquals(MenuNavigator.Step.CHANGED, menu.tap(item));
        assertTrue(item.state.on());
    }

    @Test
    public void anExternalDisplayOffersNoTouchAndNoRotation() {
        doReturn(true).when(game).isOnExternalDisplay();
        MenuPage more = named(new GameMenu(game, app).firstPage(null), "More").page;
        assertFalse(labels(more.rows).contains("Rotate the screen"));
        assertEquals(List.of("Touchpad", "Game touchpad", "Off", "Local mouse cursor"),
                labels(named(more, "Touch screen works as").page.rows));
        assertTrue(labels(named(open(null), "More").page.rows).contains("Rotate the screen"));
    }

    @Test
    public void quittingAskedAlreadyInTheMenu() {
        MenuPage page = open(null);
        MenuNavigator menu = new MenuNavigator(page);
        menu.tap(page.last.get(1));
        menu.answer(true);
        menu.picked().run();
        verify(game).quitNow();
        verify(game, never()).quit();
    }
}
