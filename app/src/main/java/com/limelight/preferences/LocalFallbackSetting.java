package com.limelight.preferences;

import android.Manifest;
import android.content.Context;

import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.MultiSelectListPreference;
import androidx.preference.PreferenceFragmentCompat;

import com.limelight.R;
import com.limelight.fallback.LocalEmulator;
import com.limelight.fallback.LocalFallbackHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Settings > Play locally when away from home: the emulator, the games and the home Wi-Fi. Only installed emulators
 * are offered; with none the setting says how to set it up and does nothing.
 */
final class LocalFallbackSetting {
    private static final int LOCATION_REQUEST_CODE = 1005;

    private final PreferenceFragmentCompat fragment;
    private EditTextPreference homeWifiPref;

    LocalFallbackSetting(PreferenceFragmentCompat fragment) {
        this.fragment = fragment;
    }

    void setUp() {
        ListPreference emulator = fragment.findPreference(LocalFallbackHelper.PREF_EMULATOR);
        MultiSelectListPreference games = fragment.findPreference(LocalFallbackHelper.PREF_GAMES);
        if (emulator == null || games == null) {
            return;
        }
        List<LocalEmulator> installed = LocalFallbackHelper.installed(fragment.requireContext());
        List<String> labels = new ArrayList<>(), keys = new ArrayList<>();
        labels.add(fragment.getString(R.string.local_fallback_off));
        keys.add(LocalEmulator.OFF);
        for (LocalEmulator e : installed) {
            labels.add(e.label);
            keys.add(e.key);
        }
        emulator.setEntries(labels.toArray(new CharSequence[0]));
        emulator.setEntryValues(keys.toArray(new CharSequence[0]));
        if (!keys.contains(emulator.getValue())) {
            emulator.setValue(LocalEmulator.OFF);
        }
        emulator.setEnabled(!installed.isEmpty());
        emulator.setSummaryProvider(p -> {
            if (installed.isEmpty()) {
                return fragment.getString(R.string.summary_local_fallback_none);
            }
            LocalEmulator e = LocalEmulator.fromKey(((ListPreference) p).getValue());
            return e == null ? fragment.getString(R.string.summary_local_fallback_off)
                    : fragment.getString(R.string.summary_local_fallback_on, e.label);
        });

        TreeMap<String, String> steam = LocalFallbackHelper.steamGames(fragment.requireContext());
        Set<String> chosen = new HashSet<>(games.getValues());
        List<String> names = new ArrayList<>(), ids = new ArrayList<>();
        for (Map.Entry<String, String> g : steam.entrySet()) {
            names.add(g.getKey().substring(0, g.getKey().indexOf('\u0000')));
            ids.add(g.getValue());
        }
        for (String id : chosen) {
            if (!ids.contains(id)) {
                names.add(id);
                ids.add(id);
            }
        }
        games.setEntries(names.toArray(new CharSequence[0]));
        games.setEntryValues(ids.toArray(new CharSequence[0]));
        games.setEnabled(!installed.isEmpty() && !ids.isEmpty());
        games.setVisible(!installed.isEmpty());

        homeWifiPref = fragment.findPreference(LocalFallbackHelper.PREF_HOME_WIFI);
        if (homeWifiPref != null) {
            homeWifiPref.setVisible(!installed.isEmpty());
            homeWifiPref.setOnBindEditTextListener(edit -> {
                edit.setSingleLine(true);
                // Typing on a handheld is slow: offer the Wi-Fi this device is on.
                if (edit.getText().length() == 0) {
                    String current = currentSsid();
                    if (current != null) {
                        edit.setText(current);
                        edit.setSelection(current.length());
                    }
                }
            });
            homeWifiPref.setOnPreferenceChangeListener((p, value) -> {
                if (!((String) value).trim().isEmpty()) {
                    requestLocationForWifiName();
                }
                return true;
            });
            refreshHomeWifiSummary();
        }
        emulator.setOnPreferenceChangeListener((p, value) -> {
            if (!LocalEmulator.OFF.equals(value)
                    && !LocalFallbackHelper.homeWifi(fragment.requireContext()).isEmpty()) {
                requestLocationForWifiName();
            }
            return true;
        });
        games.setSummaryProvider(p -> {
            if (ids.isEmpty()) {
                return fragment.getString(R.string.summary_local_fallback_games_empty);
            }
            List<String> picked = new ArrayList<>();
            Set<String> values = ((MultiSelectListPreference) p).getValues();
            for (int i = 0; i < ids.size(); i++) {
                if (values.contains(ids.get(i))) {
                    picked.add(names.get(i));
                }
            }
            return picked.isEmpty() ? fragment.getString(R.string.summary_local_fallback_games_none)
                    : android.text.TextUtils.join(", ", picked);
        });
    }

    /** The location answer; false if {@code requestCode} isn't its. */
    boolean onRequestPermissionsResult(int requestCode) {
        if (requestCode != LOCATION_REQUEST_CODE) {
            return false;
        }
        refreshHomeWifiSummary();
        return true;
    }

    void refreshHomeWifiSummary() {
        if (homeWifiPref == null) {
            return;
        }
        homeWifiPref.setSummaryProvider(p -> {
            String name = ((EditTextPreference) p).getText();
            name = name == null ? "" : name.trim();
            if (name.isEmpty()) {
                return fragment.getString(R.string.summary_local_fallback_home_wifi_empty);
            }
            if (!LocalFallbackHelper.hasLocationPermission(fragment.requireContext())) {
                return fragment.getString(R.string.summary_local_fallback_home_wifi_no_permission, name);
            }
            if (!LocalFallbackHelper.locationOn(fragment.requireContext())) {
                return fragment.getString(R.string.summary_local_fallback_home_wifi_location_off, name);
            }
            return fragment.getString(R.string.summary_local_fallback_home_wifi_set, name);
        });
    }

    // The setting is one step from where it's asked; nothing is granted behind the user's back.
    @SuppressWarnings("deprecation")
    private void requestLocationForWifiName() {
        if (!LocalFallbackHelper.hasLocationPermission(fragment.requireContext())) {
            fragment.requestPermissions(new String[] {Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION_REQUEST_CODE);
        }
    }

    @SuppressWarnings("deprecation")
    private String currentSsid() {
        if (!LocalFallbackHelper.hasLocationPermission(fragment.requireContext())) {
            return null;
        }
        try {
            android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager)
                    fragment.requireContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            String ssid = wm == null || wm.getConnectionInfo() == null ? null : wm.getConnectionInfo().getSSID();
            if (ssid == null || ssid.equals("<unknown ssid>")) {
                return null;
            }
            return ssid.length() >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")
                    ? ssid.substring(1, ssid.length() - 1) : ssid;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
