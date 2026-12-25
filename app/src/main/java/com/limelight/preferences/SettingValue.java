package com.limelight.preferences;

import android.text.TextUtils;

import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.TwoStatePreference;

import com.limelight.R;

/** What a settings row shows at its end, and the explanation under its title. */
final class SettingValue {
    enum Kind {
        SWITCH,
        /** Its choice in a field. */
        CHOICE,
        TEXT,
        /** The row opens something. */
        OPENS,
        NONE
    }

    final Kind kind;
    final boolean on;
    final String text;
    /** Null: none. */
    final CharSequence explanation;
    /** Drawn before the text; 0: none. */
    final int colour;

    private SettingValue(Kind kind, boolean on, String text, CharSequence explanation) {
        this(kind, on, text, explanation, 0);
    }

    SettingValue(Kind kind, boolean on, String text, CharSequence explanation, int colour) {
        this.kind = kind;
        this.on = on;
        this.text = text;
        this.colour = colour;
        this.explanation = TextUtils.isEmpty(explanation) ? null : explanation;
    }

    static SettingValue of(Preference preference) {
        SettingValue look = LookSetting.value(preference);
        if (look != null) {
            return look;
        }
        CharSequence summary = preference.getSummary();
        if (preference instanceof TwoStatePreference) {
            return new SettingValue(Kind.SWITCH, ((TwoStatePreference) preference).isChecked(), null, summary);
        }
        if (preference instanceof ListPreference) {
            CharSequence entry = ((ListPreference) preference).getEntry();
            return text(Kind.CHOICE, entry == null ? "" : entry.toString(), summary);
        }
        if (preference instanceof SeekBarPreference) {
            return text(Kind.TEXT, ((SeekBarPreference) preference).valueText(), summary);
        }
        if (preference instanceof EditTextPreference) {
            String text = ((EditTextPreference) preference).getText();
            text = text == null ? "" : text.trim();
            if (isPort(preference.getKey())) {
                // The default is in the dialog
                return text(Kind.TEXT, text.isEmpty()
                        ? preference.getContext().getString(R.string.settings_port_from_host) : text, null);
            }
            return text(Kind.TEXT, text, summary);
        }
        return new SettingValue(preference.isSelectable() ? Kind.OPENS : Kind.NONE, false, null, summary);
    }

    // A summary that only repeats the value isn't an explanation
    private static SettingValue text(Kind kind, String value, CharSequence summary) {
        return new SettingValue(kind, false, value, summary != null && value.contentEquals(summary) ? null : summary);
    }

    private static boolean isPort(String key) {
        return key != null && key.startsWith("port_");
    }

    /** A slider's number with its unit: "50 Mbps", "7 %", "+24 dB". */
    static String number(int value, int divisor, String unit, boolean signed) {
        String number;
        if (divisor <= 1 || value % divisor == 0) {
            number = String.valueOf(value / Math.max(1, divisor));
        } else {
            number = String.format(java.util.Locale.ROOT, "%.1f", value / (float) divisor);
        }
        return (signed && value > 0 ? "+" : "") + number + (unit == null || unit.isEmpty() ? "" : " " + unit);
    }
}
