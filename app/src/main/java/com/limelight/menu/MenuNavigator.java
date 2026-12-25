package com.limelight.menu;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Where the stream's menu is: its page, the focus, the question asked. Plain logic; StreamMenu draws it. */
public final class MenuNavigator {
    /** What a press or a move did. */
    public enum Step {
        NOTHING,
        FOCUS,
        CHANGED,
        PAGE_IN,
        PAGE_OUT,
        ASK,
        ASK_OVER,
        /** Close the menu, then run {@link #picked()}. */
        RUN,
        CLOSE
    }

    private final Deque<MenuPage> pages = new ArrayDeque<>();
    // The rows that opened the pages above the first: B returns to them
    private final Deque<MenuItem> openers = new ArrayDeque<>();
    private MenuItem focus;
    private boolean asking;
    private boolean onGo;
    private Runnable picked;

    public MenuNavigator(MenuPage first) {
        pages.push(first);
        focus = first.lines().get(0).get(0);
    }

    /** The focus starts on {@code item}, one of the first page's. */
    void startOn(MenuItem item) {
        focus = item;
    }

    public MenuPage page() {
        return pages.peek();
    }

    public MenuItem focus() {
        return focus;
    }

    /** The question open now, or null. */
    public MenuItem asked() {
        return asking ? focus : null;
    }

    /** With a question open: the focus is on the answer that goes ahead, not on the one that stays. */
    public boolean onGo() {
        return asking && onGo;
    }

    public Runnable picked() {
        return picked;
    }

    public Step move(int dx, int dy) {
        if (asking) {
            boolean go = dx == 0 ? onGo : dx > 0;
            if (go == onGo) {
                return Step.NOTHING;
            }
            onGo = go;
            return Step.FOCUS;
        }
        List<List<MenuItem>> lines = page().lines();
        int line = 0;
        while (!lines.get(line).contains(focus)) {
            line++;
        }
        int column = lines.get(line).indexOf(focus);
        line = clamp(line + dy, lines.size());
        MenuItem next = lines.get(line).get(clamp(column + dx, lines.get(line).size()));
        if (next == focus) {
            return Step.NOTHING;
        }
        focus = next;
        return Step.FOCUS;
    }

    public Step press() {
        if (asking) {
            if (!onGo) {
                return back();
            }
            picked = focus.run;
            return Step.RUN;
        }
        switch (focus.kind) {
            case SWITCH:
            case CHOICE:
                focus.run.run();
                return Step.CHANGED;
            case PAGE:
                openers.push(focus);
                pages.push(focus.page);
                focus = focus.page.lines().get(0).get(0);
                return Step.PAGE_IN;
            case QUESTION:
                asking = true;
                onGo = false;
                return Step.ASK;
            default:
                picked = focus.run;
                return Step.RUN;
        }
    }

    /** One level back: the question, the page, the menu. */
    public Step back() {
        if (asking) {
            asking = false;
            return Step.ASK_OVER;
        }
        if (openers.isEmpty()) {
            return Step.CLOSE;
        }
        pages.pop();
        focus = openers.pop();
        return Step.PAGE_OUT;
    }

    /** A finger on an entry of this page: the focus goes there, then as A. */
    public Step tap(MenuItem item) {
        asking = false;
        focus = item;
        return press();
    }

    /** A finger on one of the question's answers. */
    public Step answer(boolean go) {
        if (!asking) {
            return Step.NOTHING;
        }
        onGo = go;
        return press();
    }

    private static int clamp(int index, int size) {
        return Math.max(0, Math.min(size - 1, index));
    }

    /**
     * Where a list scrolled to {@code scroll} goes so that top..bottom is in view with {@code margin} around it. The
     * first entries bring the list's own top back ({@code head}: how far down that counts).
     */
    public static int reveal(int scroll, int height, int content, int top, int bottom, int margin, int head) {
        int to = scroll;
        if (top < to + margin) {
            to = top - margin;
        }
        if (bottom > to + height - margin) {
            to = bottom - height + margin;
        }
        if (top < head) {
            to = 0;
        }
        return Math.max(0, Math.min(to, Math.max(0, content - height)));
    }
}
