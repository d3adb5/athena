package com.limelight.ui;

import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.limelight.R;

import local.retroid.client.protocol.NoticeStyle;

/**
 * The slow-connection warning in the notice style: at the top right in full, after a moment only its icon, until the
 * connection is good again. Other notices don't touch it. Main thread.
 */
public final class ConnectionWarning {
    public static final long FULL_MS = 3500;
    private static final int IN_MS = 120, OUT_MS = 150;

    private final FrameLayout root;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable shrink = this::shrink;
    private LinearLayout card;
    private TextView words;
    private NoticeStyle style;
    private boolean shown;
    private boolean small;
    private boolean hidden;

    public ConnectionWarning(FrameLayout root) {
        this.root = root;
    }

    /** {@code advice} may be null. While already showing, only the words change. */
    public void show(NoticeStyle style, CharSequence title, CharSequence advice) {
        this.style = style;
        if (card == null) {
            build();
        }
        SpannableStringBuilder text = new SpannableStringBuilder(title);
        if (advice != null) {
            int from = text.length() + 1;
            text.append('\n').append(advice);
            text.setSpan(new ForegroundColorSpan(style.textSecondary), from, text.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new AbsoluteSizeSpan(style.textSp - 1, true), from, text.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        words.setTextColor(style.text);
        words.setTextSize(TypedValue.COMPLEX_UNIT_SP, style.textSp);
        words.setText(text);
        if (shown) {
            return;
        }
        shown = true;
        small = false;
        dress();
        card.animate().cancel();
        card.setScaleX(1f);
        card.setScaleY(1f);
        card.setAlpha(0f);
        card.setVisibility(hidden ? View.GONE : View.VISIBLE);
        card.animate().alpha(1f).setDuration(IN_MS);
        main.postDelayed(shrink, FULL_MS);
    }

    public void clear() {
        if (!shown) {
            return;
        }
        shown = false;
        main.removeCallbacks(shrink);
        LinearLayout leaving = card;
        leaving.animate().cancel();
        leaving.animate().alpha(0f).setDuration(OUT_MS).withEndAction(() -> leaving.setVisibility(View.GONE));
    }

    /** Picture-in-picture shows no overlays. */
    public void setHidden(boolean hidden) {
        this.hidden = hidden;
        if (card != null) {
            card.setVisibility(shown && !hidden ? View.VISIBLE : View.GONE);
        }
    }

    public boolean isSmall() {
        return small;
    }

    private void build() {
        card = new LinearLayout(root.getContext());
        card.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(root.getContext());
        icon.setImageResource(R.drawable.ic_stream_warning);
        card.addView(icon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        words = new TextView(root.getContext());
        LinearLayout.LayoutParams after = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        after.setMarginStart(dp(8));
        card.addView(words, after);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
        params.topMargin = dp(10);
        params.rightMargin = dp(10);
        root.addView(card, params);
    }

    // The full card, or the round icon
    private void dress() {
        GradientDrawable background = new GradientDrawable();
        background.setColor(style.backgroundArgb());
        background.setCornerRadius(small ? dp(64) : dp(style.cornerDp));
        card.setBackground(background);
        card.setElevation(dp(style.elevationDp));
        card.setTranslationZ(dp(10000)); // over the launch curtain and the overlays
        int side = dp(small ? 8 : style.paddingHDp);
        int edge = dp(small ? 8 : style.paddingVDp);
        card.setPadding(side, edge, side, edge);
        words.setVisibility(small ? View.GONE : View.VISIBLE);
    }

    private void shrink() {
        card.setPivotX(card.getWidth());
        card.setPivotY(0);
        card.animate().scaleX(.6f).scaleY(.6f).alpha(0f).setDuration(OUT_MS)
                .setInterpolator(new AccelerateInterpolator()).withEndAction(() -> {
                    if (!shown) {
                        return;
                    }
                    small = true;
                    dress();
                    card.setPivotX(dp(18));
                    card.setPivotY(dp(18));
                    card.setScaleX(1.4f);
                    card.setScaleY(1.4f);
                    card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(OUT_MS)
                            .setInterpolator(new DecelerateInterpolator()).withEndAction(null);
                });
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                root.getResources().getDisplayMetrics()));
    }
}
