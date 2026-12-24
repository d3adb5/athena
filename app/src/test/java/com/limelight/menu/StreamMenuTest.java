package com.limelight.menu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;

import com.limelight.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33}, qualifiers = "w835dp-h470dp-land-xhdpi")
public class StreamMenuTest {
    private final List<String> ran = new ArrayList<>();
    private boolean mic;
    private int asked;
    private StreamMenu menu;

    @Before
    public void open() {
        MenuPage first = new MenuPage(null);
        first.rounds.add(MenuItem.toggle(R.drawable.ic_stream_menu_mic, "Microphone", () -> mic, () -> mic = !mic));
        first.add(MenuItem.page(R.drawable.ic_stream_menu_keyboard, "Send keys", new MenuPage("Send keys")
                .add(MenuItem.action(R.drawable.ic_stream_menu_keyboard, "Esc",
                        () -> ran.add("esc, open " + menu.isShowing())))));
        first.last.add(MenuItem.question(R.drawable.ic_stream_menu_quit, "Quit the game", "Quit?", "Lost.", "Stay",
                "Quit", () -> ran.add("quit")));
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        menu = new StreamMenu(activity, first, "Game", "Streaming from PC",
                () -> {
                    asked++;
                    return new String[]{"120.0", "4", "2.1", "48"};
                });
        menu.show();
        settle();
    }

    @Test
    public void aSwitchStaysAndAnActionRunsOnceTheMenuIsGone() {
        press(KeyEvent.KEYCODE_BUTTON_A);
        assertTrue(mic);
        assertTrue(menu.isOpen());

        press(KeyEvent.KEYCODE_DPAD_DOWN);
        press(KeyEvent.KEYCODE_BUTTON_A);
        assertTrue(menu.isOpen());
        press(KeyEvent.KEYCODE_BUTTON_A);
        assertEquals(List.of("esc, open false"), ran);
        assertFalse(menu.isOpen());
    }

    @Test
    public void bClosesPageThenMenuOnItsRelease() {
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        press(KeyEvent.KEYCODE_BUTTON_A);
        press(KeyEvent.KEYCODE_BUTTON_B);
        assertTrue(menu.isOpen());
        key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_B);
        settle();
        assertTrue(menu.isOpen());
        key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_B);
        assertFalse(menu.isOpen());
        settle();
        assertFalse(menu.isShowing());
        assertTrue(ran.isEmpty());
    }

    @Test
    public void theReleaseOfThePressThatOpenedTheMenuIsNotItsOwn() {
        key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_B);
        settle();
        assertTrue(menu.isOpen());
    }

    @Test
    public void quitNeedsItsSecondAnswer() {
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        press(KeyEvent.KEYCODE_BUTTON_A);
        press(KeyEvent.KEYCODE_BUTTON_A); // stay
        assertTrue(menu.isOpen());
        press(KeyEvent.KEYCODE_BUTTON_A);
        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        press(KeyEvent.KEYCODE_BUTTON_A);
        assertEquals(List.of("quit"), ran);
    }

    @Test
    public void droppedWithTheStreamItRunsNothing() {
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        press(KeyEvent.KEYCODE_BUTTON_A);
        key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A);
        key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_A);
        menu.drop();
        settle();
        assertFalse(menu.isShowing());
        assertTrue(ran.isEmpty());
    }

    @Test
    public void theStatusLineIsReadOnlyWhileTheMenuCanBeSeen() {
        int before = asked;
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertTrue(asked >= before + 2);

        // Behind another app, the stream kept there
        menu.getWindow().getDecorView().dispatchWindowVisibilityChanged(View.GONE);
        before = asked;
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5));
        assertEquals(before, asked);

        menu.getWindow().getDecorView().dispatchWindowVisibilityChanged(View.VISIBLE);
        assertEquals(before + 1, asked);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertTrue(asked >= before + 3);
    }

    private void press(int code) {
        key(KeyEvent.ACTION_DOWN, code);
        key(KeyEvent.ACTION_UP, code);
        settle();
    }

    private void key(int action, int code) {
        assertTrue(menu.dispatchKeyEvent(new KeyEvent(action, code)));
    }

    // Not idle(): the status line asks again every second for as long as it shows
    private static void settle() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400));
    }
}
