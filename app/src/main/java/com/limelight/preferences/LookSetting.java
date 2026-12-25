package com.limelight.preferences;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceManager;

import com.limelight.R;
import com.limelight.look.ColourMixer;
import com.limelight.look.Look;
import com.limelight.look.LookPreview;
import com.limelight.look.LookRow;
import com.limelight.look.Looks;
import com.limelight.menu.MenuItem;
import com.limelight.menu.MenuLook;
import com.limelight.menu.MenuPage;
import com.limelight.menu.StreamMenu;

import local.retroid.client.PanelLookClient;

/**
 * Settings > Look: the switch that follows Retroid Tools, Athena's own look under it. While following, the rows the
 * Quick Panel decides are dimmed and show its values; what was set comes back with the switch off.
 */
final class LookSetting {
    private static final String CATEGORY = "category_look";
    private static final String PREVIEW = "look_preview";
    private static final String RESET = "look_reset";

    private LookSetting() {}

    static void setUp(StreamSettings.SettingsFragment fragment) {
        PreferenceCategory category = fragment.findPreference(CATEGORY);
        if (category == null) {
            return;
        }
        if (SettingsPanes.of(fragment.getActivity()) == null) {
            // One look for all of Athena, not one per profile
            fragment.getPreferenceScreen().removePreference(category);
            return;
        }
        for (LookRow row : new LookRow[]{LookRow.BACKGROUND, LookRow.TEXT, LookRow.TEXT_2, LookRow.ACCENT}) {
            onClick(fragment, row.key, () -> pick(fragment, row));
        }
        onClick(fragment, PREVIEW, () -> untilStopped(fragment.requireActivity(),
                LookPreview.show(fragment.requireActivity())));
        onClick(fragment, RESET, () -> reset(fragment.requireContext()));
        update(fragment);
    }

    private static void onClick(StreamSettings.SettingsFragment fragment, String key, Runnable run) {
        Preference preference = fragment.findPreference(key);
        if (preference != null) {
            preference.setOnPreferenceClickListener(clicked -> {
                run.run();
                return true;
            });
        }
    }

    /** Which rows can be changed now. {@code fragment} null: not there yet. */
    static void update(StreamSettings.SettingsFragment fragment) {
        Preference follow = fragment == null ? null : fragment.findPreference(Looks.FOLLOW);
        if (follow == null) {
            return;
        }
        follow.setEnabled(Looks.peer() == PanelLookClient.Peer.READY);
        for (LookRow row : LookRow.values()) {
            Preference preference = fragment.findPreference(row.key);
            if (preference != null) {
                preference.setEnabled(!Looks.now().fromPanel(row));
            }
        }
    }

    /** What the row of {@code preference} shows, or null: it isn't one of these, or shows what any setting would. */
    static SettingValue value(Preference preference) {
        Context context = preference.getContext();
        if (Looks.FOLLOW.equals(preference.getKey())) {
            PanelLookClient.Peer peer = Looks.peer();
            boolean ready = peer == PanelLookClient.Peer.READY;
            return new SettingValue(SettingValue.Kind.SWITCH,
                    ready && preference.getSharedPreferences() != null
                            && preference.getSharedPreferences().getBoolean(Looks.FOLLOW, false), null,
                    ready ? preference.getSummary() : context.getText(peer == PanelLookClient.Peer.ABSENT
                            ? R.string.look_follow_absent : R.string.look_follow_older), 0);
        }
        LookRow row = LookRow.of(preference.getKey());
        if (row == null) {
            return null;
        }
        Look look = Looks.now();
        int value = look.value(row);
        CharSequence words = look.fromPanel(row) ? context.getText(R.string.look_from_panel) : preference.getSummary();
        if (row == LookRow.MOTION) {
            return new SettingValue(SettingValue.Kind.SWITCH, value == 1, null, words, 0);
        }
        if (preference instanceof SeekBarPreference) {
            return new SettingValue(SettingValue.Kind.TEXT, false, ((SeekBarPreference) preference).text(value),
                    words, 0);
        }
        return new SettingValue(SettingValue.Kind.TEXT, false, name(context, row, value), words, value);
    }

    private static int coloursOf(LookRow row) {
        switch (row) {
            case BACKGROUND:
                return R.array.look_background_colours;
            case TEXT:
                return R.array.look_text_colours;
            case TEXT_2:
                return R.array.look_text_2_colours;
            default:
                return R.array.look_accent_colours;
        }
    }

    private static int namesOf(LookRow row) {
        switch (row) {
            case BACKGROUND:
                return R.array.look_background_names;
            case TEXT:
                return R.array.look_text_names;
            case TEXT_2:
                return R.array.look_text_2_names;
            default:
                return R.array.look_accent_names;
        }
    }

    private static int[] colours(Context context, int array) {
        TypedArray typed = context.getResources().obtainTypedArray(array);
        int[] colours = new int[typed.length()];
        for (int i = 0; i < colours.length; i++) {
            colours[i] = typed.getColor(i, 0);
        }
        typed.recycle();
        return colours;
    }

    private static String name(Context context, LookRow row, int colour) {
        int[] colours = colours(context, coloursOf(row));
        for (int i = 0; i < colours.length; i++) {
            if (colours[i] == colour) {
                return context.getResources().getStringArray(namesOf(row))[i];
            }
        }
        return LookRow.hex(colour);
    }

    /** The colours on a sheet: each shows as it gets the focus, A keeps it, B leaves the look as it was. */
    private static void pick(StreamSettings.SettingsFragment fragment, LookRow row) {
        FragmentActivity activity = fragment.requireActivity();
        CharSequence title = fragment.findPreference(row.key).getTitle();
        int now = Looks.now().value(row);
        int[] colours = colours(activity, coloursOf(row));
        String[] names = activity.getResources().getStringArray(namesOf(row));
        StreamMenu[] sheet = new StreamMenu[1];
        MenuPage page = new MenuPage(null);
        MenuItem start = null;
        for (int i = 0; i < colours.length; i++) {
            int colour = colours[i];
            MenuItem item = MenuItem.pick(MenuLook.dot(activity, colour), names[i], () -> colour == now,
                    () -> attempt(row, colour, sheet[0]), () -> save(activity, row, colour));
            page.add(item);
            if (colour == now) {
                start = item;
            }
        }
        boolean[] mixes = {false};
        MenuItem mix = MenuItem.pick(rainbow(activity), activity.getString(R.string.look_mix), null,
                () -> attempt(null, 0, sheet[0]), () -> mixes[0] = true);
        page.add(mix);
        sheet[0] = StreamMenu.ofItem(activity, page, title.toString(), activity.getString(R.string.look_pick_note),
                () -> {
                    Looks.attempt(null, 0);
                    if (mixes[0] && !activity.isFinishing()) {
                        ColourMixer.show(activity, row, title, colour -> save(activity, row, colour));
                    }
                }).startOn(start != null ? start : mix);
        sheet[0].show();
        untilStopped(activity, sheet[0]);
    }

    private static void attempt(LookRow row, int colour, StreamMenu sheet) {
        Looks.attempt(row, colour);
        sheet.paint(Looks.now());
    }

    private static Drawable rainbow(Context context) {
        GradientDrawable rainbow = new GradientDrawable();
        rainbow.setShape(GradientDrawable.OVAL);
        rainbow.setGradientType(GradientDrawable.SWEEP_GRADIENT);
        rainbow.setColors(new int[]{0xFFEF9A9A, 0xFFF2B66D, 0xFFA5D6A7, 0xFF80CBC4, 0xFFA8C7FA, 0xFFD0BCFF,
                0xFFEF9A9A});
        return rainbow;
    }

    private static void save(Context context, LookRow row, int colour) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putString(row.key, LookRow.hex(colour)).apply();
    }

    private static void reset(Context context) {
        SharedPreferences.Editor edit = PreferenceManager.getDefaultSharedPreferences(context).edit();
        for (LookRow row : LookRow.values()) {
            edit.remove(row.key);
        }
        edit.apply();
    }

    // A window over an activity that goes would leak
    private static void untilStopped(FragmentActivity activity, StreamMenu menu) {
        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onStop(LifecycleOwner owner) {
                menu.drop();
                owner.getLifecycle().removeObserver(this);
            }
        });
    }
}
