package com.limelight.menu;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * The stream menu's colours, sizes (dp, text in sp) and times, all of them here: Retroid Tools' Quick Panel's defaults,
 * so both sheets look like one console. The panel's own key is named where one fits. The settings and the host and game
 * lists draw with them too.
 */
public final class MenuLook {
    public static final int BACKGROUND = 0xFF1C1B1F; // panel.background, panel.opacity
    public static final int TEXT = 0xFFE6E1E5; // panel.text
    public static final int TEXT_2 = 0xFFCAC4D0;
    public static final int ACCENT = 0xFFD0BCFF; // panel.accent
    public static final int ON_ACCENT = 0xFF381E72;
    public static final int SHADE = 0x730A090C; // panel.dim
    public static final int FOCUS = 0x38D0BCFF; // list.focus_opacity
    public static final int CHIP = 0x1FD0BCFF;
    public static final int BUTTON = 0x1AE6E1E5;
    public static final int TRACK = 0x33E6E1E5;
    public static final int LINE = 0x29E6E1E5;
    public static final int RING = 0xFF64B5F6;
    public static final int RED_TEXT = 0xFFF28B82;
    public static final int RED = 0xFFE53935; // controls.danger_color
    public static final int RED_BUTTON = 0x66E53935;
    public static final int RED_AREA = 0x24E53935;

    public static final int WIDTH = 360;
    public static final int ITEM_WIDTH = 300;
    public static final int ROW_HEIGHT = 44;
    public static final int TITLE_SP = 16; // list.title_size
    public static final int NOTE_SP = 13;
    public static final int VALUE_SP = 14;

    public static final int ENTER_MS = 220; // panel.side_enter_ms
    public static final int EXIT_MS = 180; // panel.side_exit_ms
    public static final int PAGE_IN_MS = 240; // motion.submenu_enter_ms
    public static final int PAGE_OUT_MS = 220;
    public static final int PAGE_SLIDE = 32;
    public static final int SCROLL_MS = 150;
    public static final int SWITCH_MS = 150;
    public static final int FOCUS_MS = 120;

    public static final Interpolator SHEET_IN = new PathInterpolator(.22f, 1f, .36f, 1f); // panel.side_easing
    public static final Interpolator SHEET_OUT = new PathInterpolator(.4f, 0f, 1f, 1f);
    public static final Interpolator ENTER = new PathInterpolator(.05f, .7f, .1f, 1f);
    public static final Interpolator LEAVE = new PathInterpolator(.3f, 0f, .8f, .15f);
    public static final Interpolator EASE_OUT = new PathInterpolator(0f, 0f, .58f, 1f);

    private MenuLook() {}

    public static int dp(View view, float value) {
        return dp(view.getContext(), value);
    }

    public static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }

    public static TextView text(Context context, CharSequence words, int sp, int colour) {
        TextView view = new TextView(context);
        view.setIncludeFontPadding(false);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(colour);
        view.setText(words);
        return view;
    }

    public static TextView medium(TextView view) {
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    public static ImageView icon(Context context, int drawable, int colour) {
        ImageView view = new ImageView(context);
        view.setImageResource(drawable);
        view.setImageTintList(ColorStateList.valueOf(colour));
        return view;
    }

    /** A rounded area, with an edge inside it unless {@code edge} is 0. */
    public static GradientDrawable area(Context context, int colour, float corner, int edge) {
        GradientDrawable area = new GradientDrawable();
        area.setColor(colour);
        area.setCornerRadius(dp(context, corner));
        if (edge != 0) {
            area.setStroke(dp(context, 2), edge);
        }
        return area;
    }

    public static GradientDrawable focused(Context context, float corner) {
        return area(context, FOCUS, corner, ACCENT);
    }

    /** What changed stands out for a moment. */
    public static void blink(View view, float from, int ms) {
        view.setAlpha(from);
        view.animate().alpha(1f).setDuration(ms).setInterpolator(EASE_OUT);
    }
}
