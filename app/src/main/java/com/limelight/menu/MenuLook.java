package com.limelight.menu;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.Window;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.limelight.look.Look;
import com.limelight.look.Looks;

import local.retroid.client.protocol.PanelLook;

/**
 * What the stream's menu, the settings and the lists are drawn with: the sizes (dp, text in sp) and times that never
 * change, and {@link Look}'s values as drawables and motion.
 */
public final class MenuLook {
    public static final int ITEM_WIDTH = 300;
    public static final int ROW_HEIGHT = 44;
    public static final int NOTE_SP = 13;
    public static final int VALUE_SP = 14;

    public static final int SCROLL_MS = 150;
    public static final int SWITCH_MS = 150;
    public static final int FOCUS_MS = 120;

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

    public static GradientDrawable focused(Context context, Look look, float corner) {
        return area(context, look.focus, corner, look.accent);
    }

    /** A colour to look at, 18 dp, with a thin edge for one like its background. */
    public static GradientDrawable dot(Context context, int colour) {
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(colour);
        dot.setStroke(Math.max(1, dp(context, 1)), 0x99808080);
        dot.setSize(dp(context, 18), dp(context, 18));
        return dot;
    }

    /** The menu's sheet at the right edge. */
    public static GradientDrawable sheet(Context context, Look look) {
        GradientDrawable sheet = new GradientDrawable();
        sheet.setColor(look.sheet);
        float corner = dp(context, look.menuCorner);
        sheet.setCornerRadii(new float[]{corner, corner, 0, 0, 0, 0, corner, corner});
        return sheet;
    }

    /** One of PanelLook's easings, for what comes in. */
    public static Interpolator in(String easing) {
        switch (easing) {
            case PanelLook.SHARP:
                return new PathInterpolator(.22f, 1f, .36f, 1f);
            case PanelLook.GENTLE:
                return EASE_OUT;
            default:
                return new PathInterpolator(.05f, .7f, .1f, 1f);
        }
    }

    /** The same easing for what goes. */
    public static Interpolator out(String easing) {
        switch (easing) {
            case PanelLook.SHARP:
                return new PathInterpolator(.4f, 0f, 1f, 1f);
            case PanelLook.GENTLE:
                return new PathInterpolator(.42f, 0f, 1f, 1f);
            default:
                return new PathInterpolator(.3f, 0f, .8f, .15f);
        }
    }

    /** A page's parts come in from one side: {@code by} below 0 from the left. */
    public static void slideIn(Look look, int by, int ms, View... parts) {
        for (View view : parts) {
            view.animate().cancel();
            view.setTranslationX(ms == 0 ? 0f : dp(view, by < 0 ? -look.pageShift : look.pageShift));
            view.setAlpha(ms == 0 ? 1f : 0f);
            if (ms > 0) {
                view.animate().translationX(0f).alpha(1f).setDuration(ms).setInterpolator(in(look.pageEasing))
                        .withLayer();
            }
        }
    }

    /** The system's icons in the bars, dark over a light look. */
    public static void bars(Window window, Look look) {
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(window, window.getDecorView());
        bars.setAppearanceLightStatusBars(look.light);
        bars.setAppearanceLightNavigationBars(look.light);
    }

    /** What changed stands out for a moment. */
    public static void blink(View view, float from, int ms) {
        if (!Looks.now().motion) {
            view.animate().cancel();
            view.setAlpha(1f);
            return;
        }
        view.setAlpha(from);
        view.animate().alpha(1f).setDuration(ms).setInterpolator(EASE_OUT);
    }
}
