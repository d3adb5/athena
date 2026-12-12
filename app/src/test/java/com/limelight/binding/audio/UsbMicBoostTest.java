package com.limelight.binding.audio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.media.AudioDeviceInfo;

import org.junit.Test;

public class UsbMicBoostTest {
    @Test
    public void boostsQuietSpeech() {
        short[] pcm = {100, -200, 668};
        new UsbMicBoost(24, 48000).process(pcm, pcm.length);
        assertEquals(1585, pcm[0]);
        assertEquals(-3170, pcm[1]);
        assertEquals(10587, pcm[2]);
    }

    @Test
    public void holdsPeaksUnderTheCeiling() {
        short[] pcm = new short[480];
        for (int i = 0; i < pcm.length; i++) {
            pcm[i] = (short) (Math.sin(i * 0.3) * 20000);
        }
        new UsbMicBoost(36, 48000).process(pcm, pcm.length);
        for (short s : pcm) {
            assertTrue(String.valueOf(s), Math.abs(s) <= UsbMicBoost.CEILING + 1);
        }
    }

    @Test
    public void zeroAndOutOfRange() {
        short[] pcm = {1234, -1234};
        new UsbMicBoost(0, 48000).process(pcm, 1); // only the first sample
        assertEquals(1234, pcm[0]);
        assertEquals(-1234, pcm[1]);
        short[] loud = {1000};
        new UsbMicBoost(99, 48000).process(loud, 1); // clamped to MAX_DB, 36 dB
        assertEquals(29195, loud[0]); // and limited to the ceiling
    }

    @Test
    public void onlyUsbInputs() {
        assertTrue(UsbMicBoost.isUsb(AudioDeviceInfo.TYPE_USB_DEVICE));
        assertTrue(UsbMicBoost.isUsb(AudioDeviceInfo.TYPE_USB_HEADSET));
        assertFalse(UsbMicBoost.isUsb(AudioDeviceInfo.TYPE_BUILTIN_MIC));
        assertFalse(UsbMicBoost.isUsb(AudioDeviceInfo.TYPE_BLUETOOTH_SCO));
        assertFalse(UsbMicBoost.isUsb(null));
    }
}
