package com.limelight.look;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.Button;
import android.widget.CheckedTextView;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.limelight.menu.MenuLook;

/**
 * Android's own dialogs in Athena's look: background, corners, text, the frame of what has the focus. They stay as
 * they are while nothing is followed or changed. Words, buttons and their order are never touched.
 */
public final class DialogLook {
    private static final int INSET = 16; // as Android's dialog backgrounds: the shadow's room

    private DialogLook() {}

    /** Right after its show(): it isn't drawn yet. */
    public static void paint(Dialog dialog) {
        Look look = Looks.now();
        if (dialog == null || dialog.getWindow() == null || !look.styled) {
            return;
        }
        Context context = dialog.getContext();
        dialog.getWindow().setBackgroundDrawable(new InsetDrawable(
                MenuLook.area(context, look.surface, look.dialogCorner, 0), MenuLook.dp(context, INSET)));
        paint(dialog.getWindow().getDecorView(), look);
    }

    private static void paint(View view, Look look) {
        ColorStateList accent = ColorStateList.valueOf(look.accent);
        if (view instanceof AbsListView) {
            list((AbsListView) view, look);
        } else if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                paint(((ViewGroup) view).getChildAt(i), look);
            }
        } else if (view instanceof SeekBar) {
            SeekBar bar = (SeekBar) view;
            bar.setProgressTintList(accent);
            bar.setThumbTintList(accent);
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF000000 | look.text2));
        } else if (view instanceof ProgressBar) {
            ((ProgressBar) view).setIndeterminateTintList(accent);
        } else if (view instanceof CompoundButton) {
            ((CompoundButton) view).setTextColor(look.text);
            ((CompoundButton) view).setButtonTintList(accent);
        } else if (view instanceof Button) {
            button((Button) view, look);
        } else if (view instanceof TextView) {
            ((TextView) view).setTextColor(look.text);
            ((TextView) view).setLinkTextColor(look.accent);
            if (view instanceof EditText) {
                ((EditText) view).setHintTextColor(look.text2);
                view.setBackgroundTintList(accent);
            }
        }
    }

    private static void button(Button button, Look look) {
        button.setAllCaps(false);
        button.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{look.text2, look.accent}));
        button.setBackgroundTintList(null);
        int[] padding = {button.getPaddingLeft(), button.getPaddingTop(), button.getPaddingRight(),
                button.getPaddingBottom()};
        button.setBackground(states(button.getContext(), look, look.buttonCorner));
        button.setPadding(padding[0], padding[1], padding[2], padding[3]);
        quietFocus(button);
    }

    private static void list(AbsListView list, Look look) {
        list.setSelector(states(list.getContext(), look, look.focusCorner));
        list.setDrawSelectorOnTop(false);
        list.setCacheColorHint(0);
        if (list instanceof ListView) {
            ((ListView) list).setDivider(null);
        }
        int side = MenuLook.dp(list, 10);
        list.setPadding(side, list.getPaddingTop(), side, list.getPaddingBottom());
        list.setScrollBarStyle(View.SCROLLBARS_OUTSIDE_OVERLAY);
        quietFocus(list);
        // The adapter makes the rows as they come into view
        list.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override
            public void onChildViewAdded(View parent, View row) {
                row(row, look);
            }

            @Override
            public void onChildViewRemoved(View parent, View row) {}
        });
        for (int i = 0; i < list.getChildCount(); i++) {
            row(list.getChildAt(i), look);
        }
    }

    private static void row(View view, Look look) {
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                row(((ViewGroup) view).getChildAt(i), look);
            }
        } else if (view instanceof TextView) {
            TextView text = (TextView) view;
            text.setTextColor(look.text);
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, look.titleSp);
            ColorStateList marks = new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                    new int[]{look.accent, look.text2});
            if (text instanceof CheckedTextView) {
                ((CheckedTextView) text).setCheckMarkTintList(marks);
            }
            // The radio or check mark, which some rows have as a picture beside the words
            for (Drawable mark : text.getCompoundDrawables()) {
                if (mark != null) {
                    mark.mutate().setTintList(marks);
                }
            }
        }
    }

    // Focus and a press; a list's selector only shows with one of the two
    private static Drawable states(Context context, Look look, float corner) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, MenuLook.area(context, look.chip, corner, 0));
        states.addState(new int[]{android.R.attr.state_focused}, MenuLook.focused(context, look, corner));
        states.addState(new int[0], new ColorDrawable(0));
        return states;
    }

    private static void quietFocus(View view) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            view.setDefaultFocusHighlightEnabled(false);
        }
    }

    /** The dialogs of the settings' own rows (lists, text fields), which the preference library shows. */
    static final class OfFragments extends FragmentManager.FragmentLifecycleCallbacks {
        @Override
        public void onFragmentStarted(@NonNull FragmentManager manager, @NonNull Fragment fragment) {
            if (fragment instanceof DialogFragment) {
                paint(((DialogFragment) fragment).getDialog());
            }
        }
    }
}
