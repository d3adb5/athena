package com.limelight.lists;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Looper;
import android.view.ContextMenu;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.GridView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;

import com.limelight.PcView;
import com.limelight.R;
import com.limelight.grid.PcGridAdapter;
import com.limelight.menu.StreamMenu;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.preferences.AddComputerManually;
import com.limelight.preferences.GlPreferences;
import com.limelight.preferences.StreamSettings;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** The host list with the pad: its buttons, and the sheet that takes what the activity puts into its context menu. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class}, qualifiers = "w835dp-h470dp-land-hdpi")
public class ListScreenTest {
    private static final List<String> told = new ArrayList<>();

    /** A host list with its own hosts and menu: no service, no network. */
    public static class Hosts extends PcView {
        @Override
        public boolean bindService(Intent service, ServiceConnection connection, int flags) {
            return false;
        }

        @Override
        public void onCreateContextMenu(ContextMenu menu, android.view.View v, ContextMenu.ContextMenuInfo info) {
            menu.setHeaderTitle("not shown");
            menu.add(ActionMenu.RED, 8, 8, "Remove");
            menu.add(Menu.NONE, 1, 1, "Resume");
        }

        @Override
        public boolean onContextItemSelected(MenuItem item) {
            told.add(item.getTitle() + " " + ((android.widget.AdapterView.AdapterContextMenuInfo) item.getMenuInfo())
                    .position);
            return true;
        }

        @Override
        public void onContextMenuClosed(Menu menu) {
            told.add("closed");
        }
    }

    private Hosts activity;
    private ListScreen screen;
    private GridView grid;
    private PcGridAdapter adapter;

    @Before
    public void open() throws ReflectiveOperationException {
        told.clear();
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false);
        Application app = ApplicationProvider.getApplicationContext();
        GlPreferences gl = GlPreferences.readPreferences(app);
        gl.glRenderer = "test";
        gl.savedFingerprint = Build.FINGERPRINT;
        gl.writePreferences();
        activity = Robolectric.buildActivity(Hosts.class).setup().get();
        settle();
        screen = field("listScreen");
        adapter = field("pcGridAdapter");
        grid = activity.findViewById(R.id.fragmentView);
    }

    @SuppressWarnings("unchecked")
    private <T> T field(String name) throws ReflectiveOperationException {
        Field field = PcView.class.getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(activity);
    }

    @After
    public void leaveTouchModeAsItWas() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true);
    }

    private void addHosts() {
        for (String name : new String[]{"Attic", "Study"}) {
            ComputerDetails details = new ComputerDetails();
            details.name = name;
            details.uuid = name;
            details.state = ComputerDetails.State.ONLINE;
            details.pairState = PairingManager.PairState.PAIRED;
            adapter.addComputer(new PcView.ComputerObject(details));
        }
        adapter.notifyDataSetChanged();
        settle();
    }

    @Test
    public void xOpensTheTilesActionsInTheirOrder() {
        addHosts();
        grid.setSelection(1);
        settle();
        key(KeyEvent.KEYCODE_BUTTON_X);
        StreamMenu sheet = screen.sheet();
        assertNotNull(sheet);
        key(KeyEvent.KEYCODE_BUTTON_X);
        assertSame("one sheet", sheet, screen.sheet());

        press(sheet, KeyEvent.KEYCODE_DPAD_DOWN);
        press(sheet, KeyEvent.KEYCODE_BUTTON_A);
        assertEquals(List.of("Remove 1", "closed"), told);
        assertNull(screen.sheet());
    }

    @Test
    public void bClosesTheSheetAndTheActivityHearsIt() {
        addHosts();
        key(KeyEvent.KEYCODE_BUTTON_X);
        press(screen.sheet(), KeyEvent.KEYCODE_BUTTON_B);
        assertEquals(List.of("closed"), told);
        assertNull(screen.sheet());
    }

    @Test
    public void anEmptyListHasNoActions() {
        key(KeyEvent.KEYCODE_BUTTON_X);
        assertNull(screen.sheet());
    }

    @Test
    public void theFocusGoesToTheFirstHostThatComes() {
        activity.findViewById(R.id.profilesButton).requestFocus();
        addHosts();
        assertTrue(grid.isFocused());
        adapter.notifyDataSetChanged();
        activity.findViewById(R.id.profilesButton).requestFocus();
        adapter.notifyDataSetChanged();
        settle();
        assertFalse("and is left alone after that", grid.isFocused());
    }

    @Test
    public void startAndYOpenTheirScreens() {
        key(KeyEvent.KEYCODE_BUTTON_START);
        assertEquals(StreamSettings.class.getName(),
                shadowOf(activity).getNextStartedActivity().getComponent().getClassName());
        key(KeyEvent.KEYCODE_BUTTON_Y);
        assertEquals(AddComputerManually.class.getName(),
                shadowOf(activity).getNextStartedActivity().getComponent().getClassName());
        assertFalse(screen.onKey(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_B)));
    }

    private void key(int code) {
        assertTrue(screen.onKey(new KeyEvent(KeyEvent.ACTION_DOWN, code)));
        assertTrue(screen.onKey(new KeyEvent(KeyEvent.ACTION_UP, code)));
        settle();
    }

    private static void press(StreamMenu sheet, int code) {
        sheet.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        sheet.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        settle();
    }

    private static void settle() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
    }
}
