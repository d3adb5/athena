package com.limelight.binding.input;

import com.limelight.nvstream.input.ControllerPacket;

/**
 * Back paddles. Moonlight's PADDLE1-4 follow SDL's order: upper right, upper left, lower right, lower left
 * (Xbox Elite P1, P3, P2, P4; SDL3 RIGHT_PADDLE1, LEFT_PADDLE1, RIGHT_PADDLE2, LEFT_PADDLE2).
 */
public final class Paddles {
    private Paddles() {}

    /**
     * A paddle that no key layout maps, by evdev code: xpad reports BTN_TRIGGER_HAPPY5-8 as upper right,
     * lower right, upper left, lower left. Returns 0 for any other code.
     */
    public static int forScanCode(int scanCode) {
        switch (scanCode) {
            case 0x2c4: // BTN_TRIGGER_HAPPY5
                return ControllerPacket.PADDLE1_FLAG;
            case 0x2c5: // BTN_TRIGGER_HAPPY6
                return ControllerPacket.PADDLE3_FLAG;
            case 0x2c6: // BTN_TRIGGER_HAPPY7
                return ControllerPacket.PADDLE2_FLAG;
            case 0x2c7: // BTN_TRIGGER_HAPPY8
                return ControllerPacket.PADDLE4_FLAG;
            default:
                return 0;
        }
    }
}
