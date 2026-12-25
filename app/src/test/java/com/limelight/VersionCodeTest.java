package com.limelight;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** build.gradle derives the versionCode from the release version, never below 57. */
public class VersionCodeTest {
    @Test public void versionCodeFollowsTheReleaseVersion() {
        Matcher m = Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+)").matcher(BuildConfig.VERSION_NAME);
        int derived = !m.find() ? 0 : Integer.parseInt(m.group(1)) * 10000
                + Integer.parseInt(m.group(2)) * 100 + Integer.parseInt(m.group(3));
        assertEquals(BuildConfig.VERSION_NAME, Math.max(57, derived), BuildConfig.VERSION_CODE);
    }
}
