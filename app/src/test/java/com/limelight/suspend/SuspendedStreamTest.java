package com.limelight.suspend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class SuspendedStreamTest {
    private static final String PC = "PC-UUID";
    private static final String APP = "5354454D-0000-4000-8000-00000000026C";
    private Application app;

    @Before
    public void setUp() {
        app = ApplicationProvider.getApplicationContext();
        SuspendedStream.clear(app);
    }

    @Test
    public void savedUntilCleared() {
        assertNull(SuspendedStream.load(app));
        SuspendedStream.now(app, PC, "gilgamesh", APP, 12, "Portal 2").save(app);
        SuspendedStream record = SuspendedStream.load(app);
        assertEquals("Portal 2", record.appName);
        assertEquals(12, record.appId);
        assertTrue(record.resumes(app, PC, APP, -1)); // the .art launch's intent: UUID, no id
        assertTrue(record.resumes(app, "pc-uuid", APP, 12));
        assertFalse(record.resumes(app, PC, "OTHER", 12));
        assertFalse(record.resumes(app, "OTHER-PC", APP, 12));
        SuspendedStream.clear(app);
        assertNull(SuspendedStream.load(app));
    }

    @Test
    public void onlyInTheSameBoot() {
        assertTrue(SuspendedStream.sameBoot(7, 7, 0, 0));
        assertFalse(SuspendedStream.sameBoot(7, 8, 5_000_000, 0));
        // Boot counts unknown: whether it was suspended after this boot began
        assertTrue(SuspendedStream.sameBoot(-1, -1, 2_000_000, 1_000_000));
        assertFalse(SuspendedStream.sameBoot(-1, 8, 500_000, 1_000_000));
    }

    @Test
    public void aRecordOfAnotherBootDoesntResume() {
        new SuspendedStream(PC, "gilgamesh", APP, 12, "Portal 2", 0, 123456).save(app);
        assertFalse(SuspendedStream.load(app).resumes(app, PC, APP, 12));
    }
}
