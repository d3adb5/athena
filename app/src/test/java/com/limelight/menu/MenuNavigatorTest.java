package com.limelight.menu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.limelight.menu.MenuNavigator.Step;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class MenuNavigatorTest {
    private final List<String> ran = new ArrayList<>();
    private boolean mic;
    private MenuItem microphone;
    private MenuItem zoom;
    private MenuItem keys;
    private MenuItem disconnect;
    private MenuItem quit;
    private MenuNavigator menu;

    @Before
    public void setUp() {
        microphone = MenuItem.toggle(0, "Microphone", () -> mic, () -> mic = !mic);
        zoom = MenuItem.toggle(0, "Zoom", () -> false, () -> ran.add("zoom"));
        MenuPage more = new MenuPage("Send keys")
                .add(MenuItem.action(0, "Same", () -> ran.add("first")))
                .add(MenuItem.action(0, "Same", () -> ran.add("second")));
        keys = MenuItem.page(0, "Send keys", more);
        disconnect = MenuItem.action(0, "Disconnect", () -> ran.add("disconnect"));
        quit = MenuItem.question(0, "Quit the game", "Quit?", "Lost.", "Stay", "Quit", () -> ran.add("quit"));
        MenuPage first = new MenuPage(null);
        first.rounds.add(microphone);
        first.rounds.add(zoom);
        first.add(keys);
        first.last.add(disconnect);
        first.last.add(quit);
        menu = new MenuNavigator(first);
    }

    @Test
    public void startsOnTheMicrophoneAndASwitchLeavesTheMenuOpen() {
        assertSame(microphone, menu.focus());
        assertEquals(Step.CHANGED, menu.press());
        assertTrue(mic);
        assertEquals(Step.CHANGED, menu.press());
        assertFalse(mic);
        assertSame(microphone, menu.focus());
    }

    @Test
    public void movesThroughTheSwitchesAndTheRowsAndStopsAtTheEnds() {
        assertEquals(Step.NOTHING, menu.move(0, -1));
        assertEquals(Step.NOTHING, menu.move(-1, 0));
        assertEquals(Step.FOCUS, menu.move(1, 0));
        assertSame(zoom, menu.focus());
        assertEquals(Step.NOTHING, menu.move(1, 0));
        menu.move(0, 1);
        assertSame(keys, menu.focus());
        assertEquals(Step.NOTHING, menu.move(1, 0));
        menu.move(0, 1);
        assertSame(disconnect, menu.focus());
        menu.move(0, 1);
        assertSame(quit, menu.focus());
        assertEquals(Step.NOTHING, menu.move(0, 1));
    }

    @Test
    public void ofTwoEqualLabelsThePressedOneRuns() {
        menu.move(0, 1);
        assertEquals(Step.PAGE_IN, menu.press());
        menu.move(0, 1);
        assertEquals(Step.RUN, menu.press());
        assertTrue(ran.isEmpty()); // once the menu is gone
        menu.picked().run();
        assertEquals(List.of("second"), ran);
    }

    @Test
    public void backGoesOneLevelToTheRowThatOpenedThePageThenCloses() {
        menu.move(0, 1);
        menu.press();
        assertEquals("Send keys", menu.page().title);
        menu.move(0, 1);
        assertEquals(Step.PAGE_OUT, menu.back());
        assertNull(menu.page().title);
        assertSame(keys, menu.focus());
        assertEquals(Step.CLOSE, menu.back());
    }

    @Test
    public void quitAsksWithTheFocusOnStaying() {
        menu.tap(quit);
        assertSame(quit, menu.asked());
        assertFalse(menu.onGo());
        assertEquals(Step.NOTHING, menu.move(0, 1)); // nothing else to go to
        assertEquals(Step.ASK_OVER, menu.press());
        assertNull(menu.asked());
        assertSame(quit, menu.focus());

        assertEquals(Step.ASK, menu.press());
        assertEquals(Step.ASK_OVER, menu.back());

        menu.press();
        assertEquals(Step.FOCUS, menu.move(1, 0));
        assertTrue(menu.onGo());
        assertEquals(Step.RUN, menu.press());
        menu.picked().run();
        assertEquals(List.of("quit"), ran);
    }

    @Test
    public void anotherAnswerIsAskedAfreshAndATapElsewhereEndsTheQuestion() {
        menu.tap(quit);
        menu.move(1, 0);
        menu.back();
        menu.press();
        assertFalse(menu.onGo());
        assertEquals(Step.CHANGED, menu.tap(microphone));
        assertNull(menu.asked());
        assertEquals(Step.NOTHING, menu.answer(true));
    }

    @Test
    public void theFocusedEntryScrollsIntoView() {
        // 300 high, 600 of content, 6 around the entry, the first 60 bring the top back
        assertEquals(0, MenuNavigator.reveal(0, 300, 600, 100, 144, 6, 60));
        assertEquals(50, MenuNavigator.reveal(0, 300, 600, 300, 344, 6, 60));
        assertEquals(300, MenuNavigator.reveal(0, 300, 600, 560, 600, 6, 60));
        assertEquals(194, MenuNavigator.reveal(300, 300, 600, 200, 244, 6, 60));
        assertEquals(0, MenuNavigator.reveal(300, 300, 600, 44, 88, 6, 60));
        assertEquals(0, MenuNavigator.reveal(0, 300, 200, 150, 194, 6, 60));
    }
}
