package com.limelight.golden;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.ui.StreamNotice;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Locale;

import local.retroid.client.protocol.NoticeStyle;

/** What Athena draws for a notice style file (through Retroid Tools' provider): null (Toasts) or its values. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class NoticeStyleGoldenTest {
    /** Retroid Tools' notice provider, answering with {@link #text}. */
    public static final class Provider extends ContentProvider {
        static String text;

        @Override
        public Bundle call(String method, String arg, Bundle extras) {
            Bundle reply = new Bundle();
            reply.putInt("version", 1);
            reply.putString("style", text);
            return reply;
        }

        @Override public boolean onCreate() { return true; }
        @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
        @Override public String getType(Uri uri) { return null; }
        @Override public Uri insert(Uri uri, ContentValues values) { return null; }
        @Override public int delete(Uri uri, String s, String[] a) { return 0; }
        @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
    }

    private static final String EXAMPLE = "# Retroid Tools notice style\nversion = 1\nenabled = true\n"
            + "background = #2B2930\nbackground_opacity = 92\ntext = #E6E1E5\ntext_secondary = #CAC4D0\n"
            + "accent = #D0BCFF\ncorner_dp = 16\npill = true\ntext_sp = 15\npadding_h_dp = 16\npadding_v_dp = 8\n"
            + "elevation_dp = 6\n";

    private static final String[][] CASES = {
            {"example", EXAMPLE},
            {"disabled", EXAMPLE.replace("enabled = true", "enabled = false")},
            {"no enabled key", EXAMPLE.replace("enabled = true\n", "")},
            {"empty", ""},
            {"only enabled", "enabled = true\n"},
            {"enabled spellings 1", "enabled = 1\n"},
            {"enabled spellings on", "enabled = ON\n"},
            {"enabled yes", "enabled = yes\n"},
            {"enabled then off", "enabled = true\nenabled = off\n"},
            {"lenient", "enabled = \"true\"\r\nbackground = blue\ntext = \"#112233\"\ntext_sp = 30\n"
                    + "background_opacity = 100\npill = maybe\nfuture_key = 3\n= nothing\n"},
            {"pill false", "enabled = true\npill = false\n"},
            {"pill 0", "enabled = true\npill = 0\n"},
            {"lows", "enabled = true\nbackground_opacity = -5\ncorner_dp = -1\ntext_sp = 3\npadding_h_dp = -2\n"
                    + "padding_v_dp = -9\nelevation_dp = -4\n"},
            {"highs", "enabled = true\nbackground_opacity = 250\ncorner_dp = 99\ntext_sp = 99\npadding_h_dp = 99\n"
                    + "padding_v_dp = 99\nelevation_dp = 99\n"},
            {"edges", "enabled = true\nbackground_opacity = 0\ncorner_dp = 64\ntext_sp = 14\npadding_h_dp = 48\n"
                    + "padding_v_dp = 32\nelevation_dp = 24\n"},
            {"colors", "enabled = true\nbackground = #abcdef\ntext = #000000\n"},
            {"bad colors", "enabled = true\nbackground = #12345\ntext = #1234567\naccent = nope\n"},
            {"bad numbers", "enabled = true\ncorner_dp = 3.5\ntext_sp = fifteen\nelevation_dp = \n"
                    + "padding_h_dp = 99999999999\n"},
            {"keys any case", "ENABLED = true\nCorner_DP = 4\nBackground = #010203\n"},
            {"spaces and comments", "  # comment = 1\n\n   enabled=true   \ncorner_dp=  8  \n#corner_dp = 2\n"},
            {"later wins", "enabled = true\ncorner_dp = 4\ncorner_dp = 12\n"},
            {"quoted", "enabled = \"true\"\ncorner_dp = \"20\"\nbackground = \"#FFFFFF\"\nbackground_opacity = \"50\"\n"},
            {"version 2", "version = 2\nenabled = true\ncorner_dp = 10\nnew_key = x\nshadow = #000000\n"},
            {"no equals", "enabled true\ncorner_dp 5\n"},
    };

    private static String render(String text) {
        Provider.text = text;
        NoticeStyle s = StreamNotice.readStyle(ApplicationProvider.getApplicationContext());
        if (s == null) {
            return "null (Toasts)";
        }
        return String.format(Locale.ROOT, "background=%08X opacity=%d argb=%08X text=%08X corner=%d pill=%b "
                        + "text_sp=%d padding=%d,%d elevation=%d", s.background, s.backgroundOpacity,
                s.backgroundArgb(), s.text, s.cornerDp, s.pill, s.textSp, s.paddingHDp, s.paddingVDp, s.elevationDp);
    }

    @Test
    public void everyCase() throws Exception {
        Robolectric.setupContentProvider(Provider.class, "local.retroid.tools.notice");
        StringBuilder out = new StringBuilder();
        for (String[] c : CASES) {
            out.append(c[0]).append(": ").append(render(c[1])).append('\n');
        }
        Golden.check("notice-style", out.toString());
    }
}
