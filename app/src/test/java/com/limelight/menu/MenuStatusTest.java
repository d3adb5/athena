package com.limelight.menu;

import static org.junit.Assert.assertArrayEquals;

import com.limelight.binding.video.StreamStats;

import org.junit.Test;

import java.util.Locale;

public class MenuStatusTest {
    private static final long RTT = 4L << 32 | 7;

    @Test
    public void numbersAsTheLineShowsThem() {
        StreamStats stats = new StreamStats(1000, 119.83f, 2.14f, 48.4f);
        assertArrayEquals(new String[]{"119.8", "4", "2.1", "48"},
                MenuStatus.numbers(Locale.US, stats, RTT, 1500));
        assertArrayEquals(new String[]{"119.8", "4", "2.1", "0.5"},
                MenuStatus.numbers(Locale.US, new StreamStats(1000, 119.83f, 2.14f, .52f), RTT, 1500));
    }

    @Test
    public void nothingKnownAndNoFrames() {
        String no = MenuStatus.UNKNOWN;
        assertArrayEquals(new String[]{no, no, no, no}, MenuStatus.numbers(Locale.US, null, -1, 0));
        // The last window is old: the picture stands still
        assertArrayEquals(new String[]{"0", "4", no, "0"},
                MenuStatus.numbers(Locale.US, new StreamStats(1000, 60, 2, 48), RTT, 4000));
        assertArrayEquals(new String[]{"60.0", "4", no, "48"},
                MenuStatus.numbers(Locale.US, new StreamStats(1000, 60, -1, 48), RTT, 1000));
    }
}
