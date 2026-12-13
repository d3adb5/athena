package com.limelight.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.StringReader;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class CocoonLaunchTest {
    private static final String APPLIST = "<?xml version=\"1.0\" encoding=\"utf-8\"?><root status_code=\"200\">" +
            "<App><AppTitle>Desktop</AppTitle><UUID>4BFE6951-352C-1002-879F-6B349CA226CA</UUID><ID>1</ID></App>" +
            "<App><AppTitle>Portal 2</AppTitle><UUID>5354454D-0000-4000-8000-00000000026C</UUID><ID>2</ID>" +
            "<SteamAppId>620</SteamAppId></App></root>";
    private static final Uri FOLDER =
            Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs%2Fathena");

    @Test
    public void theArtFileOfASteamGameElseItsName() throws Exception {
        List<NvApp> apps = NvHTTP.getAppListByReader(new StringReader(APPLIST));
        assertEquals("Portal 2.art", CocoonLaunch.artFile("H", "h", apps, apps.get(1)));
        assertEquals("Desktop.art", CocoonLaunch.artFile("H", "h", apps, apps.get(0)));
        assertNull(CocoonLaunch.artFile("H", "h", apps, new NvApp(" ", "X", 3, false)));
    }

    @Test
    public void noRequestWithoutAPatchedCocoon() {
        Application app = ApplicationProvider.getApplicationContext();
        assertNull(CocoonLaunch.request(app, FOLDER, "Portal 2.art"));
    }

    @Test
    public void imagoFirst() throws Exception {
        Application app = ApplicationProvider.getApplicationContext();
        for (String cocoon : CocoonLaunch.COCOONS) {
            ComponentName activity = new ComponentName(cocoon, "net.d3adb5.morphe.cocoon.LaunchGame");
            shadowOf(app.getPackageManager()).addActivityIfNotPresent(activity);
            IntentFilter filter = new IntentFilter(CocoonLaunch.ACTION);
            filter.addCategory(Intent.CATEGORY_DEFAULT);
            shadowOf(app.getPackageManager()).addIntentFilterForActivity(activity, filter);
        }
        Intent request = CocoonLaunch.request(app, FOLDER, "Portal 2.art");
        assertEquals("rip.moth.cocoonshell.imago", request.getPackage());
        assertEquals(CocoonLaunch.ACTION, request.getAction());
        assertEquals(FOLDER.toString(), request.getStringExtra("folder"));
        assertEquals("Portal 2.art", request.getStringExtra("path"));
        assertNull(CocoonLaunch.request(app, null, "Portal 2.art"));
        assertNull(CocoonLaunch.request(app, FOLDER, null));
    }

    @Test
    public void onlyStaleGameTasksGo() {
        String game = "com.limelight.Game";
        org.junit.Assert.assertTrue(CocoonLaunch.stale(7, game, 3, -1));
        org.junit.Assert.assertFalse(CocoonLaunch.stale(3, game, 3, -1)); // the caller's own
        org.junit.Assert.assertFalse(CocoonLaunch.stale(7, game, 3, 7)); // the live stream's
        org.junit.Assert.assertFalse(CocoonLaunch.stale(8, "com.limelight.PcView", 3, -1));
        org.junit.Assert.assertFalse(CocoonLaunch.stale(8, null, 3, -1));
    }
}
