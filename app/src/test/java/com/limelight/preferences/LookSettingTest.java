package com.limelight.preferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.preference.Preference;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;

import com.limelight.EditProfileActivity;
import com.limelight.R;
import com.limelight.look.FakeTools;
import com.limelight.look.Look;
import com.limelight.look.Looks;
import com.limelight.menu.StreamMenu;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.time.Duration;
import java.util.HashSet;

import local.retroid.client.PanelLookClient.Peer;

/** Settings > Look. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class}, qualifiers = "w835dp-h470dp-land-hdpi")
public class LookSettingTest {
    private final Application app = ApplicationProvider.getApplicationContext();
    private final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(app);
    private FakeTools tools;
    private StreamSettings activity;

    @Before
    public void open() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false);
        prefs.edit().clear().putStringSet("local_fallback_games", new HashSet<>()).commit();
        tools = FakeTools.install(app);
        activity = Robolectric.buildActivity(StreamSettings.class).setup().get();
        settle();
    }

    @After
    public void leaveTouchModeAsItWas() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true);
    }

    private void on(String key) {
        activity.panes.open(key);
        settle();
        assertEquals(preference(key).getTitle().toString(),
                ((TextView) focused().findViewById(android.R.id.title)).getText().toString());
    }

    private void press(String key) {
        on(key);
        focused().performClick();
        settle();
    }

    private View focused() {
        return activity.getWindow().getDecorView().findFocus();
    }

    private String explanation() {
        return ((TextView) focused().findViewById(android.R.id.summary)).getText().toString();
    }

    private Preference preference(String key) {
        return fragment(activity).findPreference(key);
    }

    private SettingValue value(String key) {
        return SettingValue.of(preference(key));
    }

    private static StreamSettings.SettingsFragment fragment(FragmentActivity activity) {
        for (Fragment fragment : activity.getSupportFragmentManager().getFragments()) {
            if (fragment instanceof StreamSettings.SettingsFragment) {
                return (StreamSettings.SettingsFragment) fragment;
            }
        }
        throw new AssertionError("no settings fragment");
    }

    private void answered() {
        tools.work();
        settle();
    }

    private static void settle() {
        for (int i = 0; i < 6; i++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        }
    }

    private static void key(Dialog dialog, int code) {
        dialog.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        dialog.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        settle();
    }

    @Test
    public void theSwitchReplacesTheRowsAndGivesThemBack() {
        prefs.edit().putString("look_accent", "#F48FB1").commit();
        on(Looks.FOLLOW);
        assertFalse(value(Looks.FOLLOW).on);
        focused().performClick();
        settle();
        assertTrue("nothing is dimmed before there is an answer", preference("look_accent").isEnabled());
        answered();
        assertTrue(value(Looks.FOLLOW).on);
        assertEquals("the focus stays", "Follow Retroid Tools' look",
                ((TextView) focused().findViewById(android.R.id.title)).getText().toString());

        assertFalse(preference("look_accent").isEnabled());
        assertEquals(0xFFF2B66D, value("look_accent").colour);
        assertEquals("Amber", value("look_accent").text);
        assertEquals("84 %", value("look_menu_opacity").text);
        assertEquals("From Retroid Tools", value("look_menu_opacity").explanation.toString());
        assertTrue("the width is Athena's", preference("look_menu_width").isEnabled());
        assertEquals("360 dp", value("look_menu_width").text);
        assertEquals("the whole screen takes it", 0xFF10242B,
                ((ColorDrawable) activity.getWindow().getDecorView().getBackground()).getColor());
        press("look_accent");
        assertNull("A does nothing on it", ShadowDialog.getLatestDialog());

        press(Looks.FOLLOW);
        assertTrue(preference("look_accent").isEnabled());
        assertEquals("Pink", value("look_accent").text);
    }

    @Test
    public void withoutRetroidToolsTheSwitchSaysWhy() {
        tools.peer = Peer.ABSENT;
        Looks.lookForTools();
        LookSetting.update(fragment(activity));
        on(Looks.FOLLOW);
        assertFalse(preference(Looks.FOLLOW).isEnabled());
        settle();
        assertEquals(app.getString(R.string.look_follow_absent), explanation());
        tools.peer = Peer.OLDER;
        Looks.lookForTools();
        assertEquals(app.getString(R.string.look_follow_older), value(Looks.FOLLOW).explanation.toString());
        assertTrue(preference("look_accent").isEnabled());
    }

    @Test
    public void aColourShowsAsItHasTheFocusAndStaysWithA() {
        press("look_accent");
        Dialog sheet = ShadowDialog.getLatestDialog();
        assertTrue(sheet instanceof StreamMenu);
        key(sheet, KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals(0xFFA8C7FA, Looks.now().accent);
        key(sheet, KeyEvent.KEYCODE_BUTTON_B);
        assertEquals(Look.BUILT_IN, Looks.now());
        assertFalse(prefs.contains("look_accent"));

        press("look_accent");
        sheet = ShadowDialog.getLatestDialog();
        key(sheet, KeyEvent.KEYCODE_DPAD_DOWN);
        key(sheet, KeyEvent.KEYCODE_DPAD_DOWN);
        key(sheet, KeyEvent.KEYCODE_BUTTON_A);
        assertEquals("#80CBC4", prefs.getString("look_accent", null));
        assertFalse(Looks.attempting());
        assertEquals("Teal", value("look_accent").text);

        press("look_reset");
        assertEquals(Look.BUILT_IN, Looks.now());
    }

    // The library's holder puts the title colour of its view's creation back before every bind
    @Test
    public void aRowBoundAgainHasTheTitleColourOfTheLookInForce() {
        RecyclerView list = fragment(activity).getListView();
        RecyclerView.Adapter<RecyclerView.ViewHolder> rows = list.getAdapter();
        RecyclerView.ViewHolder row = rows.createViewHolder(list, rows.getItemViewType(0));
        TextView title = row.itemView.findViewById(android.R.id.title);
        rows.bindViewHolder(row, 0);
        assertEquals(Look.BUILT_IN.text, title.getCurrentTextColor());

        prefs.edit().putString("look_text", "#336699").commit();
        settle();
        rows.bindViewHolder(row, 0);
        rows.bindViewHolder(row, 0);
        assertEquals(0xFF336699, title.getCurrentTextColor());

        // Made under that look, bound again under the one before
        row = rows.createViewHolder(list, rows.getItemViewType(0));
        title = row.itemView.findViewById(android.R.id.title);
        rows.bindViewHolder(row, 0);
        prefs.edit().remove("look_text").commit();
        settle();
        rows.bindViewHolder(row, 0);
        rows.bindViewHolder(row, 0);
        assertEquals(Look.BUILT_IN.text, title.getCurrentTextColor());
    }

    @Test
    public void theSystemBarsFollowTheLookAndGoBackToTheThemes() {
        Window window = activity.getWindow();
        int status = window.getStatusBarColor();
        int navigation = window.getNavigationBarColor();
        prefs.edit().putString("look_background", "#F0F0F0").commit();
        settle();
        assertEquals(0xFFF0F0F0, window.getStatusBarColor());
        assertEquals(0xFFF0F0F0, window.getNavigationBarColor());
        prefs.edit().remove("look_background").commit();
        settle();
        assertEquals(status, window.getStatusBarColor());
        assertEquals(navigation, window.getNavigationBarColor());
    }

    @Test
    public void mixYourOwnIsLastAndKeepsWhatIsMixed() {
        press("look_accent");
        Dialog sheet = ShadowDialog.getLatestDialog();
        for (int i = 0; i < 20; i++) {
            key(sheet, KeyEvent.KEYCODE_DPAD_DOWN);
        }
        key(sheet, KeyEvent.KEYCODE_BUTTON_A);
        android.app.AlertDialog mixer = (android.app.AlertDialog) ShadowDialog.getLatestDialog();
        android.widget.SeekBar red = find(mixer.getWindow().getDecorView(), android.widget.SeekBar.class);
        assertEquals(0xD0, red.getProgress());
        red.setProgress(0x10);
        assertEquals(0xFF10BCFF, Looks.now().accent);
        mixer.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        settle();
        assertEquals("#10BCFF", value("look_accent").text);
        assertEquals(0xFF10BCFF, Looks.now().accent);
    }

    @Test
    public void thePreviewIsASheetAtTheRightAlsoWhileFollowing() {
        prefs.edit().putBoolean(Looks.FOLLOW, true).commit();
        settle();
        answered();
        press("look_preview");
        StreamMenu menu = (StreamMenu) ShadowDialog.getLatestDialog();
        assertTrue(menu.isOpen());
        ViewGroup root = (ViewGroup) ((ViewGroup) menu.findViewById(android.R.id.content)).getChildAt(0);
        View sheet = root.getChildAt(1);
        assertEquals(Gravity.RIGHT, ((FrameLayout.LayoutParams) sheet.getLayoutParams()).gravity);
        assertEquals("no shadow through it", 0f, sheet.getElevation(), 0f);
        key(menu, KeyEvent.KEYCODE_BUTTON_B);
        assertFalse(menu.isShowing());
    }

    @Test
    public void aProfileHasNoLookOfItsOwn() {
        assertNotNull(preference("category_look"));
        EditProfileActivity editor = Robolectric.buildActivity(EditProfileActivity.class).setup().get();
        settle();
        assertNull(fragment(editor).findPreference("category_look"));
    }

    @Test
    public void everySliderStartsAtTheBuiltInValue() {
        for (com.limelight.look.LookRow row : com.limelight.look.LookRow.values()) {
            Preference preference = preference(row.key);
            assertNotNull(row.key, preference);
            if (preference instanceof SeekBarPreference) {
                assertEquals(row.key, value(row.key).text, ((SeekBarPreference) preference).valueText());
            }
        }
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) {
            return type.cast(view);
        }
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                T found = find(((ViewGroup) view).getChildAt(i), type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
