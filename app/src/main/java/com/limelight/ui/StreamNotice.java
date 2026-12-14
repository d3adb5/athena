package com.limelight.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import local.retroid.client.NoticeStyleClient;
import local.retroid.client.protocol.NoticeStyle;

/**
 * An in-stream notice as Retroid Tools' pill (NoticeStyle), in the stream's own view tree (no window of its own), at
 * the top edge so it never covers the game's centre. One at a time: a new one replaces it.
 */
public final class StreamNotice {
    public static final long SHORT_MS = 2000;
    public static final long LONG_MS = 3500;
    private static final int TOP_MARGIN_DP = 20;

    private final FrameLayout root;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable hide = this::hide;
    private TextView view;

    public StreamNotice(FrameLayout root) {
        this.root = root;
    }

    /**
     * Retroid Tools' notice style if it is on (within a reader's bounds), else null: Toasts as before. Blocking: not
     * on the main thread.
     */
    public static NoticeStyle readStyle(Context context) {
        try {
            NoticeStyle style = NoticeStyleClient.read(context);
            return style != null && style.enabled ? style : null;
        } catch (RuntimeException e) {
            return null; // as before: whatever the provider does, the stream's thread asking for it survives
        }
    }

    public void show(NoticeStyle style, CharSequence text, boolean longer) {
        if (view == null) {
            view = new TextView(root.getContext());
            view.setMaxLines(3);
            view.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            params.topMargin = dp(TOP_MARGIN_DP);
            int side = dp(32);
            params.leftMargin = side;
            params.rightMargin = side;
            root.addView(view, params);
        }
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(style.backgroundArgb());
        // A pill's radius rounds its ends fully (one line); taller notices use corner_dp
        pill.setCornerRadius(style.pill ? dp(64) : dp(style.cornerDp));
        view.setBackground(pill);
        view.setElevation(dp(style.elevationDp));
        view.setTranslationZ(dp(10000)); // over the launch curtain and the overlays
        view.setTextColor(style.text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, style.textSp);
        view.setPadding(dp(style.paddingHDp), dp(style.paddingVDp), dp(style.paddingHDp), dp(style.paddingVDp));
        view.setText(text);
        view.animate().cancel();
        view.setAlpha(0f);
        view.setVisibility(View.VISIBLE);
        view.animate().alpha(1f).setDuration(120).start();
        main.removeCallbacks(hide);
        main.postDelayed(hide, longer ? LONG_MS : SHORT_MS);
    }

    public void hide() {
        main.removeCallbacks(hide);
        if (view != null && view.getVisibility() == View.VISIBLE) {
            TextView v = view;
            v.animate().alpha(0f).setDuration(150).withEndAction(() -> v.setVisibility(View.GONE)).start();
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                root.getResources().getDisplayMetrics()));
    }
}
