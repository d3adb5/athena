package com.limelight.preferences;

import androidx.preference.PreferenceFragmentCompat;

import com.limelight.R;
import com.limelight.binding.audio.MicrophoneCaptureManager;

/** The microphone level preview in the settings: the selected input, boosted as the stream would send it. */
final class MicPreview {
    private final PreferenceFragmentCompat fragment;
    private final MicrophonePreviewPreference preference;
    private MicrophoneCaptureManager capture;

    MicPreview(PreferenceFragmentCompat fragment, MicrophonePreviewPreference preference) {
        this.fragment = fragment;
        this.preference = preference;
    }

    /** Starts it again with the settings as they are now (or says the permission is missing). */
    void refresh() {
        if (!fragment.isAdded() || preference == null) {
            return;
        }

        stop();

        if (!MicrophoneCaptureManager.hasRecordAudioPermission(fragment.requireContext())) {
            showPermissionRequired();
            return;
        }

        capture().setUsbBoost(fragment.getPreferenceManager().getSharedPreferences()
                .getInt(PreferenceConfiguration.MIC_USB_BOOST_PREF_STRING, 0));
        if (!capture().startPreview(
                selectedDeviceId(),
                (level, signalDetected, status) -> preference.updatePreviewState(status, level, signalDetected))) {
            preference.updatePreviewState(
                    fragment.getString(R.string.microphone_preview_open_failed), 0.0, false);
        }
    }

    void stop() {
        if (capture != null) {
            capture.stop();
        }
    }

    void destroy() {
        stop();
        capture = null;
    }

    void showPermissionRequired() {
        if (preference != null) {
            preference.updatePreviewState(
                    fragment.getString(R.string.microphone_preview_permission_required), 0.0, false);
        }
    }

    private MicrophoneCaptureManager capture() {
        if (capture == null) {
            capture = new MicrophoneCaptureManager(fragment.requireContext());
        }
        return capture;
    }

    private int selectedDeviceId() {
        String selectedValue = fragment.getPreferenceManager().getSharedPreferences().getString(
                PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING, "0");
        try {
            return Integer.parseInt(selectedValue);
        }
        catch (NumberFormatException e) {
            return 0;
        }
    }
}
