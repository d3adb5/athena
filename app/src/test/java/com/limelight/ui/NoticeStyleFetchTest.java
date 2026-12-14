package com.limelight.ui;

import static org.junit.Assert.assertNull;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class NoticeStyleFetchTest {
    @Test
    public void withoutRetroidToolsToasts() {
        assertNull(StreamNotice.readStyle(ApplicationProvider.getApplicationContext()));
    }
}
