package com.limelight.menu;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.limelight.R;
import com.limelight.look.Look;

/** An entry drawn: a row, or a round switch with its name under it. */
abstract class MenuEntry extends LinearLayout {
    final MenuItem item;
    final Look look;
    private boolean focused;
    private Boolean on;

    private MenuEntry(Context context, MenuItem item, Look look) {
        super(context);
        this.item = item;
        this.look = look;
        setContentDescription(item.note == null ? item.label : item.label + ", " + item.note);
    }

    static MenuEntry row(Context context, MenuItem item, Look look) {
        return new Row(context, item, look);
    }

    static MenuEntry round(Context context, MenuItem item, Look look) {
        return new Round(context, item, look);
    }

    /** Draws the entry as it is now; {@code animate}: what changed since the last time stands out for a moment. */
    void update(boolean focus, boolean animate) {
        if (item.state != null) {
            boolean now = item.state.on();
            if (on == null || on != now) {
                View changed = drawState(now);
                if (animate && on != null) {
                    MenuLook.blink(changed, .5f, MenuLook.SWITCH_MS);
                }
                on = now;
                ViewCompat.setStateDescription(this,
                        getContext().getString(now ? R.string.stream_menu_on : R.string.stream_menu_off));
            }
        }
        if (focus != focused) {
            focused = focus;
            drawFocus(focus);
            if (focus && animate) {
                MenuLook.blink(this, .45f, MenuLook.FOCUS_MS);
            }
        }
        drawValue();
    }

    /** Returns the part that shows the state. */
    abstract View drawState(boolean on);

    abstract void drawFocus(boolean focus);

    void drawValue() {}

    private static final class Row extends MenuEntry {
        private TextView value;
        private MenuSwitch toggle;
        private ImageView tick;

        Row(Context context, MenuItem item, Look look) {
            super(context, item, look);
            boolean red = item.red;
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(MenuLook.dp(this, MenuLook.ROW_HEIGHT));
            setPadding(MenuLook.dp(this, 12), MenuLook.dp(this, 4), MenuLook.dp(this, 12), MenuLook.dp(this, 4));
            if (item.icon != 0) {
                int icon = MenuLook.dp(this, 22);
                addView(MenuLook.icon(context, item.icon, red ? look.redText : look.text2),
                        new LayoutParams(icon, icon));
            }
            if (item.dot != null) {
                View dot = new View(context);
                dot.setBackground(item.dot);
                addView(dot, new LayoutParams(MenuLook.dp(this, 18), MenuLook.dp(this, 18)));
            }
            LinearLayout words = new LinearLayout(context);
            words.setOrientation(VERTICAL);
            words.addView(MenuLook.text(context, item.label, look.titleSp,
                    red ? look.redText : look.text));
            if (item.note != null) {
                words.addView(MenuLook.text(context, item.note, MenuLook.NOTE_SP, look.text2));
            }
            LayoutParams middle = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
            middle.setMarginStart(item.icon != 0 || item.dot != null ? MenuLook.dp(this, 14) : 0);
            addView(words, middle);
            if (item.value != null) {
                value = MenuLook.text(context, "", MenuLook.VALUE_SP, look.text2);
                value.setSingleLine();
                value.setEllipsize(TextUtils.TruncateAt.END);
                value.setMaxWidth(MenuLook.dp(this, 150));
                end(value);
            }
            if (item.kind == MenuItem.Kind.PAGE && item.value == null) {
                end(MenuLook.text(context, "›", 20, look.text2));
            } else if (item.kind == MenuItem.Kind.SWITCH) {
                toggle = new MenuSwitch(context, look);
                end(toggle);
            } else if (item.state != null) {
                tick = MenuLook.icon(context, R.drawable.ic_check, look.accent);
                end(tick);
            }
        }

        private void end(View view) {
            LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            params.setMarginStart(MenuLook.dp(this, 14));
            addView(view, params);
        }

        @Override
        View drawState(boolean on) {
            if (tick != null) {
                tick.setVisibility(on ? VISIBLE : INVISIBLE);
                return tick;
            }
            toggle.set(on);
            return toggle;
        }

        @Override
        void drawFocus(boolean focus) {
            setBackground(focus ? MenuLook.focused(getContext(), look, look.focusCorner) : null);
        }

        @Override
        void drawValue() {
            if (value != null) {
                value.setText(item.value.get());
            }
        }
    }

    private static final class Round extends MenuEntry {
        // The circle is 44 dp; the ring around it, 2 dp thick, starts 3 dp outside
        private static final int CIRCLE = 44;
        private static final int REACH = 5;

        private final ImageView circle;
        private final TextView name;
        private final GradientDrawable fill = new GradientDrawable();
        private final GradientDrawable ring = new GradientDrawable();

        Round(Context context, MenuItem item, Look look) {
            super(context, item, look);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            circle = MenuLook.icon(context, item.icon, look.text);
            int reach = MenuLook.dp(this, REACH);
            fill.setShape(GradientDrawable.OVAL);
            fill.setColor(look.button);
            ring.setShape(GradientDrawable.OVAL);
            LayerDrawable layers = new LayerDrawable(new GradientDrawable[]{fill, ring});
            layers.setLayerInset(0, reach, reach, reach, reach);
            circle.setBackground(layers);
            int inside = MenuLook.dp(this, REACH + (CIRCLE - 22) / 2f);
            circle.setPadding(inside, inside, inside, inside);
            int size = MenuLook.dp(this, CIRCLE) + 2 * reach;
            addView(circle, new LayoutParams(size, size));
            name = MenuLook.text(context, item.label, 12, look.text2);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            LayoutParams under = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            under.topMargin = MenuLook.dp(this, 6 - REACH);
            addView(name, under);
        }

        @Override
        View drawState(boolean on) {
            fill.setColor(on ? look.accent : look.button);
            circle.setImageTintList(android.content.res.ColorStateList.valueOf(
                    on ? look.onAccent : look.text));
            return circle;
        }

        @Override
        void drawFocus(boolean focus) {
            ring.setStroke(MenuLook.dp(this, 2), focus ? look.ring : 0);
            name.setTextColor(focus ? look.text : look.text2);
        }
    }
}
