package com.limelight.preferences;

import android.os.Handler;
import android.os.Looper;

import androidx.preference.PreferenceFragmentCompat;

import com.limelight.R;
import com.limelight.binding.audio.MicrophoneCaptureManager;

/**
 * The microphone level preview in the settings: the selected input, boosted as the stream would send it. It holds the
 * microphone (the privacy dot, and another app's recording), so it listens only while the settings are in front and
 * its row is on screen.
 */
final class MicPreview implements MicrophonePreviewPreference.ShownListener {
    // A row leaving the screen for a moment (rebound as it changes) doesn't stop it
    private static final long STOP_DELAY_MS = 500;

    private final PreferenceFragmentCompat fragment;
    private final MicrophonePreviewPreference preference;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable stopUnseen = this::stopUnseen;
    private final Runnable showUp = this::showUp;
    private MicrophoneCaptureManager capture;
    private boolean resumed;
    private boolean listening;

    MicPreview(PreferenceFragmentCompat fragment, MicrophonePreviewPreference preference) {
        this.fragment = fragment;
        this.preference = preference;
        if (preference != null) {
            preference.setShownListener(this);
        }
    }

    void resume() {
        resumed = true;
        refresh();
    }

    void pause() {
        resumed = false;
        main.removeCallbacks(stopUnseen);
        main.removeCallbacks(showUp);
        stop();
    }

    boolean listening() {
        return listening;
    }

    @Override
    public void onShown(boolean shown) {
        main.removeCallbacks(stopUnseen);
        main.removeCallbacks(showUp);
        // Not during the list's layout: starting updates the row
        main.postDelayed(shown ? showUp : stopUnseen, shown ? 0 : STOP_DELAY_MS);
    }

    private void showUp() {
        if (resumed && !listening) {
            refresh();
        }
    }

    private void stopUnseen() {
        if (preference != null && !preference.isOnScreen()) {
            stop();
        }
    }

    /** Starts it again with the settings as they are now (or says the permission is missing); on screen only. */
    void refresh() {
        if (!fragment.isAdded() || preference == null) {
            return;
        }

        stop();

        if (!MicrophoneCaptureManager.hasRecordAudioPermission(fragment.requireContext())) {
            showPermissionRequired();
            return;
        }
        if (!preference.isOnScreen()) {
            return;
        }
        listening = true;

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
        listening = false;
        if (capture != null) {
            capture.stop();
        }
    }

    void destroy() {
        pause();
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
