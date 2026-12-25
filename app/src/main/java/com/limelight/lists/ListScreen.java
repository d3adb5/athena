package com.limelight.lists;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.DataSetObserver;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.AbsListView;
import android.widget.Adapter;
import android.widget.AdapterView;
import android.widget.GridView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.PreferenceManager;

import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.limelight.AppView;
import com.limelight.PcView;
import com.limelight.R;
import com.limelight.look.Look;
import com.limelight.look.Looks;
import com.limelight.menu.MenuLook;
import com.limelight.menu.MenuPage;
import com.limelight.menu.StreamMenu;
import com.limelight.preferences.AddComputerManually;
import com.limelight.preferences.StreamSettings;
import com.limelight.ui.HintLine;

import java.util.HashMap;
import java.util.Map;

/**
 * What the host list (PcView) and the game list (AppView) share: the hint line, X for the tile's actions on a sheet,
 * Start for the settings, the slide from one list to the other. The tiles' layouts draw the focus (state_selected).
 */
public final class ListScreen implements DefaultLifecycleObserver {
    private static final long SLIDE_WAIT_MS = 300;

    private final AppCompatActivity activity;
    private final boolean hosts;
    private final Runnable slideIn = () -> slide(1);
    private final DataSetObserver changes = new DataSetObserver() {
        @Override
        public void onChanged() {
            if (empty && size() > 0 && !list.isInTouchMode()) {
                // An empty list can't hold the focus: the profiles button had it until the first tile came
                list.post(() -> list.requestFocus());
            }
            showHints();
        }
    };

    private Look look;
    private HintLine hints;
    private View tiles;
    private ExtendedFloatingActionButton profiles;
    private ColorStateList profilesFill;
    private ColorStateList profilesIcon;
    private AbsListView list;
    private Adapter watched;
    private int last;
    private boolean empty = true;
    private StreamMenu sheet;
    private boolean slidePending;
    private boolean worded;
    private boolean gamesOpened;
    private Map<String, ?> settingsBefore;

    /** {@code arriving}: the list just opened, not made again by Android. */
    public ListScreen(AppCompatActivity activity, boolean arriving) {
        this.activity = activity;
        hosts = activity instanceof PcView;
        slidePending = !hosts && arriving;
        activity.getLifecycle().addObserver(this);
        Looks.listen(activity, this::paint);
    }

    /** After each setContentView. */
    public void bind() {
        hints = activity.findViewById(R.id.list_hints);
        tiles = activity.findViewById(R.id.list_tiles);
        list = null;
        profiles = activity.findViewById(R.id.profilesButton);
        profilesFill = profiles.getBackgroundTintList();
        profilesIcon = profiles.getIconTint();
        paint(Looks.now());
        if (slidePending && look.motion) {
            // With its games if they come soon, without them otherwise
            tiles.setAlpha(0f);
            tiles.postDelayed(slideIn, SLIDE_WAIT_MS);
        }
        showHints();
    }

    /** After the list got its adapter and its listeners. */
    public void attach(AbsListView view) {
        list = view;
        list.setSelector(new ColorDrawable(0)); // the tiles draw it
        if (list instanceof GridView) {
            ((GridView) list).setStretchMode(GridView.NO_STRETCH);
        }
        int side = MenuLook.dp(activity, 14);
        list.setPadding(side, MenuLook.dp(activity, 4), side, MenuLook.dp(activity, 8));
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View tile, int position, long id) {
                last = position;
                showHints();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        list.setOnItemLongClickListener((parent, tile, position, id) -> showActions(tile, position));
        if (watched != null) {
            watched.unregisterDataSetObserver(changes);
        }
        watched = list.getAdapter();
        if (watched != null) {
            watched.registerDataSetObserver(changes);
        }
        list.requestFocus();
        if (slidePending) {
            tiles.removeCallbacks(slideIn);
            tiles.post(slideIn);
        }
        showHints();
    }

    public boolean onKey(KeyEvent event) {
        ListKeys key = ListKeys.of(event.getKeyCode(), hosts);
        if (key == ListKeys.OTHER || hints == null) {
            return false;
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            switch (key) {
                case ACTIONS:
                    openActions();
                    break;
                case ADD_HOST:
                    addHost();
                    break;
                case SETTINGS:
                    openSettings();
                    break;
                default:
                    break;
            }
        }
        return true;
    }

    /** In place of Android's popup for {@code tile}; false if it isn't one of the list's. */
    public boolean openActions(View tile) {
        int position = list == null ? AdapterView.INVALID_POSITION : list.getPositionForView(tile);
        return position != AdapterView.INVALID_POSITION && showActions(tile, position);
    }

    /** A host's games open: the hosts slide back in on the way back. */
    public void openedGames() {
        gamesOpened = true;
        noTransition(activity);
    }

    /** The lists slide themselves: no window animation between them. After startActivity or finish. */
    @SuppressWarnings("deprecation") // its successor needs API 34
    public static void noTransition(Activity activity) {
        activity.overridePendingTransition(0, 0);
    }

    @Override
    public void onResume(@NonNull LifecycleOwner owner) {
        if (gamesOpened) {
            gamesOpened = false;
            slide(-1);
        }
        if (settingsBefore != null) {
            // The game list reads its settings once
            boolean changed = !hosts && !settingsBefore.equals(settings());
            settingsBefore = null;
            if (changed) {
                activity.getWindow().getDecorView().post(activity::recreate);
            }
        }
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        if (sheet != null) {
            sheet.drop();
        }
    }

    /** {@code from}: below 0 from the left. */
    private void slide(int from) {
        slidePending = false;
        if (tiles == null) {
            return;
        }
        tiles.removeCallbacks(slideIn);
        MenuLook.slideIn(look, from, look.pageInMs, tiles);
    }

    private void paint(Look to) {
        look = to;
        if (tiles == null) {
            return;
        }
        Window window = activity.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(look.background));
        window.setStatusBarColor(look.background);
        window.setNavigationBarColor(look.background);
        MenuLook.bars(window, look);
        ((View) tiles.getParent()).setBackgroundColor(look.background);
        hints.paint(look);
        words(tiles, look.styled ? look.text : 0xFFFFFFFF);
        boolean own = !look.styled;
        profiles.setBackgroundTintList(own ? profilesFill : ColorStateList.valueOf(look.surface));
        profiles.setIconTint(own ? profilesIcon : ColorStateList.valueOf(look.accent));
        if (list != null) {
            list.invalidateViews(); // the adapter paints the tiles
        }
    }

    // The heading, and what an empty host list says
    private void words(View view, int colour) {
        if (view instanceof AbsListView || view.getId() == R.id.hestiaStatusBanner) {
            return;
        }
        if (view instanceof TextView && (look.styled || worded)) {
            ((TextView) view).setTextColor(colour);
            worded = true;
        } else if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                words(((ViewGroup) view).getChildAt(i), colour);
            }
        }
    }

    private void showHints() {
        if (hints == null) {
            return;
        }
        HintLine.Hint actions = new HintLine.Hint("X", R.string.hint_actions, this::openActions);
        HintLine.Hint settings = new HintLine.Hint("Start", R.string.hint_settings, this::openSettings);
        HintLine.Hint back = new HintLine.Hint("B", hosts ? R.string.hint_leave : R.string.hint_hosts,
                () -> activity.getOnBackPressedDispatcher().onBackPressed());
        empty = size() == 0;
        if (hosts) {
            HintLine.Hint add = new HintLine.Hint("Y", R.string.hint_add_host, this::addHost);
            if (empty) {
                hints.show(add, settings, back);
            } else {
                hints.show(new HintLine.Hint("A", R.string.hint_open, this::press), actions, add, settings, back);
            }
        } else if (empty) {
            hints.show(settings, back);
        } else {
            Object item = list.getAdapter().getItem(position());
            boolean running = item instanceof AppView.AppObject && ((AppView.AppObject) item).isRunning;
            hints.show(new HintLine.Hint("A", running ? R.string.hint_resume : R.string.hint_start, this::press),
                    actions, settings, back);
        }
    }

    // The adapter's own count: the list learns of a change after this class does
    private int size() {
        return list == null || list.getAdapter() == null ? 0 : list.getAdapter().getCount();
    }

    private int position() {
        int selected = list.getSelectedItemPosition();
        return Math.max(0, Math.min(size() - 1, selected == AdapterView.INVALID_POSITION ? last : selected));
    }

    private interface OnTile {
        void run(View tile, int position);
    }

    /** The tile with the focus. After a touch none has it: it comes back first, so it shows which one is meant. */
    private void withTile(OnTile then) {
        if (size() == 0) {
            return;
        }
        int position = position();
        if (list.isInTouchMode() || !list.isFocused()) {
            list.requestFocusFromTouch();
            list.setSelection(position);
        }
        View tile = list.getChildAt(position - list.getFirstVisiblePosition());
        if (tile != null) {
            then.run(tile, position);
        } else {
            list.setSelection(position);
        }
    }

    private void press() {
        withTile((tile, position) -> list.performItemClick(tile, position, list.getItemIdAtPosition(position)));
    }

    private void openActions() {
        withTile(this::showActions);
    }

    private void addHost() {
        activity.startActivity(new Intent(activity, AddComputerManually.class));
    }

    private void openSettings() {
        settingsBefore = settings();
        activity.startActivity(new Intent(activity, StreamSettings.class));
    }

    private Map<String, ?> settings() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        return new HashMap<>(prefs.getAll());
    }

    private boolean showActions(View tile, int position) {
        if (sheet != null || list.getAdapter() == null) {
            return true;
        }
        Object item = list.getItemAtPosition(position);
        AdapterView.AdapterContextMenuInfo info = new AdapterView.AdapterContextMenuInfo(tile, position,
                list.getItemIdAtPosition(position));
        ActionMenu menu = new ActionMenu(activity, info);
        activity.onCreateContextMenu(menu, list, info);
        MenuPage page = menu.page(activity::onContextItemSelected);
        if (page.isEmpty()) {
            return false;
        }
        sheet = StreamMenu.ofItem(activity, page, String.valueOf(item), subtitle(item), () -> {
            sheet = null;
            activity.onContextMenuClosed(menu);
        });
        sheet.show();
        return true;
    }

    private String subtitle(Object item) {
        if (item instanceof PcView.ComputerObject) {
            return HostLine.text(activity, ((PcView.ComputerObject) item).details);
        }
        return activity.getString(R.string.game_on_host, activity.getTitle());
    }

    // package-private for its test
    StreamMenu sheet() {
        return sheet;
    }
}
