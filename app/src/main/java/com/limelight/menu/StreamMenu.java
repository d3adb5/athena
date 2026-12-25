package com.limelight.menu;

import android.animation.ObjectAnimator;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.TypefaceSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.look.Look;
import com.limelight.look.Looks;

import java.util.ArrayList;
import java.util.List;

/**
 * The menu over the stream: a sheet at the right edge in its own window, so the game gets no input meanwhile. It draws
 * what MenuNavigator decides; nothing is focusable (no key spent on leaving touch mode). {@link #ofItem}: the lists'.
 */
public final class StreamMenu extends Dialog {
    /** The status line's numbers (MenuStatus), asked once a second while the menu shows. */
    public interface Status {
        String[] numbers();
    }

    private static final int[] STATUS = {R.string.stream_menu_fps, R.string.stream_menu_network,
            R.string.stream_menu_decode, R.string.stream_menu_bitrate};
    private static final long STATUS_MS = 1000;

    private final MenuNavigator navigator;
    private final String title;
    private final String subtitle;
    private final Status status;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final TextView[] numbers = new TextView[STATUS.length];
    private final List<MenuEntry> entries = new ArrayList<>();

    private Look look = Looks.now();
    private Drawable behind;
    private FrameLayout root;
    private View shade;
    private LinearLayout sheet;
    private FrameLayout header;
    private ScrollView scroll;
    private LinearLayout list;
    private ImageView art;
    private Bitmap picture;
    private MenuQuestion question;
    private MenuEntry asker;
    private ObjectAnimator scrolling;
    private int pressed = KeyEvent.KEYCODE_UNKNOWN;
    private boolean closing;
    private Runnable then;
    private Runnable gone;

    public StreamMenu(Context context, MenuPage first, String title, String subtitle, Status status) {
        this(context, R.style.StreamMenuTheme, first, title, subtitle, status);
    }

    /** A list item's actions: a narrower sheet over a window with system bars, no picture, no status line. */
    public static StreamMenu ofItem(Context context, MenuPage actions, String title, String subtitle, Runnable gone) {
        StreamMenu menu = new StreamMenu(context, R.style.ItemSheetTheme, actions, title, subtitle, null);
        menu.gone = gone;
        return menu;
    }

    /** Behind the menu, in place of what the window lies over: the preview's picture. Before it shows. */
    public StreamMenu behind(Drawable picture) {
        behind = picture;
        return this;
    }

    /** The focus starts on {@code item}. Before it shows. */
    public StreamMenu startOn(MenuItem item) {
        navigator.startOn(item);
        return this;
    }

    private StreamMenu(Context context, int theme, MenuPage first, String title, String subtitle, Status status) {
        super(context, theme);
        navigator = new MenuNavigator(first);
        this.title = title;
        this.subtitle = subtitle;
        this.status = status;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window window = getWindow();
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        // The game's keyboard, if it shows, stays the game's
        window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams params = window.getAttributes();
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(params);
        }
        // As Game: no system bar comes with the menu
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | (inGame() ? View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY : 0));
        if (!inGame() && look.light) {
            MenuLook.bars(window, look);
        }
        setContentView(build());
        fill();
        reveal(false);
        if (look.menuInMs > 0) {
            shade.setAlpha(0f);
            sheet.setTranslationX(dp(width()));
            shade.animate().alpha(1f).setDuration(look.menuInMs).setInterpolator(MenuLook.EASE_OUT);
            sheet.animate().translationX(0f).setDuration(look.menuInMs)
                    .setInterpolator(MenuLook.in(look.menuEasing)).withLayer();
        }
        setOnDismissListener(dialog -> {
            main.removeCallbacks(tick);
            Runnable run = then;
            then = null;
            if (run != null) {
                run.run();
            }
            if (gone != null) {
                gone.run();
            }
        });
    }

    private boolean inGame() {
        return status != null;
    }

    private int width() {
        return inGame() ? look.menuWidth : MenuLook.ITEM_WIDTH;
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (inGame()) {
            tick();
        }
    }

    // The status line is read only while it can be seen: not behind another app, with the stream kept there
    private void watch(boolean seen) {
        main.removeCallbacks(tick);
        if (seen && inGame() && !closing) {
            tick();
        }
    }

    @Override
    protected void onStop() {
        main.removeCallbacks(tick);
        super.onStop();
    }

    /** The game's picture, once it is read. */
    public void setPicture(Bitmap bitmap) {
        picture = bitmap;
        if (art != null) {
            art.setImageBitmap(bitmap);
        }
    }

    /** Showing and not on its way out. */
    public boolean isOpen() {
        return isShowing() && !closing;
    }

    /** Slides out; {@code after} runs once the window is gone. */
    public void close(Runnable after) {
        if (closing) {
            return;
        }
        closing = true;
        then = after;
        shade.animate().alpha(0f).setDuration(look.menuOutMs).setInterpolator(MenuLook.out(look.menuEasing));
        sheet.animate().translationX(sheet.getWidth()).setDuration(look.menuOutMs)
                .setInterpolator(MenuLook.out(look.menuEasing)).withLayer().withEndAction(this::dismiss);
    }

    /** Gone at once, and whatever it was about to run with it: the stream leaves. */
    public void drop() {
        closing = true;
        then = null;
        if (sheet != null) {
            sheet.animate().withEndAction(null).cancel();
        }
        dismiss();
    }

    @Override
    public void onBackPressed() {
        back();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        MenuKeys key = MenuKeys.of(event.getKeyCode(), event.isSystem());
        if (key == MenuKeys.SYSTEM) {
            return super.dispatchKeyEvent(event);
        }
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (closing) {
            return true;
        }
        switch (key) {
            case UP:
            case DOWN:
            case LEFT:
            case RIGHT:
                if (down) {
                    follow(navigator.move(key == MenuKeys.LEFT ? -1 : key == MenuKeys.RIGHT ? 1 : 0,
                            key == MenuKeys.UP ? -1 : key == MenuKeys.DOWN ? 1 : 0));
                }
                break;
            case PRESS:
            case BACK:
                // On the release: the game would get the rest of a press that closes the menu
                if (down) {
                    if (event.getRepeatCount() == 0) {
                        pressed = event.getKeyCode();
                    }
                } else if (pressed == event.getKeyCode()) {
                    pressed = KeyEvent.KEYCODE_UNKNOWN;
                    if (!event.isCanceled()) {
                        if (key == MenuKeys.PRESS) {
                            follow(navigator.press());
                        } else {
                            back();
                        }
                    }
                }
                break;
            default:
                break;
        }
        return true;
    }

    private void back() {
        if (!closing) {
            follow(navigator.back());
        }
    }

    private void follow(MenuNavigator.Step step) {
        switch (step) {
            case NOTHING:
                return;
            case RUN:
                close(navigator.picked());
                return;
            case CLOSE:
                close(null);
                return;
            case PAGE_IN:
            case PAGE_OUT:
                fill();
                reveal(false);
                boolean in = step == MenuNavigator.Step.PAGE_IN;
                MenuLook.slideIn(look, in ? 1 : -1, in ? look.pageInMs : look.pageOutMs, header, list);
                return;
            default:
                update(true);
                reveal(true);
                if (step == MenuNavigator.Step.FOCUS && navigator.asked() == null && navigator.focus().seen != null) {
                    navigator.focus().seen.run();
                }
        }
    }

    /** Drawn again in another look, as it stands: the colours to pick from show themselves. */
    public void paint(Look to) {
        look = to;
        if (root != null && !closing) {
            dress();
            fill();
            reveal(false);
        }
    }

    // Colours and corners; a shadow would show through a sheet that isn't opaque
    private void dress() {
        shade.setBackgroundColor(look.shade);
        sheet.setBackground(MenuLook.sheet(getContext(), look));
        sheet.setElevation(look.sheet >>> 24 == 0xFF ? dp(16) : 0);
        for (TextView number : numbers) {
            if (number != null) {
                number.setTextColor(look.text2);
            }
        }
    }

    private View build() {
        Context context = getContext();
        root = new FrameLayout(context) {
            @Override
            protected void onWindowVisibilityChanged(int visibility) {
                super.onWindowVisibilityChanged(visibility);
                watch(visibility == View.VISIBLE);
            }
        };
        root.setMotionEventSplittingEnabled(false);
        root.setBackground(behind);
        shade = new View(context);
        root.addView(shade);
        root.setOnClickListener(v -> close(null));
        root.setFocusable(false);

        sheet = new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(10), dp(6), dp(10), dp(4));
        sheet.setClickable(true); // a miss beside a row isn't a tap on the game
        sheet.setFocusable(false);
        header = new FrameLayout(context);
        LinearLayout.LayoutParams top = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        top.bottomMargin = dp(4);
        sheet.addView(header, top);

        scroll = new ScrollView(context);
        scroll.setFocusable(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        if (inGame()) {
            sheet.addView(statusLine(),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28)));
        } else {
            sheet.setOnApplyWindowInsetsListener((view, insets) -> {
                view.setPadding(dp(10), dp(6) + insets.getSystemWindowInsetTop(), dp(10),
                        dp(4) + insets.getSystemWindowInsetBottom());
                return insets;
            });
        }
        int width = Math.min(dp(width()), context.getResources().getDisplayMetrics().widthPixels);
        root.addView(sheet, new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT));
        dress();
        return root;
    }

    private View statusLine() {
        Context context = getContext();
        LinearLayout line = new LinearLayout(context);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(8), 0, dp(8), 0);
        for (int i = 0; i < numbers.length; i++) {
            if (i > 0) {
                line.addView(new View(context), new LinearLayout.LayoutParams(0, 0, 1));
            }
            numbers[i] = MenuLook.text(context, "", MenuLook.NOTE_SP, look.text2);
            numbers[i].setSingleLine();
            line.addView(numbers[i]);
        }
        return line;
    }

    /** Draws the navigator's page. */
    private void fill() {
        Context context = getContext();
        MenuPage page = navigator.page();
        if (question != null) {
            question.stop();
        }
        question = null;
        asker = null;
        entries.clear();
        header.removeAllViews();
        header.addView(page.title == null ? gameHeader() : chip(page), new FrameLayout.LayoutParams(
                page.title == null ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        list.removeAllViews();
        if (!page.rounds.isEmpty()) {
            LinearLayout rounds = new LinearLayout(context);
            rounds.setPadding(dp(14), dp(1), dp(14), dp(8));
            for (MenuItem item : page.rounds) {
                if (rounds.getChildCount() > 0) {
                    rounds.addView(new View(context), new LinearLayout.LayoutParams(0, 0, 1));
                }
                rounds.addView(entry(MenuEntry.round(context, item, look)),
                        new LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            list.addView(rounds);
        }
        addRows(page.rows);
        if (!page.last.isEmpty()) {
            View line = new View(context);
            line.setBackgroundColor(look.line);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    Math.max(1, dp(1)));
            params.setMargins(dp(8), dp(6), dp(8), dp(6));
            list.addView(line, params);
            addRows(page.last);
        }
        update(false);
    }

    private void addRows(List<MenuItem> items) {
        for (MenuItem item : items) {
            MenuEntry row = entry(MenuEntry.row(getContext(), item, look));
            list.addView(row);
            if (item.kind == MenuItem.Kind.QUESTION) {
                asker = row;
                question = new MenuQuestion(getContext(), item, look);
                question.setVisibility(View.GONE);
                question.stay.setOnClickListener(v -> tapped(() -> navigator.answer(false)));
                question.go.setOnClickListener(v -> tapped(() -> navigator.answer(true)));
                question.stay.setFocusable(false);
                question.go.setFocusable(false);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                params.setMargins(0, dp(2), 0, dp(2));
                list.addView(question, params);
            }
        }
    }

    private MenuEntry entry(MenuEntry view) {
        view.setOnClickListener(v -> tapped(() -> navigator.tap(view.item)));
        view.setFocusable(false);
        entries.add(view);
        return view;
    }

    private interface Tap {
        MenuNavigator.Step run();
    }

    private void tapped(Tap tap) {
        if (!closing) {
            follow(tap.run());
        }
    }

    /** The focus, the states and the question as they are now. */
    private void update(boolean animate) {
        boolean asking = navigator.asked() != null;
        for (MenuEntry entry : entries) {
            entry.update(!asking && entry.item == navigator.focus(), animate);
        }
        if (question == null) {
            return;
        }
        if (asking) {
            question.update(navigator.onGo());
            if (asker.getVisibility() == View.VISIBLE) {
                asker.setVisibility(View.GONE);
                question.setVisibility(View.VISIBLE);
                question.fold(true, null);
            } else if (question.folding()) {
                question.fold(true, null); // asked again while it folded
            }
        } else if (question.getVisibility() == View.VISIBLE && !question.folding()) {
            question.fold(false, () -> {
                question.setVisibility(View.GONE);
                asker.setVisibility(View.VISIBLE);
            });
        }
    }

    private View gameHeader() {
        Context context = getContext();
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), 0, dp(8), 0);
        if (inGame()) {
            addPicture(row);
        }
        LinearLayout words = new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(oneLine(MenuLook.medium(MenuLook.text(context, title, look.titleSp, look.text))));
        if (subtitle != null) {
            words.addView(oneLine(MenuLook.text(context, subtitle, MenuLook.NOTE_SP, look.text2)));
        }
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        rest.setMarginStart(inGame() ? dp(12) : 0);
        row.addView(words, rest);
        return row;
    }

    private void addPicture(LinearLayout row) {
        art = new ImageView(getContext());
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setClipToOutline(true);
        art.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(6));
            }
        });
        if (picture != null) {
            art.setImageBitmap(picture);
        } else {
            art.setImageResource(R.mipmap.ic_launcher);
        }
        row.addView(art, new LinearLayout.LayoutParams(dp(32), dp(32)));
    }

    private View chip(MenuPage page) {
        Context context = getContext();
        FrameLayout row = new FrameLayout(context);
        row.setPadding(dp(8), 0, dp(8), 0);
        LinearLayout chip = new LinearLayout(context);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(10), 0, dp(12), 0);
        chip.setBackground(MenuLook.area(context, look.chip, 14, 0));
        chip.addView(MenuLook.icon(context, page.rows.get(0).icon, look.accent),
                new LinearLayout.LayoutParams(dp(18), dp(18)));
        LinearLayout.LayoutParams after = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        after.setMarginStart(dp(8));
        chip.addView(oneLine(MenuLook.medium(MenuLook.text(context, page.title, MenuLook.VALUE_SP, look.accent))),
                after);
        row.addView(chip, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28)));
        return row;
    }

    private static TextView oneLine(TextView view) {
        view.setSingleLine();
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    private void tick() {
        String[] now = status.numbers();
        for (int i = 0; i < numbers.length; i++) {
            String words = getContext().getString(STATUS[i], now[i]);
            SpannableString text = new SpannableString(words);
            int at = words.indexOf(now[i]);
            if (at >= 0) {
                text.setSpan(new ForegroundColorSpan(look.text), at, at + now[i].length(), 0);
                text.setSpan(new TypefaceSpan("sans-serif-medium"), at, at + now[i].length(), 0);
            }
            numbers[i].setText(text);
        }
        // A state changed from elsewhere (the microphone, from the Quick Panel)
        update(true);
        main.removeCallbacks(tick);
        main.postDelayed(tick, STATUS_MS);
    }

    /** Brings what has the focus into view, once it is laid out. */
    private void reveal(boolean glide) {
        list.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                list.getViewTreeObserver().removeOnPreDrawListener(this);
                View target = focused();
                if (target == null) {
                    return true;
                }
                int top = 0;
                for (View view = target; view != list && view.getParent() instanceof View;
                        view = (View) view.getParent()) {
                    top += view.getTop();
                }
                int to = MenuNavigator.reveal(scroll.getScrollY(), scroll.getHeight(), list.getHeight(), top,
                        top + target.getHeight(), dp(6), dp(60));
                if (scrolling != null) {
                    scrolling.cancel();
                }
                if (!glide || !look.motion) {
                    scroll.setScrollY(to);
                } else if (to != scroll.getScrollY()) {
                    scrolling = ObjectAnimator.ofInt(scroll, "scrollY", to).setDuration(MenuLook.SCROLL_MS);
                    scrolling.setInterpolator(MenuLook.EASE_OUT);
                    scrolling.start();
                }
                return true;
            }
        });
        list.invalidate();
    }

    private View focused() {
        if (navigator.asked() != null) {
            return question;
        }
        for (MenuEntry entry : entries) {
            if (entry.item == navigator.focus()) {
                // Its question still folds in its place
                return entry.getVisibility() == View.GONE ? question : entry;
            }
        }
        return null;
    }

    private int dp(float value) {
        return MenuLook.dp(getContext(), value);
    }
}
