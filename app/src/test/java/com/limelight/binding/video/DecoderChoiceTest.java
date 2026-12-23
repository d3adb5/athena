package com.limelight.binding.video;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.media.MediaCodecInfo;
import android.media.MediaCodecInfo.CodecCapabilities;
import android.media.MediaCodecInfo.CodecProfileLevel;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.provider.Settings;

import com.limelight.preferences.PreferenceConfiguration;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.MediaCodecInfoBuilder;
import org.robolectric.shadows.ShadowMediaCodecList;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.List;

/** When the decoders chosen by an earlier launch are taken again, and when they are examined afresh. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = com.limelight.shadows.ShadowMoonBridge.class)
public class DecoderChoiceTest {
    private static final String RENDERER = "Adreno (TM) 740";
    private static final String AVC = "c2.qti.avc.decoder";
    private static final String HEVC = "c2.qti.hevc.decoder";
    private static final String OTHER_HEVC = "c2.qti.hevc.decoder.other";

    private Activity activity;
    private PreferenceConfiguration prefs;
    private List<String> rfiPrefixes;
    private List<String> savedPrefixes;

    @Before
    public void setUp() {
        ShadowMediaCodecList.reset();
        addDecoder(AVC, "video/avc", CodecProfileLevel.AVCProfileHigh);
        addDecoder(HEVC, "video/hevc", CodecProfileLevel.HEVCProfileMain);
        addDecoder(OTHER_HEVC, "video/hevc", CodecProfileLevel.HEVCProfileMain);
        activity = Robolectric.buildActivity(Activity.class).get();
        prefs = PreferenceConfiguration.readPreferences(activity);
        prefs.videoFormat = PreferenceConfiguration.FormatOption.FORCE_HEVC;
        prefs.fps = 60;
        boot(7);
        MediaCodecHelper.initialize(activity, RENDERER);
        rfiPrefixes = ReflectionHelpers.getStaticField(MediaCodecHelper.class, "refFrameInvalidationHevcPrefixes");
        savedPrefixes = new ArrayList<>(rfiPrefixes);
        rfiPrefixes.add("c2.qti");
    }

    @After
    public void tearDown() {
        rfiPrefixes.clear();
        rfiPrefixes.addAll(savedPrefixes);
    }

    private static void addDecoder(String name, String mime, int profile) {
        MediaFormat format = new MediaFormat();
        format.setString(MediaFormat.KEY_MIME, mime);
        CodecProfileLevel level = new CodecProfileLevel();
        level.profile = profile;
        CodecCapabilities caps = MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder()
                .setMediaFormat(format).setProfileLevels(new CodecProfileLevel[] {level})
                .setColorFormats(new int[] {CodecCapabilities.COLOR_FormatYUV420Flexible}).build();
        ShadowMediaCodecList.addCodec(MediaCodecInfoBuilder.newBuilder().setName(name)
                .setIsHardwareAccelerated(true).setCapabilities(caps).build());
    }

    private void boot(int count) {
        Settings.Global.putInt(activity.getContentResolver(), Settings.Global.BOOT_COUNT, count);
    }

    private String key() {
        return DecoderChoice.key(activity, prefs, false, RENDERER);
    }

    private MediaCodecDecoderRenderer launch(int crashes) {
        return new MediaCodecDecoderRenderer(activity, prefs, null, crashes, false, false, false, RENDERER, null);
    }

    private static String hevcOf(MediaCodecDecoderRenderer renderer) {
        MediaCodecInfo info = ReflectionHelpers.getField(renderer, "hevcDecoder");
        return info.getName();
    }

    private static boolean rfi(MediaCodecDecoderRenderer renderer) {
        return ReflectionHelpers.getField(renderer, "refFrameInvalidationHevc");
    }

    // Saves the decoder an examination would not pick, so a launch tells which way it went
    private void keepOtherHevc() {
        MediaCodecInfo avc = null;
        MediaCodecInfo hevc = null;
        for (MediaCodecInfo info : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            avc = info.getName().equals(AVC) ? info : avc;
            hevc = info.getName().equals(OTHER_HEVC) ? info : hevc;
        }
        new DecoderChoice(avc, hevc, null).save(activity, key());
    }

    @Test
    public void aLaunchKeepsItsChoiceAndTheNextOneTakesIt() {
        MediaCodecDecoderRenderer first = launch(0);
        assertEquals(HEVC, hevcOf(first));
        DecoderChoice kept = DecoderChoice.load(activity, key());
        assertNotNull(kept);
        assertEquals(AVC, kept.avc.getName());
        assertEquals(HEVC, kept.hevc.getName());
        assertNull(kept.av1);

        keepOtherHevc();
        MediaCodecDecoderRenderer second = launch(0);
        assertEquals(OTHER_HEVC, hevcOf(second));
        assertEquals(rfi(first), rfi(second));
        assertEquals(first.getCapabilities(), second.getCapabilities());
    }

    @Test
    public void anotherBootSettingOrAppExaminesAgain() {
        keepOtherHevc();
        boot(8);
        assertEquals(HEVC, hevcOf(launch(0)));

        keepOtherHevc();
        prefs.fps = 120;
        assertEquals(HEVC, hevcOf(launch(0)));

        keepOtherHevc();
        prefs.videoFormat = PreferenceConfiguration.FormatOption.AUTO;
        assertNull(DecoderChoice.load(activity, key()));
        assertNull(DecoderChoice.load(activity, DecoderChoice.key(activity, prefs, true, RENDERER)));
        assertTrue(key().contains(com.limelight.BuildConfig.VERSION_NAME));
    }

    @Test
    public void aNoToReferenceFrameInvalidationIsAskedAgain() {
        rfiPrefixes.clear();
        assertFalse(rfi(launch(0)));
        assertNull(DecoderChoice.load(activity, key()));
    }

    @Test
    public void aCrashExaminesAgain() {
        keepOtherHevc();
        MediaCodecDecoderRenderer renderer = launch(1);
        assertEquals(HEVC, hevcOf(renderer));
        assertFalse(rfi(renderer));
    }

    @Test
    public void aDecoderThatIsGoneOrAnUnknownBootKeepsNothing() {
        keepOtherHevc();
        ShadowMediaCodecList.reset();
        addDecoder(AVC, "video/avc", CodecProfileLevel.AVCProfileHigh);
        assertNull(DecoderChoice.load(activity, key()));

        boot(-1);
        assertNull(key());
        assertNull(DecoderChoice.load(activity, null));
    }
}
