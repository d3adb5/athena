package com.limelight.preferences;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ExplanationsTest {
    private final Explanations explanations = new Explanations();

    private boolean byPad(String row, boolean focused) {
        return explanations.open(row, focused, true, false);
    }

    private boolean byTouch(String row) {
        return explanations.open(row, false, true, true);
    }

    @Test
    public void thePadOpensTheFocusedRowOnly() {
        assertTrue(byPad("a", true));
        assertFalse(byPad("b", false));
        explanations.focused("a", false);
        assertFalse(byPad("a", false));
        assertTrue("a paragraph is never closed", explanations.open(null, false, false, false));
    }

    @Test
    public void aTouchKeepsWhatThePadLeftOpen() {
        explanations.focused("a", false);
        assertTrue(byTouch("a"));
        assertFalse(byTouch("b"));
        explanations.focused(null, true); // the list takes the focus in touch mode
        assertTrue(byTouch("a"));
    }

    @Test
    public void aTouchFromTheCategoriesOpensNone() {
        explanations.focused(null, false);
        assertFalse(byTouch("a"));
        assertFalse(byTouch(null));
    }

    @Test
    public void aPageThePadWasNotOnIsAllOpenByTouch() {
        assertTrue(byTouch("a"));
        explanations.focused("a", false);
        explanations.page(true);
        assertTrue(byTouch("b"));
        explanations.page(false);
        assertFalse(byTouch("b"));
    }
}
