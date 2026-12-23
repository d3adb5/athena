package com.limelight.binding.video;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.Build;
import android.provider.Settings;

import com.limelight.BuildConfig;
import com.limelight.LimeLog;
import com.limelight.preferences.PreferenceConfiguration;

/**
 * The decoders MediaCodecDecoderRenderer picked, kept for the boot, app version and settings they were picked under,
 * so a launch doesn't examine every codec (and open one for its vendor keys) again. Kept only when the HEVC and AV1
 * ones support reference frame invalidation: a no may come from a codec that was busy, so it is asked again.
 */
public final class DecoderChoice {
    private static final String PREFS = "decoder_choice";

    final MediaCodecInfo avc;
    final MediaCodecInfo hevc;
    final MediaCodecInfo av1;

    DecoderChoice(MediaCodecInfo avc, MediaCodecInfo hevc, MediaCodecInfo av1) {
        this.avc = avc;
        this.hevc = hevc;
        this.av1 = av1;
    }

    /** Everything the choice depends on; null (nothing is kept) when the boot is unknown. */
    static String key(Context context, PreferenceConfiguration prefs, boolean hdr, String glRenderer) {
        int boot = Build.VERSION.SDK_INT < Build.VERSION_CODES.N ? -1
                : Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        if (boot < 0) {
            return null;
        }
        return boot + "|" + Build.FINGERPRINT + "|" + BuildConfig.VERSION_NAME + "|" + BuildConfig.VERSION_CODE + "|"
                + prefs.videoFormat + "|" + prefs.fps + "|" + hdr + "|" + glRenderer;
    }

    /** The choice saved under {@code key}; null if there is none or a decoder of it is gone. */
    static DecoderChoice load(Context context, String key) {
        SharedPreferences saved = prefs(context);
        if (key == null || !key.equals(saved.getString("key", null))) {
            return null;
        }
        String[] names = {saved.getString("avc", null), saved.getString("hevc", null), saved.getString("av1", null)};
        MediaCodecInfo[] found = new MediaCodecInfo[names.length];
        for (MediaCodecInfo info : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            for (int i = 0; i < names.length; i++) {
                if (found[i] == null && info.getName().equals(names[i])) {
                    found[i] = info;
                }
            }
        }
        for (int i = 0; i < names.length; i++) {
            if (names[i] != null && found[i] == null) {
                return null;
            }
        }
        LimeLog.info("Decoders as chosen earlier in this boot");
        return new DecoderChoice(found[0], found[1], found[2]);
    }

    void save(Context context, String key) {
        if (key != null) {
            prefs(context).edit().putString("key", key).putString("avc", name(avc)).putString("hevc", name(hevc))
                    .putString("av1", name(av1)).apply();
        }
    }

    /** Has Android read its codec list (once per process) in the background, before the stream asks for it. */
    public static void warmUp() {
        new Thread(() -> {
            try {
                new MediaCodecList(MediaCodecList.REGULAR_CODECS);
            } catch (RuntimeException e) {
                LimeLog.warning("Codec list: " + e);
            }
        }, "CodecListWarmUp").start();
    }

    private static String name(MediaCodecInfo info) {
        return info == null ? null : info.getName();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
