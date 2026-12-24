package com.limelight.preferences;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.recyclerview.widget.RecyclerView;

import com.bytehamster.lib.preferencesearch.SearchPreference;
import com.bytehamster.lib.preferencesearch.SearchPreferenceResult;
import com.limelight.R;
import com.limelight.menu.MenuLook;
import com.limelight.menu.MenuNavigator;
import com.limelight.ui.HintLine;
import com.limelight.utils.HelpLauncher;

import java.util.ArrayList;
import java.util.List;

/**
 * The settings for a controller: categories at the left, one's rows (SettingsRows over preferences.xml) beside them.
 * L1/R1 change the category, B goes back to the categories, Y searches. A profile's editor keeps the one list.
 */
final class SettingsPanes implements DefaultLifecycleObserver {
    private static final String SEARCH_PAGE = "SearchPreferenceFragment"; // the library's tag for it
    private static final int NARROW_DP = 560;

    private final StreamSettings activity;
    private final LinearLayout root;
    private final LinearLayout nav;
    private final View navTitle;
    private final ScrollView navScroll;
    private final LinearLayout navList;
    private final LinearLayout heading;
    private final TextView title;
    private final TextView count;
    private final ViewGroup container;
    private final HintLine hints;
    private final List<NavItem> items = new ArrayList<>();
    private final SharedPreferences.OnSharedPreferenceChangeListener saved = (prefs, key) -> {
        if (this.rows != null && key != null) {
            this.rows.changed(key);
        }
    };
    private final OnBackPressedCallback back = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            focusCategories();
        }
    };

    private StreamSettings.SettingsFragment fragment;
    private List<PreferenceCategory> categories = new ArrayList<>();
    private int category;
    private SettingsRows rows;
    private final Explanations explanations = new Explanations();
    private RecyclerView list;
    // The row that gets the focus once it is laid out: by key, or the page's first
    private boolean placing;
    private String place;
    private String lastRow;
    private boolean backTaken;
    private boolean searching;
    private ObjectAnimator navScrolling;

    SettingsPanes(StreamSettings activity) {
        this.activity = activity;
        container = activity.findViewById(R.id.stream_settings);
        ViewGroup parent = (ViewGroup) container.getParent();
        parent.removeView(container);
        activity.getWindow().setBackgroundDrawable(new ColorDrawable(MenuLook.BACKGROUND));

        root = new LinearLayout(activity);
        root.setBackgroundColor(MenuLook.BACKGROUND);
        nav = new LinearLayout(activity);
        nav.setOrientation(LinearLayout.VERTICAL);
        nav.setPadding(dp(10), dp(10), dp(10), dp(10));
        nav.setBackgroundColor(0x29000000);
        navTitle = navTitle();
        nav.addView(navTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(26)));
        navScroll = new ScrollView(activity);
        navScroll.setVerticalScrollBarEnabled(false);
        navScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        navScroll.setFocusable(false);
        navList = new LinearLayout(activity);
        navList.setOrientation(LinearLayout.VERTICAL);
        navScroll.addView(navList);
        nav.addView(navScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(nav);
        View edge = new View(activity);
        edge.setBackgroundColor(0x1AE6E1E5);
        root.addView(edge, new LinearLayout.LayoutParams(Math.max(1, dp(1)), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12), dp(12), dp(12), dp(4));
        heading = new LinearLayout(activity);
        heading.setPadding(dp(12), 0, dp(12), 0);
        title = MenuLook.text(activity, "", 20, MenuLook.TEXT);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        ViewCompat.setAccessibilityHeading(title, true);
        heading.addView(title);
        count = MenuLook.text(activity, "", MenuLook.NOTE_SP, MenuLook.TEXT_2);
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        beside.setMarginStart(dp(10));
        heading.addView(count, beside);
        LinearLayout.LayoutParams above = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        above.bottomMargin = dp(6);
        page.addView(heading, above);
        page.addView(container, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        hints = new HintLine(activity);
        hints.setPadding(dp(12), 0, dp(12), 0);
        page.addView(hints, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(page, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        parent.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        fit();

        watch();
    }

    private void watch() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // The page's own bottom padding (UiHelper) would come on top of the panes'
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                view.setPadding(0, 0, 0, insets.getTappableElementInsets().bottom);
                return insets.consumeSystemWindowInsets();
            });
        }
        ViewTreeObserver.OnGlobalFocusChangeListener focus = (was, now) -> focusMoved(now);
        ViewTreeObserver.OnTouchModeChangeListener touch = this::touchModeChanged;
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
                root.getViewTreeObserver().addOnGlobalFocusChangeListener(focus);
                root.getViewTreeObserver().addOnTouchModeChangeListener(touch);
            }

            @Override
            public void onViewDetachedFromWindow(View view) {
                root.getViewTreeObserver().removeOnGlobalFocusChangeListener(focus);
                root.getViewTreeObserver().removeOnTouchModeChangeListener(touch);
            }
        });
        PreferenceManager.getDefaultSharedPreferences(activity).registerOnSharedPreferenceChangeListener(saved);
        activity.getOnBackPressedDispatcher().addCallback(activity, back);
        activity.getSupportFragmentManager().addOnBackStackChangedListener(this::searchChanged);
        activity.getLifecycle().addObserver(this);
    }

    /** The panes {@code activity} shows its settings in, or null: a profile's editor has none. */
    @Nullable
    static SettingsPanes of(Activity activity) {
        return activity instanceof StreamSettings ? ((StreamSettings) activity).panes : null;
    }

    @Override
    public void onDestroy(@NonNull LifecycleOwner owner) {
        PreferenceManager.getDefaultSharedPreferences(activity).unregisterOnSharedPreferenceChangeListener(saved);
    }

    /** The window's size changed. */
    void fit() {
        int width = activity.getResources().getConfiguration().screenWidthDp;
        boolean narrow = width < NARROW_DP;
        navTitle.setVisibility(narrow ? View.GONE : View.VISIBLE);
        nav.setLayoutParams(new LinearLayout.LayoutParams(
                dp(narrow ? 60 : Math.max(190, Math.min(240, width * 3 / 10))),
                ViewGroup.LayoutParams.MATCH_PARENT));
        for (NavItem item : items) {
            item.name.setVisibility(narrow ? View.GONE : View.VISIBLE);
        }
    }

    /** The fragment asks for its list's rows: the first time, and after each reload of the settings. */
    RecyclerView.Adapter<?> rows(StreamSettings.SettingsFragment shown, PreferenceScreen screen) {
        fragment = shown;
        list = shown.getListView();
        list.setItemAnimator(null); // a changed value is not a new row
        list.setVerticalScrollBarEnabled(false);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        shown.setDivider(null);
        list.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> {
            if (placing) {
                view.post(this::placeFocus);
            }
        });
        categories = SettingsCategories.of(screen);
        category = Math.min(category, categories.size() - 1);
        fillCategories();
        SettingsRows made = makeRows();
        placeAt(lastRow);
        showCategory();
        return made;
    }

    private SettingsRows makeRows() {
        rows = new SettingsRows(categories.get(category), explanations);
        rows.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override
            public void onChanged() {
                showCount();
            }

            @Override
            public void onItemRangeInserted(int start, int many) {
                showCount();
            }

            @Override
            public void onItemRangeRemoved(int start, int many) {
                showCount();
            }
        });
        return rows;
    }

    private void fillCategories() {
        navList.removeAllViews();
        items.clear();
        for (PreferenceCategory shown : categories) {
            int index = items.size();
            NavItem item = new NavItem(activity, SettingsCategories.icon(shown), shown.getTitle());
            item.setOnClickListener(view -> {
                boolean touched = item.isInTouchMode();
                select(index, index - category, !touched);
                if (!touched) {
                    placeAt(null);
                }
            });
            add(item);
        }
        // As on the host list before: not where the guide can't be read with a remote
        if (!activity.getPackageManager().hasSystemFeature("amazon.hardware.fire_tv")) {
            NavItem help = new NavItem(activity, R.drawable.ic_help, activity.getString(R.string.category_help));
            help.setOnClickListener(view -> HelpLauncher.launchSetupGuide(activity));
            add(help);
        }
        fit();
    }

    private void add(NavItem item) {
        items.add(item);
        navList.addView(item, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)));
    }

    int category() {
        return category;
    }

    /** L1 and R1. */
    private void step(int by) {
        boolean onPage = !onCategories();
        select(SettingsCategories.step(category, by, categories.size()), by, onPage);
        if (!onPage) {
            items.get(category).requestFocus();
        }
    }

    /** {@code by}: where it comes from; below 0 from the left, 0 without motion. */
    private void select(int index, int by, boolean focusPage) {
        if (index == category || fragment == null) {
            return;
        }
        category = index;
        explanations.page(root.isInTouchMode());
        list.setAdapter(makeRows());
        showCategory();
        placeAt(null);
        placing = focusPage;
        if (by == 0) {
            return;
        }
        for (View view : new View[]{heading, container}) {
            view.setTranslationX(dp(by > 0 ? MenuLook.PAGE_SLIDE : -MenuLook.PAGE_SLIDE));
            view.setAlpha(0f);
            view.animate().translationX(0f).alpha(1f).setDuration(MenuLook.PAGE_IN_MS)
                    .setInterpolator(MenuLook.ENTER).withLayer();
        }
    }

    private void showCategory() {
        for (int i = 0; i < items.size(); i++) {
            items.get(i).setSelected(i == category);
        }
        title.setText(categories.get(category).getTitle());
        showCount();
        showHints();
        reveal(items.get(category));
    }

    private void showCount() {
        int settings = SettingsCategories.count(categories.get(category));
        count.setText(activity.getResources().getQuantityString(R.plurals.settings_panes_count, settings, settings));
    }

    /** Opens the page that holds the setting {@code key} and gives its row the focus. */
    void open(String key) {
        int holding = SettingsCategories.holding(categories, key);
        if (holding < 0) {
            return;
        }
        select(holding, 0, true);
        placeAt(key);
    }

    /** A search result: its page, with its row in focus, or lit for a moment after a touch. */
    void openResult(SearchPreferenceResult result) {
        activity.getSupportFragmentManager().popBackStack();
        open(result.getKey());
        if (root.isInTouchMode()) {
            result.highlight(fragment);
        }
    }

    private void search() {
        SearchPreference search = fragment.findPreference("searchPreference");
        if (search != null && !searching) {
            search.getSearchConfiguration().showSearchFragment();
        }
    }

    // The search page lies over the panes and lets them through: they are away while it shows
    private void searchChanged() {
        boolean now = activity.getSupportFragmentManager().findFragmentByTag(SEARCH_PAGE) != null;
        if (now == searching) {
            return;
        }
        searching = now;
        root.setVisibility(now ? View.INVISIBLE : View.VISIBLE);
        if (!now && !placing) {
            placeAt(lastRow);
        }
    }

    boolean onKey(KeyEvent event) {
        if (searching || fragment == null) {
            return false;
        }
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && event.getRepeatCount() == 0;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_BUTTON_R1:
                if (first) {
                    step(event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1);
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_Y:
                if (first) {
                    search();
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_X:
            case KeyEvent.KEYCODE_BUTTON_START:
                return true; // Android's stand-ins for them are delete and a press
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BACK:
                if (first) {
                    // B does what its hint says, also with no focus after a touch; Android's Back is the callback's
                    backTaken = event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B ? !onCategories() : onPage();
                    if (backTaken) {
                        focusCategories();
                    }
                }
                return backTaken;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return moveVertically(event.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1, down);
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down && onPage()) {
                    focusCategories();
                }
                return onPage() || onCategories();
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (first && onCategories()) {
                    placeAt(null);
                }
                return onPage() || onCategories();
            default:
                return false;
        }
    }

    private boolean moveVertically(int by, boolean down) {
        if (onCategories()) {
            if (down) {
                int at = focusedCategory();
                int next = SettingsCategories.step(at, by, items.size());
                items.get(next).requestFocus();
                if (next < categories.size()) {
                    select(next, by, false);
                }
                reveal(items.get(next));
            }
            return true;
        }
        if (!onPage()) {
            return false;
        }
        View row = list.findContainingItemView(list.findFocus());
        int position = row == null ? RecyclerView.NO_POSITION : list.getChildAdapterPosition(row);
        if (position == RecyclerView.NO_POSITION || rows.focusable(position, by) >= 0) {
            return false; // the list's own way
        }
        if (down) {
            // Past the last row that takes the focus: what lies beyond it, and no way out of the list
            list.smoothScrollToPosition(by < 0 ? 0 : rows.getItemCount() - 1);
        }
        return true;
    }

    private int focusedCategory() {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).isFocused()) {
                return i;
            }
        }
        return category;
    }

    private boolean onCategories() {
        return navList.hasFocus();
    }

    private boolean onPage() {
        return list != null && list.hasFocus() && !root.isInTouchMode();
    }

    private void focusCategories() {
        NavItem item = items.get(category);
        if (item.isInTouchMode()) {
            item.requestFocusFromTouch();
        } else {
            item.requestFocus();
        }
        placing = false; // leaving touch mode on the way asked for a row
    }

    private void placeAt(String key) {
        placing = true;
        place = key;
        list.requestLayout();
        list.post(this::placeFocus);
    }

    /** Again with the next layout until the row is there. */
    private void placeFocus() {
        if (!placing || searching || list.getAdapter() != rows || list.isLayoutRequested()) {
            return;
        }
        int position = place == null ? -1 : rows.getPreferenceAdapterPosition(place);
        if (position < 0) {
            position = Math.max(0, rows.focusable(-1, 1));
            if (position > 0) {
                list.scrollToPosition(0); // a paragraph above the first row
            }
        }
        RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(position);
        if (holder == null) {
            list.scrollToPosition(position);
            return;
        }
        placing = false;
        if (!list.isInTouchMode()) {
            holder.itemView.requestFocus();
        }
    }

    private void focusMoved(View now) {
        String key = null;
        if (now instanceof SettingsRow && onPage()) {
            int position = list.getChildAdapterPosition(now);
            if (position != RecyclerView.NO_POSITION && rows.getItem(position) != null) {
                key = lastRow = rows.getItem(position).getKey();
            }
            now.post(() -> revealRow(now)); // it is taller with its whole explanation
        }
        if (now != null) {
            explanations.focused(key, root.isInTouchMode());
        }
        back.setEnabled(onPage());
        showHints();
    }

    private void revealRow(View row) {
        if (row.getParent() == list && row.isFocused()) {
            int below = row.getBottom() + dp(6) - list.getHeight();
            int above = row.getTop() - dp(6);
            if (below > 0 && row.getHeight() < list.getHeight()) {
                list.smoothScrollBy(0, below, MenuLook.EASE_OUT, MenuLook.SCROLL_MS);
            } else if (above < 0 && list.getChildAdapterPosition(row) > 0) {
                list.smoothScrollBy(0, above, MenuLook.EASE_OUT, MenuLook.SCROLL_MS);
            }
        }
    }

    private void touchModeChanged(boolean touch) {
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.getChildCount(); i++) {
            if (list.getChildAt(i) instanceof SettingsRow) {
                ((SettingsRow) list.getChildAt(i)).refresh();
            }
        }
        back.setEnabled(onPage());
        showHints();
        if (!touch && !searching && !onCategories()) {
            // The first press after a touch: back to a row that shows
            placeAt(firstVisible());
        }
    }

    private String firstVisible() {
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            int position = list.getChildAdapterPosition(row);
            if (row.getTop() >= 0 && row.isFocusable() && position != RecyclerView.NO_POSITION
                    && rows.getItem(position) != null) {
                return rows.getItem(position).getKey();
            }
        }
        return null;
    }

    private void showHints() {
        boolean categoriesFocused = onCategories();
        hints.show(new HintLine.Hint("A", categoriesFocused ? R.string.hint_open : R.string.hint_change, this::press),
                new HintLine.Hint("Y", R.string.hint_search, this::search),
                new HintLine.Hint("B", categoriesFocused ? R.string.hint_leave : R.string.hint_categories,
                        this::goBack));
    }

    private void press() {
        View focused = root.findFocus();
        if (focused instanceof SettingsRow || focused instanceof NavItem) {
            focused.performClick();
        }
    }

    private void goBack() {
        if (onCategories()) {
            activity.getOnBackPressedDispatcher().onBackPressed();
        } else {
            focusCategories();
        }
    }

    private void reveal(View item) {
        navScroll.post(() -> {
            int to = MenuNavigator.reveal(navScroll.getScrollY(), navScroll.getHeight(), navList.getHeight(),
                    item.getTop(), item.getBottom(), dp(6), dp(60));
            if (navScrolling != null) {
                navScrolling.cancel();
            }
            if (to != navScroll.getScrollY()) {
                navScrolling = ObjectAnimator.ofInt(navScroll, "scrollY", to).setDuration(MenuLook.SCROLL_MS);
                navScrolling.setInterpolator(MenuLook.EASE_OUT);
                navScrolling.start();
            }
        });
    }

    private View navTitle() {
        LinearLayout line = new LinearLayout(activity);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(6), 0, dp(6), dp(4));
        line.addView(HintLine.glyph(activity, "L"));
        TextView name = MenuLook.text(activity, activity.getString(R.string.settings_panes_title), MenuLook.NOTE_SP,
                MenuLook.TEXT_2);
        name.setGravity(Gravity.CENTER);
        line.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        line.addView(HintLine.glyph(activity, "R"));
        return line;
    }

    private int dp(float value) {
        return MenuLook.dp(activity, value);
    }

    /** A category's name in the list at the left. */
    static final class NavItem extends LinearLayout {
        final TextView name;
        private final ImageView icon;

        NavItem(Context context, int icon, CharSequence text) {
            super(context);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(MenuLook.dp(this, 10), 0, MenuLook.dp(this, 10), 0);
            setFocusable(true);
            setClickable(true);
            setContentDescription(text);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setDefaultFocusHighlightEnabled(false);
            }
            this.icon = MenuLook.icon(context, icon, MenuLook.TEXT_2);
            addView(this.icon, new LayoutParams(MenuLook.dp(this, 20), MenuLook.dp(this, 20)));
            name = MenuLook.text(context, text, MenuLook.VALUE_SP, MenuLook.TEXT);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            LayoutParams after = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            after.setMarginStart(MenuLook.dp(this, 12));
            addView(name, after);
        }

        @Override
        public void setSelected(boolean selected) {
            super.setSelected(selected);
            draw();
        }

        @Override
        protected void onFocusChanged(boolean gained, int direction, android.graphics.Rect previous) {
            super.onFocusChanged(gained, direction, previous);
            draw();
            if (gained) {
                MenuLook.blink(this, .45f, MenuLook.FOCUS_MS);
            }
        }

        private void draw() {
            setBackground(isFocused() ? MenuLook.focused(getContext(), 8)
                    : isSelected() ? MenuLook.area(getContext(), 0x1CD0BCFF, 8, 0) : null);
            int colour = isSelected() ? MenuLook.ACCENT : MenuLook.TEXT;
            name.setTextColor(colour);
            icon.setImageTintList(android.content.res.ColorStateList.valueOf(
                    isSelected() ? MenuLook.ACCENT : MenuLook.TEXT_2));
        }
    }
}
