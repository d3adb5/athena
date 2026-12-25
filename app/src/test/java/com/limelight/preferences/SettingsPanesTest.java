package com.limelight.preferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;

import com.limelight.EditProfileActivity;
import com.limelight.R;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;
import java.util.HashSet;

/** The settings in two panes, driven with the pad. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class}, qualifiers = "w835dp-h470dp-land-hdpi")
public class SettingsPanesTest {
    private final Application app = ApplicationProvider.getApplicationContext();
    private StreamSettings activity;

    @Before
    public void open() {
        touch(false);
        PreferenceManager.getDefaultSharedPreferences(app).edit().clear()
                .putStringSet("local_fallback_games", new HashSet<>()).commit();
        activity = Robolectric.buildActivity(StreamSettings.class).setup().get();
        settle();
    }

    @After
    public void leaveTouchModeAsItWas() {
        touch(true);
    }

    @Test
    public void opensOnTheFirstSettingAndTheShouldersGoAroundTheCategories() {
        assertEquals("Video resolution", focusedTitle());
        press(KeyEvent.KEYCODE_BUTTON_R1);
        assertEquals("Surround sound configuration", focusedTitle());
        press(KeyEvent.KEYCODE_BUTTON_L1);
        press(KeyEvent.KEYCODE_BUTTON_L1);
        assertEquals("Language", focusedTitle());
        // Thirteen categories: six presses at most
        for (int i = 0; i < 13; i++) {
            press(KeyEvent.KEYCODE_BUTTON_R1);
        }
        assertEquals("Language", focusedTitle());
    }

    @Test
    public void bGoesToTheCategoriesThenIsAndroids() {
        press(KeyEvent.KEYCODE_BUTTON_R1);
        press(KeyEvent.KEYCODE_BUTTON_B);
        assertTrue(focused() instanceof SettingsPanes.NavItem);
        assertEquals("Audio", focused().getContentDescription());
        assertFalse(activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_B)));

        press(KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals("Gamepad", focused().getContentDescription());
        assertEquals("the page follows", 2, activity.panes.category());
        focused().performClick();
        settle();
        assertEquals("Adjust analog stick deadzone", focusedTitle());
    }

    @Test
    public void bAfterATouchGoesToThePagesCategoryAsItsHintSays() {
        press(KeyEvent.KEYCODE_BUTTON_R1);
        finger();
        assertNotNull(hint(R.string.hint_categories));
        assertTrue("B is taken", button(KeyEvent.KEYCODE_BUTTON_B));
        assertEquals("Audio", focused().getContentDescription());
        assertNotNull(hint(R.string.hint_leave));
        assertFalse("then it is Android's", button(KeyEvent.KEYCODE_BUTTON_B));
    }

    @Test
    public void bAfterATappedCategoryGoesToIt() {
        finger();
        ((View) withText(activity.getWindow().getDecorView(), "Audio").getParent()).performClick();
        settle();
        assertTrue(button(KeyEvent.KEYCODE_BUTTON_B));
        assertEquals("Audio", focused().getContentDescription());
    }

    @Test
    public void theBackHintTappedAfterATouchKeepsTheFocusOnTheCategory() {
        finger();
        ((View) hint(R.string.hint_categories).getParent()).performClick();
        settle();
        assertEquals("Video", focused().getContentDescription());
    }

    @Test
    public void helpIsTheLastCategoryAndLeavesThePageAsItIs() {
        press(KeyEvent.KEYCODE_BUTTON_B);
        press(KeyEvent.KEYCODE_DPAD_UP);
        assertEquals("Help", focused().getContentDescription());
        assertEquals(0, activity.panes.category());
        focused().performClick();
        assertNotNull(shadowOf(activity).getNextStartedActivity().getData());
    }

    @Test
    public void onlyTheFocusedRowsExplanationIsOpen() {
        TextView first = summary(focused());
        assertTrue(first.getMaxLines() > 1);
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        assertEquals("Video frame rate", focusedTitle());
        assertEquals(1, first.getMaxLines());
        assertEquals("nothing scrolls while both rows fit", 0,
                fragment(activity).getListView().computeVerticalScrollOffset());
        assertTrue(summary(focused()).getMaxLines() > 1);
    }

    @Test
    public void afterATouchEveryExplanationIsOpen() {
        touch(true);
        activity = Robolectric.buildActivity(StreamSettings.class).setup().get();
        settle();
        RecyclerView list = fragment(activity).getListView();
        assertFalse(list.getChildAt(0).isFocused());
        assertTrue(summary(list.getChildAt(0)).getMaxLines() > 1);
        assertTrue(summary(list.getChildAt(1)).getMaxLines() > 1);
    }

    @Test
    public void aTouchAfterThePadMovesNoRow() {
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        String before = layout();
        finger();
        assertFalse(focused() instanceof SettingsRow);
        assertEquals(before, layout());

        press(KeyEvent.KEYCODE_BUTTON_R1);
        press(KeyEvent.KEYCODE_BUTTON_B);
        before = layout();
        finger();
        assertEquals("from the categories too", before, layout());
    }

    private View hint(int label) {
        return withText(activity.getWindow().getDecorView(), activity.getString(label));
    }

    // A pad's button as the window hands it over: unlike the D-pad it leaves touch mode on
    private boolean button(int code) {
        boolean taken = activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        settle();
        return taken;
    }

    // The open window goes into touch mode, as at a finger's down; the next press() leaves it
    private void finger() {
        touchMode(true);
        assertTrue(activity.getWindow().getDecorView().isInTouchMode());
        settle();
    }

    private void touchMode(boolean on) {
        ReflectionHelpers.callInstanceMethod(activity.getWindow().getDecorView().getParent(), "ensureTouchMode",
                ReflectionHelpers.ClassParameter.from(boolean.class, on));
    }

    // Each row's place and how far its explanation is open
    private String layout() {
        RecyclerView list = fragment(activity).getListView();
        StringBuilder rows = new StringBuilder();
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            rows.append(row.getTop()).append('-').append(row.getBottom()).append(' ')
                    .append(summary(row).getMaxLines()).append('\n');
        }
        return rows.toString();
    }

    @Test
    public void aDimmedRowCanBeReadButNotChanged() {
        activity.panes.open("checkbox_auto_invert_video_resolution");
        settle();
        String title = activity.getString(R.string.title_checkbox_auto_invert_video_resolution);
        assertEquals(title, focusedTitle());
        focused().performClick();
        settle();
        assertTrue(PreferenceManager.getDefaultSharedPreferences(app)
                .getBoolean("checkbox_auto_invert_video_resolution", true));
    }

    @Test
    public void aValueSavedElsewhereShows() {
        PreferenceManager.getDefaultSharedPreferences(app).edit().putInt("seekbar_bitrate_kbps", 42500).commit();
        settle();
        assertNotNull(withText(activity.getWindow().getDecorView(), "42.5 Mbps"));
    }

    @Test
    public void theListEndsWhereItEnds() {
        press(KeyEvent.KEYCODE_DPAD_UP);
        assertEquals("Video resolution", focusedTitle());
        press(KeyEvent.KEYCODE_BUTTON_L1);
        for (int i = 0; i < 12; i++) {
            press(KeyEvent.KEYCODE_DPAD_DOWN);
        }
        assertEquals(activity.getString(R.string.title_follow_update), focusedTitle());
    }

    @Test
    public void ySearchesAndComesBackToTheRow() {
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        press(KeyEvent.KEYCODE_BUTTON_Y);
        assertNotNull(activity.getSupportFragmentManager().findFragmentByTag("SearchPreferenceFragment"));
        // The search page's own keys: a Y typed there is a letter
        assertFalse(activity.panes.onKey(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_Y)));
        activity.getSupportFragmentManager().popBackStack();
        settle();
        assertEquals("Video frame rate", focusedTitle());
    }

    @Test
    public void aSettingIsOpenedInItsCategory() {
        activity.panes.open(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING);
        settle();
        assertEquals(1, activity.panes.category());
        assertEquals("Enable microphone streaming", focusedTitle());
    }

    @Test
    public void aProfilesEditorKeepsTheOneList() {
        EditProfileActivity editor = Robolectric.buildActivity(EditProfileActivity.class).setup().get();
        settle();
        assertNull(SettingsPanes.of(editor));
        assertFalse(fragment(editor).getListView().getAdapter() instanceof SettingsRows);
        assertNotNull(withText(editor.getWindow().getDecorView(), "Video"));
    }

    private static StreamSettings.SettingsFragment fragment(FragmentActivity activity) {
        for (Fragment fragment : activity.getSupportFragmentManager().getFragments()) {
            if (fragment instanceof StreamSettings.SettingsFragment) {
                return (StreamSettings.SettingsFragment) fragment;
            }
        }
        throw new AssertionError("no settings fragment");
    }

    private View focused() {
        return activity.getWindow().getDecorView().findFocus();
    }

    private String focusedTitle() {
        View focused = focused();
        assertTrue(String.valueOf(focused), focused instanceof SettingsRow);
        return ((TextView) focused.findViewById(android.R.id.title)).getText().toString();
    }

    private static TextView summary(View row) {
        return row.findViewById(android.R.id.summary);
    }

    private static View withText(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) {
            return view;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = withText(group.getChildAt(i), text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    // As a window does it: the activity first, then the D-pad's search for the next view
    private void press(int code) {
        if (activity.getWindow().getDecorView().isInTouchMode()) {
            touchMode(false);
            settle();
        }
        if (!activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code))
                && (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN)) {
            int direction = code == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : View.FOCUS_DOWN;
            View next = focused().focusSearch(direction);
            if (next != null) {
                next.requestFocus(direction);
            }
        }
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        settle();
    }

    private static void touch(boolean on) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(on);
    }

    private static void settle() {
        for (int i = 0; i < 5; i++) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        }
    }
}
