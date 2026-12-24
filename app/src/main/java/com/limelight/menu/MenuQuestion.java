package com.limelight.menu;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Rect;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A QUESTION asked in its row's place: the words and two answers side by side. */
final class MenuQuestion extends LinearLayout {
    final TextView stay;
    final TextView go;
    private ValueAnimator motion;
    private boolean folding;

    MenuQuestion(Context context, MenuItem item) {
        super(context);
        setOrientation(VERTICAL);
        int side = MenuLook.dp(this, 12);
        int edge = MenuLook.dp(this, 10);
        setPadding(side, edge, side, edge);
        setBackground(MenuLook.area(context, MenuLook.RED_AREA, 12, 0));
        addView(MenuLook.text(context, item.question, MenuLook.TITLE_SP, MenuLook.TEXT));
        LayoutParams under = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        under.topMargin = MenuLook.dp(this, 2);
        addView(MenuLook.text(context, item.warning, MenuLook.VALUE_SP, MenuLook.TEXT_2), under);
        LinearLayout answers = new LinearLayout(context);
        stay = answer(answers, item.stay);
        go = answer(answers, item.go);
        ((LayoutParams) go.getLayoutParams()).setMarginStart(MenuLook.dp(this, 6));
        LayoutParams below = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        below.topMargin = MenuLook.dp(this, 10);
        addView(answers, below);
    }

    private TextView answer(LinearLayout answers, String words) {
        TextView view = MenuLook.text(getContext(), words, MenuLook.VALUE_SP, MenuLook.TEXT);
        view.setGravity(Gravity.CENTER);
        answers.addView(view, new LayoutParams(0, MenuLook.dp(this, 40), 1));
        return view;
    }

    void update(boolean onGo) {
        stay.setBackground(onGo ? MenuLook.area(getContext(), MenuLook.BUTTON, 14, 0)
                : MenuLook.focused(getContext(), 14));
        go.setBackground(onGo ? MenuLook.area(getContext(), MenuLook.RED, 14, 0xFFFFFFFF)
                : MenuLook.area(getContext(), MenuLook.RED_BUTTON, 14, 0));
    }

    /** Unfolds from two fifths of its height, or folds back to them, then {@code end}. */
    void fold(boolean open, Runnable end) {
        stop();
        folding = !open;
        ValueAnimator animator = open ? ValueAnimator.ofFloat(.4f, 1f) : ValueAnimator.ofFloat(1f, .4f);
        animator.setDuration(open ? MenuLook.PAGE_IN_MS : MenuLook.PAGE_OUT_MS);
        animator.setInterpolator(open ? MenuLook.ENTER : MenuLook.LEAVE);
        animator.addUpdateListener(a -> show((float) a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                show(1f);
                if (!cancelled) {
                    folding = false;
                }
                if (!cancelled && end != null) {
                    end.run();
                }
            }
        });
        motion = animator;
        animator.start();
    }

    /** On its way out: the question is over already. */
    boolean folding() {
        return folding;
    }

    void stop() {
        if (motion != null) {
            motion.cancel();
            motion = null;
        }
    }

    private void show(float part) {
        setAlpha(part);
        setClipBounds(part >= 1f ? null : new Rect(0, 0, getWidth(), Math.round(getHeight() * part)));
    }
}
