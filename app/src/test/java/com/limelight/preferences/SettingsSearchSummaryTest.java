package com.limelight.preferences;

import android.content.Context;

import com.bytehamster.lib.preferencesearch.SearchConfiguration;
import com.limelight.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The settings search shows each row's summary as written in the XML, so none may be a format placeholder. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33})
public class SettingsSearchSummaryTest {
    @Test
    public void noSearchRowShowsAPlaceholder() throws Exception {
        List<?> rows = index();
        int checked = 0;
        for (Object row : rows) {
            String key = (String) field(row, "key");
            String summary = (String) field(row, "summary");
            if (summary != null) {
                assertFalse(key + ": " + summary, summary.matches("(?s).*%(\\d+\\$)?s.*"));
            }
            if ("list_mic_bitrate".equals(key) || "list_background_pause".equals(key)
                    || "list_reconnect_limit".equals(key)) {
                checked++;
            }
        }
        assertTrue("the chosen-entry rows are indexed", checked == 3);
    }

    // The search library's own parser, which is package-private.
    private static List<?> index() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        Constructor<SearchConfiguration> newConfig = SearchConfiguration.class.getDeclaredConstructor();
        newConfig.setAccessible(true);
        SearchConfiguration.SearchIndexItem item = newConfig.newInstance().index(R.xml.preferences);

        Class<?> parserClass = Class.forName("com.bytehamster.lib.preferencesearch.PreferenceParser");
        Constructor<?> newParser = parserClass.getDeclaredConstructor(Context.class);
        newParser.setAccessible(true);
        Object parser = newParser.newInstance(context);
        Method add = parserClass.getDeclaredMethod("addResourceFile", SearchConfiguration.SearchIndexItem.class);
        add.setAccessible(true);
        add.invoke(parser, item);
        return (List<?>) field(parser, "allEntries");
    }

    private static Object field(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
}
