package com.limelight.ui;

import android.content.Context;
import android.os.Build;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.limelight.menu.MenuLook;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The line at a screen's bottom that names its buttons. A tap on a hint does what the button does. */
public final class HintLine extends LinearLayout {
    private static final int HEIGHT = 30;

    /** A button's letter (or name, "Start"), what it does here, and that itself. */
    public static final class Hint {
        final String button;
        final int label;
        final Runnable run;

        public Hint(String button, int label, Runnable run) {
            this.button = button;
            this.label = label;
            this.run = run;
        }

        private boolean sameAs(Hint other) {
            return button.equals(other.button) && label == other.label;
        }
    }

    private List<Hint> shown = new ArrayList<>();
    private int inset;

    public HintLine(Context context) {
        this(context, null);
    }

    public HintLine(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setBackgroundColor(MenuLook.BACKGROUND);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Above a navigation bar with buttons, as the lists were
            setOnApplyWindowInsetsListener((view, insets) -> {
                int bottom = insets.getTappableElementInsets().bottom;
                if (bottom != inset) {
                    inset = bottom;
                    setPadding(getPaddingLeft(), getPaddingTop(), getPaddingRight(), bottom);
                }
                return insets;
            });
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(MenuLook.dp(this, HEIGHT) + getPaddingBottom(),
                MeasureSpec.EXACTLY));
    }

    public void show(Hint... hints) {
        if (hints.length == shown.size()) {
            boolean same = true;
            for (int i = 0; i < hints.length; i++) {
                same &= hints[i].sameAs(shown.get(i));
            }
            if (same) {
                return;
            }
        }
        shown = new ArrayList<>(Arrays.asList(hints));
        removeAllViews();
        for (Hint hint : hints) {
            addView(view(hint), new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        }
    }

    private View view(Hint hint) {
        Context context = getContext();
        LinearLayout view = new LinearLayout(context);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(0, 0, MenuLook.dp(this, 16), 0);
        view.addView(glyph(context, hint.button));
        TextView label = MenuLook.text(context, context.getString(hint.label), MenuLook.NOTE_SP, MenuLook.TEXT_2);
        label.setSingleLine();
        LayoutParams after = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        after.setMarginStart(MenuLook.dp(this, 4));
        view.addView(label, after);
        view.setContentDescription(label.getText());
        view.setOnClickListener(v -> hint.run.run());
        // The buttons are the pad's way to these
        view.setFocusable(false);
        return view;
    }

    /** A button drawn: a letter in a circle, a longer name (or a shoulder) in a rounded square. */
    public static TextView glyph(Context context, String button) {
        TextView glyph = MenuLook.text(context, button, 11, MenuLook.BACKGROUND);
        glyph.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11); // it has to stay inside
        glyph.getPaint().setFakeBoldText(true);
        glyph.setGravity(Gravity.CENTER);
        glyph.setMinWidth(MenuLook.dp(context, 16));
        glyph.setHeight(MenuLook.dp(context, 16));
        glyph.setPadding(MenuLook.dp(context, 3), 0, MenuLook.dp(context, 3), 0);
        boolean round = button.length() == 1 && !"L".equals(button) && !"R".equals(button);
        glyph.setBackground(MenuLook.area(context, MenuLook.TEXT_2, round ? 8 : 4, 0));
        return glyph;
    }
}
