package com.limelight.binding.input;

import static org.junit.Assert.assertEquals;

import com.limelight.nvstream.input.ControllerPacket;

import org.junit.Test;

public class PaddlesTest {
    @Test
    public void xpadPaddlesFollowSdlOrder() {
        // xpad: HAPPY5 upper right, HAPPY6 lower right, HAPPY7 upper left, HAPPY8 lower left
        assertEquals(ControllerPacket.PADDLE1_FLAG, Paddles.forScanCode(0x2c4));
        assertEquals(ControllerPacket.PADDLE3_FLAG, Paddles.forScanCode(0x2c5));
        assertEquals(ControllerPacket.PADDLE2_FLAG, Paddles.forScanCode(0x2c6));
        assertEquals(ControllerPacket.PADDLE4_FLAG, Paddles.forScanCode(0x2c7));
    }

    @Test
    public void otherScanCodesAreNoPaddle() {
        assertEquals(0, Paddles.forScanCode(0x2c3));
        assertEquals(0, Paddles.forScanCode(0x2c8));
        assertEquals(0, Paddles.forScanCode(306));
    }
}
