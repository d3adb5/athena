package com.limelight;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import local.retroid.client.PeerCapabilities;
import local.retroid.client.protocol.ActionProtocol;
import local.retroid.client.protocol.Capabilities;
import local.retroid.client.protocol.NoticeStyle;

import static org.junit.Assert.assertEquals;

/** The manifest declares exactly what Athena speaks, at the library's protocol versions. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33})
public class CapabilitiesManifestTest {
    @Test
    public void manifestMatchesTheLibrary() {
        Context context = RuntimeEnvironment.getApplication();
        Capabilities declared = PeerCapabilities.of(context.getPackageManager(), context.getPackageName());
        Capabilities expected = Capabilities.parse(
                Capabilities.SHORTCUT_ACTIONS + ":" + ActionProtocol.VERSION + " "
                + Capabilities.NOTICE_STYLE_READER + ":" + NoticeStyle.VERSION
                + " switch-game:1"); // Cocoon leaves a switch of games to ShortcutTrampoline
        assertEquals(expected.toString(), declared.toString());
    }
}
