package com.limelight.binding.video;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HeldInputBufferTest {
    @Test
    public void onlyWithNoRecoveryPendingAndNotParked() {
        assertTrue(MediaCodecDecoderRenderer.canUseHeldInputBuffer(MediaCodecDecoderRenderer.CR_RECOVERY_TYPE_NONE,
                false));
        // unpark asks for a restart: the held buffer may be the old codec's
        assertFalse(MediaCodecDecoderRenderer.canUseHeldInputBuffer(
                MediaCodecDecoderRenderer.CR_RECOVERY_TYPE_RESTART, false));
        assertFalse(MediaCodecDecoderRenderer.canUseHeldInputBuffer(MediaCodecDecoderRenderer.CR_RECOVERY_TYPE_RESET,
                false));
        assertFalse(MediaCodecDecoderRenderer.canUseHeldInputBuffer(MediaCodecDecoderRenderer.CR_RECOVERY_TYPE_FLUSH,
                false));
        assertFalse(MediaCodecDecoderRenderer.canUseHeldInputBuffer(MediaCodecDecoderRenderer.CR_RECOVERY_TYPE_NONE,
                true));
    }
}
