package com.limelight.preferences;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.preference.Preference;

import com.limelight.R;
import com.limelight.look.Look;
import com.limelight.look.Looks;
import com.limelight.menu.MenuLook;
import com.limelight.menu.MenuSwitch;

/**
 * A setting's row in the two panes: title, explanation, value. The explanation takes one line and opens in full while
 * the row has the focus; after a touch, Explanations says which stay open.
 */
public final class SettingsRow extends LinearLayout {
    private static final float DISABLED = .45f;

    private final LinearLayout words;
    private final TextView title;
    private final TextView explanation;
    private final TextView field;
    private final TextView value;
    private final MenuSwitch toggle;
    private Look look = Looks.now();
    private Preference shown;
    private Explanations explanations;
    private SettingValue current;
    private boolean available = true;

    public SettingsRow(Context context, AttributeSet attrs) {
        super(context, attrs);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(MenuLook.dp(this, 52));
        int side = MenuLook.dp(this, 12);
        int edge = MenuLook.dp(this, 6);
        setPadding(side, edge, side, edge);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setDefaultFocusHighlightEnabled(false);
        }

        words = new LinearLayout(context);
        words.setOrientation(VERTICAL);
        title = MenuLook.text(context, "", look.titleSp, look.text);
        title.setId(android.R.id.title);
        words.addView(title);
        explanation = MenuLook.text(context, "", MenuLook.NOTE_SP, look.text2);
        explanation.setId(android.R.id.summary);
        explanation.setEllipsize(TextUtils.TruncateAt.END);
        LayoutParams under = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        under.topMargin = MenuLook.dp(this, 3);
        words.addView(explanation, under);
        addView(words, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));

        field = MenuLook.text(context, "", MenuLook.VALUE_SP, look.text);
        field.setGravity(Gravity.CENTER_VERTICAL);
        oneLine(field);
        field.setPadding(MenuLook.dp(this, 14), 0, MenuLook.dp(this, 12), 0);
        field.setCompoundDrawablePadding(MenuLook.dp(this, 8));
        field.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_settings_choice, 0);
        atEnd(field, MenuLook.dp(this, 40));
        value = MenuLook.text(context, "", MenuLook.VALUE_SP, look.text2);
        oneLine(value);
        atEnd(value, LayoutParams.WRAP_CONTENT);
        toggle = new MenuSwitch(context, look);
        atEnd(toggle, LayoutParams.WRAP_CONTENT);
        // A preference's own widget: the microphone's level
        LinearLayout widget = new LinearLayout(context);
        widget.setId(android.R.id.widget_frame);
        atEnd(widget, LayoutParams.WRAP_CONTENT);
        paint(look);
    }

    private void paint(Look to) {
        look = to;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            StateListDrawable touch = new StateListDrawable();
            touch.addState(new int[]{android.R.attr.state_pressed},
                    MenuLook.area(getContext(), look.chip, look.focusCorner, 0));
            touch.setExitFadeDuration(look.motion ? MenuLook.SWITCH_MS : 0);
            setForeground(touch);
        }
        title.setTextColor(look.text);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, look.titleSp);
        explanation.setTextColor(look.text2);
        field.setTextColor(look.text);
        field.setBackground(MenuLook.area(getContext(), look.field, look.fieldCorner, 0));
        field.getCompoundDrawablesRelative()[2].mutate().setTint(look.text2);
        value.setTextColor(look.text2);
        toggle.paint(look);
    }

    private static void oneLine(TextView view) {
        view.setSingleLine();
        view.setEllipsize(TextUtils.TruncateAt.END);
    }

    private void atEnd(View view, int height) {
        LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT, height);
        params.setMarginStart(MenuLook.dp(this, 16));
        view.setVisibility(GONE);
        addView(view, params);
    }

    /** {@code preference}: whose row this is now, so that only a change of the same setting stands out. */
    void show(Preference preference, Explanations open, SettingValue setting, boolean enabled) {
        explanations = open;
        if (look != Looks.now()) {
            paint(Looks.now());
        }
        // Each bind: the holder has just put back the title colour its row was made with
        title.setTextColor(look.text);
        boolean same = preference == shown;
        boolean flipped = same && current != null && current.on != setting.on;
        // The same setting going dim or lit fades there
        float from = same && available != enabled ? enabled ? DISABLED : 1f : -1f;
        shown = preference;
        current = setting;
        available = enabled;
        explanation.setText(setting.explanation);
        explanation.setVisibility(setting.explanation == null ? GONE : VISIBLE);
        field.setVisibility(setting.kind == SettingValue.Kind.CHOICE ? VISIBLE : GONE);
        field.setText(setting.text);
        boolean opens = setting.kind == SettingValue.Kind.OPENS;
        value.setVisibility(opens || setting.kind == SettingValue.Kind.TEXT ? VISIBLE : GONE);
        value.setText(opens ? "›" : setting.text);
        value.setCompoundDrawablePadding(MenuLook.dp(this, 8));
        value.setCompoundDrawablesRelativeWithIntrinsicBounds(
                setting.colour == 0 ? null : MenuLook.dot(getContext(), setting.colour), null, null, null);
        toggle.setVisibility(setting.kind == SettingValue.Kind.SWITCH ? VISIBLE : GONE);
        toggle.set(setting.on);
        if (flipped) {
            MenuLook.blink(toggle, .5f, MenuLook.SWITCH_MS);
        }
        for (int i = 0; i < getChildCount(); i++) {
            if (getChildAt(i) != toggle || !flipped) {
                View child = getChildAt(i);
                child.animate().cancel();
                child.setAlpha(from >= 0 ? from : enabled ? 1f : DISABLED);
                if (from >= 0) {
                    child.animate().alpha(enabled ? 1f : DISABLED).setDuration(look.motion ? MenuLook.SWITCH_MS : 0)
                            .setInterpolator(MenuLook.EASE_OUT);
                }
            }
        }
        refresh();
    }

    /** One line or the whole explanation, and the focus' frame. */
    void refresh() {
        boolean open = explanations != null
                && explanations.open(shown.getKey(), isFocused(), isFocusable(), isInTouchMode());
        int lines = open ? Integer.MAX_VALUE : 1;
        if (explanation.getMaxLines() != lines) {
            explanation.setMaxLines(lines);
        }
        GradientDrawable frame = isFocused() ? MenuLook.focused(getContext(), look, look.focusCorner) : null;
        setBackground(frame);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        // Room for the words on a narrow screen
        int width = MeasureSpec.getSize(widthSpec);
        int most = Math.min(MenuLook.dp(this, 220), width * 2 / 5);
        field.setMaxWidth(most);
        field.setMinWidth(Math.min(MenuLook.dp(this, 140), most));
        value.setMaxWidth(most);
        super.onMeasure(widthSpec, heightSpec);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        refresh();
    }

    @Override
    protected void onFocusChanged(boolean gained, int direction, Rect previous) {
        super.onFocusChanged(gained, direction, previous);
        refresh();
        animate().cancel();
        setAlpha(1f);
        if (gained) {
            MenuLook.blink(this, .45f, MenuLook.FOCUS_MS);
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setEnabled(available);
        if (current != null && current.kind == SettingValue.Kind.SWITCH) {
            info.setClassName("android.widget.Switch");
            info.setCheckable(true);
            info.setChecked(current.on);
        }
    }
}
