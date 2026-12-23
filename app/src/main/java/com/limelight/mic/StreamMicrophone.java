package com.limelight.mic;

import android.content.Context;

import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.binding.audio.MicrophoneCaptureManager;
import com.limelight.hestia.AresHost;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.preferences.PreferenceConfiguration;

/** The stream's microphone: its capture, and the settings that change while it runs. */
public final class StreamMicrophone {
    /** What it asks of the stream (Game). */
    public interface Stream {
        boolean connected();

        /** Whether another app is in front. */
        boolean behind();

        /** The session's state again, if one is open: it says whether the microphone is on. */
        void announceAgain();

        /** The background session's setting was turned on or off. */
        void backgroundSessionTurned();

        void notice(String text);

        void displayTransientMessage(String message);
    }

    private final Context context;
    private final PreferenceConfiguration prefConfig;
    private final Stream stream;
    private final AresHost aresHost;
    private MicrophoneCaptureManager microphoneCaptureManager;
    // The microphone setting changed outside the settings (the menu, Retroid Tools): applied at once.
    private final MicSetting.Listener micListener = this::applyMicrophoneSetting;
    // Device, echo, noise, boost changed (Retroid Tools' panel, the settings): a running capture restarts.
    private final MicSetting.CaptureListener captureListener = this::applyCaptureSettings;

    public StreamMicrophone(Context context, PreferenceConfiguration prefConfig, Stream stream, AresHost aresHost) {
        this.context = context;
        this.prefConfig = prefConfig;
        this.stream = stream;
        this.aresHost = aresHost;
    }

    public void listen() {
        MicSetting.addListener(micListener);
        MicSetting.addCaptureListener(captureListener);
    }

    public void stopListening() {
        MicSetting.removeListener(micListener);
        MicSetting.removeCaptureListener(captureListener);
    }

    public MicrophoneCaptureManager captureManager() {
        if (microphoneCaptureManager == null) {
            microphoneCaptureManager = new MicrophoneCaptureManager(context);
        }
        return microphoneCaptureManager;
    }

    public void stopMicrophoneCapture() {
        if (microphoneCaptureManager != null) {
            microphoneCaptureManager.stop();
        }
    }

    // The stream menu's switch: the setting itself, so it lasts.
    public void toggle() {
        Boolean on = MicSetting.set(context, !prefConfig.enableMicrophone);
        if (on != null) {
            applyMicrophoneSetting(on); // its notice; a no-op when the setting's listener applied it already
        } else {
            stream.notice(context.getString(R.string.mic_action_no_permission));
        }
    }

    private void applyMicrophoneSetting(boolean on) {
        if (prefConfig.enableMicrophone == on) {
            return;
        }
        prefConfig.enableMicrophone = on;
        LimeLog.info("Microphone turned " + (on ? "on" : "off") + (stream.connected() ? " in the stream" : ""));
        // The stream menu, Retroid Tools' panel or a shortcut: the same notice
        stream.notice(context.getString(on ? R.string.mic_action_on : R.string.mic_action_off));
        stream.announceAgain();
        if (!stream.connected() || stream.behind()) {
            return; // connecting or leaving the background starts it
        }
        if (on) {
            aresHost.micTurnedOn();
            startMicrophoneCapture();
        } else {
            stopMicrophoneCapture();
        }
    }

    private void applyCaptureSettings() {
        PreferenceConfiguration now = PreferenceConfiguration.readPreferences(context);
        boolean restart = now.microphoneDeviceId != prefConfig.microphoneDeviceId
                || now.micBitrateKbps != prefConfig.micBitrateKbps
                || !java.util.Objects.equals(now.micEchoCancel, prefConfig.micEchoCancel)
                || now.micNoiseSuppress != prefConfig.micNoiseSuppress
                || now.micAutoGain != prefConfig.micAutoGain
                // Params' toString holds every field
                || !String.valueOf(now.micDeepFilter).equals(String.valueOf(prefConfig.micDeepFilter));
        prefConfig.microphoneDeviceId = now.microphoneDeviceId;
        prefConfig.micBitrateKbps = now.micBitrateKbps;
        prefConfig.micUsbBoostDb = now.micUsbBoostDb;
        prefConfig.micEchoCancel = now.micEchoCancel;
        prefConfig.micNoiseSuppress = now.micNoiseSuppress;
        prefConfig.micAutoGain = now.micAutoGain;
        prefConfig.micDeepFilter = now.micDeepFilter;
        // The Stream tab's settings: read at the next background or screen off
        boolean backgroundTurned = now.backgroundSession != prefConfig.backgroundSession;
        prefConfig.backgroundSession = now.backgroundSession;
        prefConfig.suspendAtScreenOff = now.suspendAtScreenOff;
        prefConfig.backgroundPauseSec = now.backgroundPauseSec;
        prefConfig.restWifiWhilePaused = now.restWifiWhilePaused;
        if (backgroundTurned) {
            stream.backgroundSessionTurned();
        }
        if (microphoneCaptureManager == null) {
            return;
        }
        microphoneCaptureManager.setUsbBoost(prefConfig.micUsbBoostDb); // live, no restart
        if (restart && microphoneCaptureManager.isStreaming()) {
            // Not while connecting or in the background: starting reads the new values anyway
            LimeLog.info("Microphone: capture settings changed, restarting the capture");
            startMicrophoneCapture();
        }
    }

    public void startMicrophoneCapture() {
        if (!prefConfig.enableMicrophone) {
            return;
        }

        if (!MicrophoneCaptureManager.hasRecordAudioPermission(context)) {
            LimeLog.info("Skipping microphone capture because RECORD_AUDIO permission is missing");
            stream.displayTransientMessage(context.getString(R.string.microphone_stream_permission_revoked));
            return;
        }

        if (!MoonBridge.isMicrophoneStreamActive()) {
            LimeLog.info("Host did not negotiate microphone streaming");
            if (aresHost.sayMicMissing()) {
                stream.displayTransientMessage(context.getString(R.string.microphone_host_not_negotiated));
            }
            return;
        }

        if (microphoneCaptureManager == null) {
            microphoneCaptureManager = new MicrophoneCaptureManager(context);
        }

        LimeLog.info("Starting microphone streaming on device id " + prefConfig.microphoneDeviceId +
                " (encrypted=" + MoonBridge.isMicrophoneEncryptionEnabled() + ")");

        microphoneCaptureManager.setBitrate(prefConfig.micBitrateKbps * 1000);
        microphoneCaptureManager.setUsbBoost(prefConfig.micUsbBoostDb);
        if (!microphoneCaptureManager.startStreaming(prefConfig.microphoneDeviceId, null,
                prefConfig.micEchoCancel, prefConfig.micNoiseSuppress, prefConfig.micAutoGain,
                prefConfig.micDeepFilter)) {
            LimeLog.warning("Unable to start local microphone capture for the current stream");
            stream.displayTransientMessage(context.getString(R.string.microphone_stream_start_failed));
        }
    }
}
