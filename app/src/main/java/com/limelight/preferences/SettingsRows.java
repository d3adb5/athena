package com.limelight.preferences;

import android.annotation.SuppressLint;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceGroupAdapter;
import androidx.preference.PreferenceViewHolder;
import androidx.preference.TwoStatePreference;

import com.limelight.R;

/** One category's settings as the rows of its page. The category is the adapter's root, so its heading isn't a row. */
@SuppressLint("RestrictedApi") // Public, but the library's own
final class SettingsRows extends PreferenceGroupAdapter {
    private final Explanations explanations;

    SettingsRows(PreferenceGroup category, Explanations explanations) {
        super(prepared(category));
        this.explanations = explanations;
    }

    // Before the superclass sorts the rows into view types by their layouts
    private static PreferenceGroup prepared(PreferenceGroup category) {
        category.setInitialExpandedChildrenCount(Integer.MAX_VALUE); // a page has room for all of it
        for (int i = 0; i < category.getPreferenceCount(); i++) {
            Preference preference = category.getPreference(i);
            preference.setLayoutResource(R.layout.settings_row);
            if (preference instanceof TwoStatePreference) {
                preference.setWidgetLayoutResource(0); // the row draws the switch
            }
        }
        return category;
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder, int position) {
        super.onBindViewHolder(holder, position);
        Preference preference = getItem(position);
        if (preference == null || !(holder.itemView instanceof SettingsRow)) {
            return;
        }
        // A dimmed row takes the focus too, or its explanation could not be read; A does nothing on it
        enable(holder.itemView);
        ((SettingsRow) holder.itemView).show(preference, explanations, SettingValue.of(preference),
                preference.isEnabled());
    }

    private static void enable(View row) {
        row.setEnabled(true);
        row.setFocusableInTouchMode(false);
    }

    /** A value saved from elsewhere. */
    void changed(String key) {
        int position = getPreferenceAdapterPosition(key);
        if (position >= 0) {
            notifyItemChanged(position, key);
        }
    }

    /** The next row {@code by} away that can take the focus, or -1. */
    int focusable(int from, int by) {
        for (int i = from + by; i >= 0 && i < getItemCount(); i += by) {
            Preference preference = getItem(i);
            if (preference != null && preference.isSelectable()) {
                return i;
            }
        }
        return -1;
    }
}
