package com.limelight.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.File;

public class NoticeStyleTest {
    private static final String EXAMPLE = "# Retroid Tools notice style\nversion = 1\nenabled = true\n" +
            "background = #2B2930\nbackground_opacity = 92\ntext = #E6E1E5\ntext_secondary = #CAC4D0\n" +
            "accent = #D0BCFF\ncorner_dp = 16\npill = true\ntext_sp = 15\npadding_h_dp = 16\npadding_v_dp = 8\n" +
            "elevation_dp = 6\n";

    @Test
    public void readsTheExample() {
        NoticeStyle s = NoticeStyle.parse(EXAMPLE);
        assertNotNull(s);
        assertEquals(0xFF2B2930, s.background);
        assertEquals(0xFFE6E1E5, s.text);
        assertEquals(15, s.textSp);
        assertEquals(0xEB2B2930, s.backgroundArgb()); // 92 % of 255 = 235
    }

    @Test
    public void offOrMissingMeansToasts() {
        assertNull(NoticeStyle.parse(EXAMPLE.replace("enabled = true", "enabled = false")));
        assertNull(NoticeStyle.parse(EXAMPLE.replace("enabled = true\n", "")));
        assertNull(NoticeStyle.parse(""));
        assertNull(NoticeStyle.read(new File("/nonexistent/notice_style.cfg")));
    }

    @Test
    public void lenient() {
        NoticeStyle s = NoticeStyle.parse("enabled = \"true\"\r\nbackground = blue\ntext = \"#112233\"\n" +
                "text_sp = 30\nbackground_opacity = 100\npill = maybe\nfuture_key = 3\n= nothing\n");
        assertNotNull(s);
        assertEquals(0xFF2B2930, s.background); // bad value: the default
        assertEquals(0xFF112233, s.text);
        assertEquals(15, s.textSp); // 14 to 15
        assertEquals(92, s.backgroundOpacity); // at most 92
        assertEquals(true, s.pill);
        assertFalse(NoticeStyle.parse("enabled = true\npill = false\n").pill);
    }
}
