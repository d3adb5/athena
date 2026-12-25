package com.limelight.suspend;

import android.os.SystemClock;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.look.Look;
import com.limelight.look.Looks;
import com.limelight.menu.MenuLook;

/**
 * The launch screen's answer when a resume-only connection finds no game to resume: what happened, "Close", and,
 * when nothing else runs on the host, "Start it". Focus starts on Close; left and right move, A presses, B closes.
 * The screen stays black in every look; only the button with the focus takes the accent.
 */
public final class StartQuestion {
    private static final float LOGO_AT = .34f;
    private static final int LOGO_DP = 150;
    private static final int FADE_MS = 150;

    private final Look look = Looks.now();
    private final FrameLayout curtain;
    private final Runnable close;
    private final Runnable start;
    private final LinearLayout words;
    private final TextView[] buttons;
    private int focused;
    private boolean answered;
    // Uptime: a key pressed before the question showed isn't an answer to it
    private long shownAt;
    private boolean stickHeld;
    private final View.OnLayoutChangeListener place = (v, l, t, r, b, ol, ot, or, ob) -> place(b - t);

    /** {@code start} null: no "Start it" button. */
    public StartQuestion(FrameLayout curtain, CharSequence title, CharSequence line, Runnable close, Runnable start) {
        this.curtain = curtain;
        this.close = close;
        this.start = start;
        words = new LinearLayout(curtain.getContext());
        words.setOrientation(LinearLayout.VERTICAL);
        words.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView head = text(title, 18, 0xFFFFFFFF);
        words.addView(head);
        TextView under = text(line, 15, 0xB3FFFFFF);
        LinearLayout.LayoutParams below = wrap();
        below.topMargin = dp(4);
        words.addView(under, below);

        LinearLayout row = new LinearLayout(curtain.getContext());
        LinearLayout.LayoutParams pills = wrap();
        pills.topMargin = dp(13); // 18 to the pill, less the focus ring's room
        words.addView(row, pills);
        buttons = new TextView[start == null ? 1 : 2];
        buttons[0] = button(row, R.string.start_close, 0);
        if (start != null) {
            buttons[1] = button(row, R.string.start_it, 1);
        }
        refresh();
    }

    public void show() {
        shownAt = SystemClock.uptimeMillis();
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        params.leftMargin = dp(32);
        params.rightMargin = dp(32);
        curtain.addView(words, params);
        curtain.addOnLayoutChangeListener(place);
        place(curtain.getHeight());
        words.setAlpha(0f);
        words.animate().alpha(1f).setDuration(FADE_MS);
    }

    // The logo moves up to make room, the words under it
    private void place(int height) {
        if (height <= 0) {
            return;
        }
        View logo = curtain.findViewById(R.id.launchCurtainLogo);
        if (logo != null) {
            logo.setTranslationY((LOGO_AT - .5f) * height);
        }
        words.setTranslationY(LOGO_AT * height + dp(LOGO_DP / 2 + 13));
    }

    /** True: the key was the question's. The volume and the like stay Android's. */
    public boolean takesKey(KeyEvent event) {
        int key = event.getKeyCode();
        if (event.isSystem() && key != KeyEvent.KEYCODE_BACK) {
            return false;
        }
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean up = event.getAction() == KeyEvent.ACTION_UP && event.getDownTime() >= shownAt && !event.isCanceled();
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down) {
                    focus(0);
                }
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) {
                    focus(1);
                }
                break;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (up) {
                    press(focused);
                }
                break;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
                if (up) {
                    press(0);
                }
                break;
            default:
                break;
        }
        return true;
    }

    /** The D-pad as a hat, or the left stick. */
    public boolean takesMotion(MotionEvent event) {
        if ((event.getSource() & InputDevice.SOURCE_CLASS_JOYSTICK) == 0) {
            return false;
        }
        float x = event.getAxisValue(MotionEvent.AXIS_HAT_X);
        if (x == 0) {
            x = event.getAxisValue(MotionEvent.AXIS_X);
        }
        if (Math.abs(x) < .5f) {
            stickHeld = false;
        } else if (!stickHeld) {
            stickHeld = true;
            focus(x < 0 ? 0 : 1);
        }
        return true;
    }

    public int focused() {
        return focused;
    }

    private void focus(int which) {
        if (which < buttons.length && which != focused) {
            focused = which;
            refresh();
            MenuLook.blink(buttons[which], .45f, MenuLook.FOCUS_MS);
        }
    }

    private void press(int which) {
        if (answered) {
            return;
        }
        answered = true;
        (which == 0 ? close : start).run();
    }

    private void refresh() {
        for (int i = 0; i < buttons.length; i++) {
            boolean on = i == focused;
            buttons[i].setTextColor(on ? look.onAccent : 0xFFFFFFFF);
            buttons[i].setBackground(MenuLook.area(curtain.getContext(), on ? look.accent : 0x1FFFFFFF, 22, 0));
            View ring = (View) buttons[i].getParent();
            android.graphics.drawable.GradientDrawable edge = new android.graphics.drawable.GradientDrawable();
            edge.setCornerRadius(dp(27));
            edge.setStroke(dp(2), look.ring);
            ring.setBackground(on ? edge : null);
        }
    }

    // A pill in a frame 5 dp around it, where the focus ring is drawn
    private TextView button(LinearLayout row, int label, int which) {
        FrameLayout ring = new FrameLayout(curtain.getContext());
        ring.setPadding(dp(5), dp(5), dp(5), dp(5));
        TextView button = text(curtain.getContext().getText(label), 15, 0xFFFFFFFF);
        button.setMinWidth(dp(150));
        button.setPadding(dp(20), 0, dp(20), 0);
        button.setOnClickListener(v -> press(which));
        ring.addView(button, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, dp(44)));
        row.addView(ring);
        return button;
    }

    private TextView text(CharSequence words, int sp, int colour) {
        TextView view = MenuLook.text(curtain.getContext(), words, sp, colour);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private int dp(float value) {
        return MenuLook.dp(curtain.getContext(), value);
    }
}
