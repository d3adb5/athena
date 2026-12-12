package com.limelight.binding.audio;

import android.media.AudioDeviceInfo;

// A fixed gain for USB microphones, which have no gain stage of their own on some handhelds (the
// RP6 hears a Hollyland Lark M2 near -48 dBFS RMS), applied right after capture. Peaks are held
// under -1 dBFS: instant attack, 80 ms release. One capture thread per instance.
public final class UsbMicBoost {
    public static final int MAX_DB = 36;
    static final float CEILING = 32767 * 0.891f;

    private final float gain;
    private final float release;
    private float envelope;

    public UsbMicBoost(int db, int sampleRate) {
        gain = (float) Math.pow(10, Math.max(0, Math.min(MAX_DB, db)) / 20.0);
        release = (float) Math.exp(-1.0 / (0.080 * sampleRate));
    }

    public static boolean isUsb(AudioDeviceInfo device) {
        return device != null && isUsb(device.getType());
    }

    static boolean isUsb(int type) {
        return type == AudioDeviceInfo.TYPE_USB_DEVICE || type == AudioDeviceInfo.TYPE_USB_HEADSET;
    }

    // Boosts samples [0, count) in place
    public void process(short[] pcm, int count) {
        for (int i = 0; i < count; i++) {
            float v = pcm[i] * gain;
            float a = Math.abs(v);
            envelope = a > envelope ? a : envelope * release;
            if (envelope > CEILING) {
                v *= CEILING / envelope;
            }
            pcm[i] = (short) Math.round(v);
        }
    }
}
