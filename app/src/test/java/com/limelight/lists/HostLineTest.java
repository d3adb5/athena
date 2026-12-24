package com.limelight.lists;

import static org.junit.Assert.assertEquals;

import android.view.KeyEvent;

import com.limelight.nvstream.http.ComputerDetails;

import org.junit.Test;

public class HostLineTest {
    @Test
    public void whatAHostsLineSays() {
        ComputerDetails.State online = ComputerDetails.State.ONLINE;
        assertEquals(HostLine.Kind.REFRESHING, HostLine.of(ComputerDetails.State.UNKNOWN, true, false, 5));
        assertEquals(HostLine.Kind.ASLEEP, HostLine.of(ComputerDetails.State.OFFLINE, true, true, 5));
        assertEquals(HostLine.Kind.NOT_PAIRED, HostLine.of(online, false, false, 5));
        assertEquals("a problem before the game", HostLine.Kind.TROUBLE, HostLine.of(online, true, true, 5));
        assertEquals(HostLine.Kind.PLAYING, HostLine.of(online, true, false, 5));
        assertEquals(HostLine.Kind.READY, HostLine.of(online, true, false, 0));
    }

    @Test
    public void theListsButtons() {
        assertEquals(ListKeys.ACTIONS, ListKeys.of(KeyEvent.KEYCODE_BUTTON_X, false));
        assertEquals(ListKeys.ADD_HOST, ListKeys.of(KeyEvent.KEYCODE_BUTTON_Y, true));
        assertEquals("not the space Android makes of it", ListKeys.NOTHING,
                ListKeys.of(KeyEvent.KEYCODE_BUTTON_Y, false));
        assertEquals(ListKeys.SETTINGS, ListKeys.of(KeyEvent.KEYCODE_BUTTON_START, false));
        assertEquals(ListKeys.OTHER, ListKeys.of(KeyEvent.KEYCODE_BUTTON_A, true));
        assertEquals(ListKeys.OTHER, ListKeys.of(KeyEvent.KEYCODE_BUTTON_B, true));
    }
}
