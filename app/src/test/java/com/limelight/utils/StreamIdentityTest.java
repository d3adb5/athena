package com.limelight.utils;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StreamIdentityTest {
    private static final String PC = "4BFE6951-352C-1002-879F-6B349CA226CA";
    private static final String TOEM = "5354454D-0000-4000-8000-00000013F3BC";
    private static final String DEVIL = "5354454D-0000-4000-8000-000000317AFE";

    @Test
    public void anotherShortcutGameIsAnotherStream() {
        // Both .art launches have id -1: the UUIDs must decide
        assertFalse(StreamIdentity.same(PC, PC, TOEM, DEVIL, -1, -1));
    }

    @Test
    public void sameShortcutAgainIsTheSameStream() {
        assertTrue(StreamIdentity.same(PC, PC, TOEM, TOEM, -1, -1));
    }

    @Test
    public void shortcutAndAppGridMatchByUuid() {
        assertTrue(StreamIdentity.same(PC, PC, TOEM.toLowerCase(), TOEM, -1, 1234));
    }

    @Test
    public void anotherHostIsAnotherStream() {
        assertFalse(StreamIdentity.same("other", PC, TOEM, TOEM, 5, 5));
    }

    @Test
    public void idsDecideWithoutUuids() {
        assertTrue(StreamIdentity.same(PC, PC, null, TOEM, 5, 5));
        assertFalse(StreamIdentity.same(PC, PC, null, TOEM, 5, 6));
    }

    @Test
    public void noRealIdAndNoUuidIsNotTheSameStream() {
        assertFalse(StreamIdentity.same(PC, PC, null, null, -1, -1));
        assertFalse(StreamIdentity.same(PC, PC, "", TOEM, 0, 0));
    }

    @Test
    public void anIntentWithoutAHostReturnsToTheStream() {
        assertTrue(StreamIdentity.same(null, PC, null, TOEM, 0, 1));
    }
}
