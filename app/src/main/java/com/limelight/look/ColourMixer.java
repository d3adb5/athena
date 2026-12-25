package com.limelight.look;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.menu.MenuLook;

/** "Mix your own": red, green and blue as three sliders. The look shows the colour meanwhile; OK keeps it. */
public final class ColourMixer {
    public interface Kept {
        void colour(int colour);
    }

    private static final int[] NAMES = {R.string.look_red, R.string.look_green, R.string.look_blue};
    private static final int KEY_STEP = 5;

    private ColourMixer() {}

    public static AlertDialog show(Activity activity, LookRow row, CharSequence title, Kept kept) {
        int[] colour = {Looks.now().value(row)};
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int side = MenuLook.dp(activity, 24);
        content.setPadding(side, MenuLook.dp(activity, 12), side, 0);
        TextView shown = MenuLook.text(activity, "", 16, Looks.now().text);
        shown.setCompoundDrawablePadding(MenuLook.dp(activity, 10));
        content.addView(shown);
        SeekBar[] bars = new SeekBar[NAMES.length];
        AlertDialog[] dialog = new AlertDialog[1];
        Runnable show = () -> {
            shown.setText(LookRow.hex(colour[0]));
            shown.setCompoundDrawablesRelativeWithIntrinsicBounds(MenuLook.dot(activity, colour[0]), null, null, null);
            Looks.attempt(row, colour[0]);
            DialogLook.paint(dialog[0]);
        };
        for (int i = 0; i < NAMES.length; i++) {
            int shift = 16 - 8 * i;
            bars[i] = new SeekBar(activity);
            bars[i].setMax(255);
            bars[i].setKeyProgressIncrement(KEY_STEP);
            bars[i].setProgress(colour[0] >> shift & 0xFF);
            bars[i].setContentDescription(activity.getText(NAMES[i]));
            bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar bar, int value, boolean byUser) {
                    colour[0] = colour[0] & ~(0xFF << shift) | value << shift;
                    show.run();
                }

                @Override
                public void onStartTrackingTouch(SeekBar bar) {}

                @Override
                public void onStopTrackingTouch(SeekBar bar) {}
            });
            content.addView(line(activity, NAMES[i], bars[i]));
        }
        dialog[0] = new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(content)
                .setPositiveButton(android.R.string.ok, (d, which) -> kept.colour(colour[0]))
                .setNegativeButton(R.string.cancel, null)
                .setOnDismissListener(d -> Looks.attempt(null, 0))
                .show();
        show.run();
        bars[0].requestFocus();
        return dialog[0];
    }

    private static View line(Activity activity, int name, SeekBar bar) {
        LinearLayout line = new LinearLayout(activity);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(MenuLook.text(activity, activity.getText(name), MenuLook.VALUE_SP, Looks.now().text),
                new LinearLayout.LayoutParams(MenuLook.dp(activity, 56), ViewGroup.LayoutParams.WRAP_CONTENT));
        line.addView(bar, new LinearLayout.LayoutParams(0, MenuLook.dp(activity, 40), 1));
        return line;
    }
}
