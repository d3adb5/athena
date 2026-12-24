package com.limelight.preferences;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.preference.CheckBoxPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.limelight.R;
import com.limelight.binding.audio.MicrophoneCaptureManager;

import java.util.List;

/** The settings' microphone rows: the permission, the inputs, the noise suppressor's own rows, the level preview. */
final class MicrophoneSetting {
    private static final int PERMISSION_REQUEST = 1003;

    private final StreamSettings.SettingsFragment fragment;
    private CheckBoxPreference enable;
    private ListPreference device;
    private MicrophonePreviewPreference previewRow;
    MicPreview preview; // package-private for its test
    private boolean enableOnceAllowed;

    MicrophoneSetting(StreamSettings.SettingsFragment fragment) {
        this.fragment = fragment;
    }

    void resume() {
        preview.resume();
    }

    void pause() {
        preview.pause();
    }

    void destroy() {
        if (preview != null) {
            preview.destroy();
        }
    }

    void setUp(PreferenceScreen screen) {
        enable = fragment.findPreference(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING);
        device = fragment.findPreference(PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING);
        previewRow = fragment.findPreference("microphone_preview");
        preview = new MicPreview(fragment, previewRow);

        if (enable != null) {
            enable.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean enableMicrophone = (Boolean) newValue;

                if (enableMicrophone &&
                        !MicrophoneCaptureManager.hasRecordAudioPermission(fragment.requireContext())) {
                    enableOnceAllowed = true;
                    fragment.requestPermissions(
                            new String[] { Manifest.permission.RECORD_AUDIO },
                            PERMISSION_REQUEST);
                    return false;
                }

                enableOnceAllowed = false;
                fragment.getPrefs().edit()
                        .putBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, enableMicrophone)
                        .apply();
                enable.setChecked(enableMicrophone);

                if (fragment.isResumed()) {
                    preview.refresh();
                }
                return false;
            });
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            fragment.getPrefs().edit()
                    .putString(PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING, "0")
                    .apply();
            screen.removePreferenceRecursively(PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING);
            device = null;
        }
        else {
            fillDevices();

            if (device != null) {
                device.setOnPreferenceChangeListener((preference, newValue) -> {
                    String selectedDeviceId = (String) newValue;
                    fragment.getPrefs().edit()
                            .putString(PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING, selectedDeviceId)
                            .apply();
                    device.setValue(selectedDeviceId);

                    if (fragment.isResumed()) {
                        preview.refresh();
                    }
                    return false;
                });
            }
        }

        Preference usbBoostPreference = fragment.findPreference(PreferenceConfiguration.MIC_USB_BOOST_PREF_STRING);
        if (usbBoostPreference != null) {
            usbBoostPreference.setOnPreferenceChangeListener((preference, newValue) -> {
                if (fragment.isResumed()) {
                    preview.refresh(); // the test hears what the stream will send
                }
                return true;
            });
        }

        ListPreference noisePreference = fragment.findPreference(
                PreferenceConfiguration.MIC_NOISE_SUPPRESS_PREF_STRING);
        if (noisePreference != null) {
            showDeepFilterPreferences(noisePreference.getValue());
            noisePreference.setOnPreferenceChangeListener((preference, newValue) -> {
                showDeepFilterPreferences((String) newValue);
                return true;
            });
        }

        if (previewRow != null) {
            int statusResId = MicrophoneCaptureManager.hasRecordAudioPermission(fragment.requireContext()) ?
                    R.string.microphone_preview_inactive :
                    R.string.microphone_preview_permission_required;
            previewRow.updatePreviewState(fragment.getString(statusResId), 0.0, false);
        }
    }

    // The DeepFilterNet3 settings, shown only while it is the noise suppressor
    private void showDeepFilterPreferences(String noiseSuppress) {
        boolean shown = PreferenceConfiguration.MIC_NOISE_SUPPRESS_DEEPFILTER.equals(noiseSuppress);
        for (String key : new String[] {
                PreferenceConfiguration.MIC_DF_ATTEN_LIMIT_PREF_STRING,
                PreferenceConfiguration.MIC_DF_POST_FILTER_PREF_STRING,
                PreferenceConfiguration.MIC_DF_MIN_DB_PREF_STRING,
                PreferenceConfiguration.MIC_DF_MAX_ERB_DB_PREF_STRING,
                PreferenceConfiguration.MIC_DF_MAX_DF_DB_PREF_STRING}) {
            Preference preference = fragment.findPreference(key);
            if (preference != null) {
                preference.setVisible(shown);
            }
        }
    }

    private void fillDevices() {
        if (device == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }

        List<MicrophoneCaptureManager.InputDeviceEntry> deviceEntries =
                MicrophoneCaptureManager.getAvailableInputDevices(fragment.requireContext());
        CharSequence[] labels = new CharSequence[deviceEntries.size() + 1];
        CharSequence[] values = new CharSequence[deviceEntries.size() + 1];

        labels[0] = fragment.getString(R.string.microphone_device_default);
        values[0] = "0";

        String selectedValue = fragment.getPrefs().getString(
                PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING, "0");
        boolean hasSelectedDevice = "0".equals(selectedValue);

        for (int i = 0; i < deviceEntries.size(); i++) {
            MicrophoneCaptureManager.InputDeviceEntry deviceEntry = deviceEntries.get(i);
            labels[i + 1] = deviceEntry.label;
            values[i + 1] = Integer.toString(deviceEntry.id);
            if (values[i + 1].equals(selectedValue)) {
                hasSelectedDevice = true;
            }
        }

        if (!hasSelectedDevice) {
            selectedValue = "0";
            fragment.getPrefs().edit()
                    .putString(PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING, selectedValue)
                    .apply();
            if (previewRow != null) {
                previewRow.updatePreviewState(
                        fragment.getString(R.string.microphone_preview_selected_missing), 0.0, false);
            }
        }

        device.setEntries(labels);
        device.setEntryValues(values);
        device.setValue(selectedValue);
    }

    void onRequestPermissionsResult(int requestCode, @NonNull int[] grantResults) {
        if (requestCode != PERMISSION_REQUEST) {
            return;
        }

        boolean granted = grantResults.length > 0 &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED;

        if (granted) {
            if (enableOnceAllowed && enable != null) {
                fragment.getPrefs().edit()
                        .putBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, true)
                        .apply();
                enable.setChecked(true);
            }
            enableOnceAllowed = false;
            if (fragment.isResumed()) {
                preview.refresh();
            }
            return;
        }

        enableOnceAllowed = false;
        if (enable != null) {
            enable.setChecked(false);
        }
        fragment.getPrefs().edit()
                .putBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, false)
                .apply();
        Toast.makeText(fragment.requireContext(), R.string.microphone_permission_denied, Toast.LENGTH_SHORT).show();
        preview.showPermissionRequired();
    }
}
