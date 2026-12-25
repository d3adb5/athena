package com.limelight.preferences;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceScreen;

import com.limelight.R;

import java.util.ArrayList;
import java.util.List;

/** The settings' categories as the two panes list them, and the way from one to the next. */
final class SettingsCategories {
    private SettingsCategories() {}

    static List<PreferenceCategory> of(PreferenceScreen screen) {
        List<PreferenceCategory> categories = new ArrayList<>();
        for (int i = 0; i < screen.getPreferenceCount(); i++) {
            Preference preference = screen.getPreference(i);
            if (preference instanceof PreferenceCategory && preference.isVisible()) {
                categories.add((PreferenceCategory) preference);
            }
        }
        return categories;
    }

    /** {@code by} steps on from {@code index}, around the ends. */
    static int step(int index, int by, int count) {
        return Math.floorMod(index + by, count);
    }

    /** The category that holds {@code key}, or -1. */
    static int holding(List<PreferenceCategory> categories, String key) {
        for (int i = 0; i < categories.size(); i++) {
            if (key != null && categories.get(i).findPreference(key) != null) {
                return i;
            }
        }
        return -1;
    }

    /** Titles count, a paragraph without one (the host ports' introduction) doesn't. */
    static int count(PreferenceGroup category) {
        int count = 0;
        for (int i = 0; i < category.getPreferenceCount(); i++) {
            Preference preference = category.getPreference(i);
            if (preference.isVisible() && preference.getTitle() != null) {
                count++;
            }
        }
        return count;
    }

    // Some categories have no key: their first preference tells them apart
    static int icon(PreferenceCategory category) {
        String key = category.getKey() != null ? category.getKey()
                : category.getPreferenceCount() > 0 ? String.valueOf(category.getPreference(0).getKey()) : "";
        switch (key) {
            case "category_video_settings":
                return R.drawable.ic_settings_video;
            case "list_audio_config":
                return R.drawable.ic_settings_audio;
            case "category_gamepad_settings":
                return R.drawable.ic_stream_menu_pad;
            case "category_input_settings":
            case "category_virtual_trackpad_settings":
                return R.drawable.ic_stream_menu_touch;
            case "checkbox_enable_sops":
                return R.drawable.ic_computer;
            case "checkbox_smart_clipboard_sync":
                return R.drawable.ic_settings;
            case "category_look":
                return R.drawable.ic_settings_look;
            case "category_special_key_layout":
                return R.drawable.ic_stream_menu_keyboard;
            case "category_host_ports":
                return R.drawable.ic_stream_menu_command;
            case "category_settings_misc":
                return R.drawable.ic_stream_menu_more;
            default:
                return R.drawable.ic_settings_interface;
        }
    }
}
