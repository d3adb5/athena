package com.limelight.preferences;

import android.text.InputType;
import android.widget.Toast;

import androidx.preference.EditTextPreference;
import androidx.preference.PreferenceFragmentCompat;

import com.limelight.R;

/** Settings > Host ports: numeric fields that name their automatic port, refusing what isn't a port. */
final class HostPortsSetting {
    private HostPortsSetting() {}

    static void setUp(PreferenceFragmentCompat fragment) {
        String[] keys = {HostPorts.HTTP, HostPorts.HTTPS, HostPorts.HESTIA_API, HostPorts.RTSP, HostPorts.VIDEO,
                HostPorts.CONTROL, HostPorts.AUDIO, HostPorts.MIC};
        int[] defaults = {47989, 47984, 0, 48010, 47998, 47999, 48000, 47996};
        for (int i = 0; i < keys.length; i++) {
            EditTextPreference pref = fragment.findPreference(keys[i]);
            if (pref == null) {
                continue;
            }
            final int fallback = defaults[i];
            final boolean hestia = keys[i].equals(HostPorts.HESTIA_API);
            pref.setOnBindEditTextListener(edit -> edit.setInputType(InputType.TYPE_CLASS_NUMBER));
            pref.setSummaryProvider(p -> {
                String text = ((EditTextPreference) p).getText();
                if (text == null || text.trim().isEmpty()) {
                    return hestia ? fragment.getString(R.string.host_port_auto_hestia)
                            : fragment.getString(R.string.host_port_auto, fallback);
                }
                return text.trim();
            });
            pref.setOnPreferenceChangeListener((p, value) -> {
                if (HostPorts.parse((String) value) < 0) {
                    Toast.makeText(fragment.getContext(), R.string.host_port_invalid, Toast.LENGTH_LONG).show();
                    return false;
                }
                return true;
            });
        }
        EditTextPreference wol = fragment.findPreference(HostPorts.WOL);
        if (wol != null) {
            wol.setSummaryProvider(p -> ((EditTextPreference) p).getText());
            wol.setOnPreferenceChangeListener((p, value) -> {
                if (HostPorts.parseList((String) value) == null) {
                    Toast.makeText(fragment.getContext(), R.string.host_ports_invalid, Toast.LENGTH_LONG).show();
                    return false;
                }
                return true;
            });
        }
    }
}
