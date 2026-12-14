package com.limelight.mic;

import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.binding.audio.MicrophoneCaptureManager;
import com.limelight.binding.audio.UsbMicBoost;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.stream.StreamRegistry;

import java.util.ArrayList;
import java.util.List;

import local.retroid.client.ShortcutActionsService;
import local.retroid.client.protocol.actions.ActionSpec;
import local.retroid.client.protocol.actions.Done;
import local.retroid.client.protocol.actions.Run;

/**
 * Retroid Tools' shortcut actions (retroid-client's docs/SHORTCUT_ACTIONS.md, v3), for its Quick Panel and controller
 * shortcuts: the microphone on/off, its echo cancellation, noise suppression, USB boost and input device (each live in
 * a running stream), and Disconnect while a stream runs. Only Retroid Tools can bind it (its signature permission).
 */
public class MicActionsService extends ShortcutActionsService {
    private static final String ECHO_PREF = PreferenceConfiguration.MIC_ECHO_CANCEL_PREF_STRING;
    private static final String NOISE_PREF = PreferenceConfiguration.MIC_NOISE_SUPPRESS_PREF_STRING;
    private static final String BOOST_PREF = PreferenceConfiguration.MIC_USB_BOOST_PREF_STRING;
    private static final String DEVICE_PREF = PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING;
    private static final String PAUSE_PREF = PreferenceConfiguration.BACKGROUND_PAUSE_PREF_STRING;
    private static final String SUSPEND_PREF = PreferenceConfiguration.SUSPEND_AT_SCREEN_OFF_PREF_STRING;
    private static final String BACKGROUND_PREF = PreferenceConfiguration.BACKGROUND_SESSION_PREF_STRING;

    // A choice: its options' values and labels, in order.
    private static final class Choice {
        final List<String> values = new ArrayList<>();
        final List<String> labels = new ArrayList<>();

        Choice add(String value, String label) {
            values.add(value);
            labels.add(label);
            return this;
        }

        String label(String value) {
            int i = values.indexOf(value);
            return i < 0 ? value : labels.get(i);
        }

        List<ActionSpec.Option> options() {
            List<ActionSpec.Option> options = new ArrayList<>();
            for (int i = 0; i < values.size(); i++) {
                options.add(new ActionSpec.Option(values.get(i), labels.get(i)));
            }
            return options;
        }
    }

    @Override
    protected List<ActionSpec> actions() {
        List<ActionSpec> actions = new ArrayList<>();
        actions.add(ActionSpec.toggle(MicActions.MIC, getString(R.string.mic_action_label), MicSetting.isOn(this))
                .summary(getString(R.string.mic_action_summary)));
        actions.add(choice(MicActions.ECHO, R.string.mic_action_echo, echo(),
                MicSetting.string(this, ECHO_PREF, "off")));
        actions.add(choice(MicActions.NOISE, R.string.mic_action_noise, noise(),
                MicSetting.string(this, NOISE_PREF, "off")));
        actions.add(ActionSpec.range(MicActions.BOOST, getString(R.string.mic_action_boost), 0, UsbMicBoost.MAX_DB, 1,
                MicSetting.integer(this, BOOST_PREF, 0)).unit("dB"));
        actions.add(choice(MicActions.DEVICE, R.string.mic_action_device, devices(),
                MicSetting.string(this, DEVICE_PREF, "0")));
        // The Stream tab: settings the running session reads at its next background or screen off
        boolean background = MicSetting.bool(this, BACKGROUND_PREF, true);
        actions.add(choice(MicActions.PAUSE_AFTER, R.string.stream_action_pause_after, pauseAfter(),
                MicSetting.string(this, PAUSE_PREF, "30")).enabled(background));
        actions.add(ActionSpec.toggle(MicActions.SUSPEND, getString(R.string.stream_action_suspend),
                MicSetting.bool(this, SUSPEND_PREF, true)).enabled(background));
        actions.add(ActionSpec.toggle(MicActions.KEEP_BACKGROUND, getString(R.string.stream_action_keep_background),
                background));
        actions.add(ActionSpec.action(MicActions.DISCONNECT, getString(R.string.game_menu_disconnect))
                .summary(getString(R.string.stream_action_disconnect_summary))
                .enabled(StreamRegistry.live() != null));
        return actions;
    }

    // A change Retroid Tools asked for: its DONE says the state, so no CHANGED broadcast
    @Override
    protected Done run(Run run) {
        return MicSetting.forTools(() -> runNow(run));
    }

    private Done runNow(Run run) {
        String id = run.id;
        if (MicActions.MIC.equals(id)) {
            Boolean on = MicSetting.set(this, run.on);
            return Done.of(id).ok(on != null).on(on != null ? on : MicSetting.isOn(this))
                    .message(getString(on == null ? R.string.mic_action_no_permission
                            : on ? R.string.mic_action_on : R.string.mic_action_off));
        } else if (MicActions.ECHO.equals(id)) {
            return pick(run, ECHO_PREF, "off", echo(), R.string.mic_action_echo);
        } else if (MicActions.NOISE.equals(id)) {
            return pick(run, NOISE_PREF, "off", noise(), R.string.mic_action_noise);
        } else if (MicActions.DEVICE.equals(id)) {
            return pick(run, DEVICE_PREF, "0", devices(), R.string.mic_action_device);
        } else if (MicActions.BOOST.equals(id)) {
            Integer db = run.clamped(0, UsbMicBoost.MAX_DB);
            if (db == null) {
                return Done.failed(id); // a range needs a value
            }
            MicSetting.setCapture(this, BOOST_PREF, db);
            return Done.of(id).value(db).message(getString(R.string.mic_action_boost_set, db));
        } else if (MicActions.PAUSE_AFTER.equals(id)) {
            return pick(run, PAUSE_PREF, "30", pauseAfter(), R.string.stream_action_pause_after);
        } else if (MicActions.SUSPEND.equals(id)) {
            return toggle(run, SUSPEND_PREF, R.string.stream_action_suspend);
        } else if (MicActions.KEEP_BACKGROUND.equals(id)) {
            Done done = toggle(run, BACKGROUND_PREF, R.string.stream_action_keep_background);
            MicSetting.tellTools(this); // the other Stream rows follow it (enabled)
            return done;
        } else if (MicActions.DISCONNECT.equals(id)) {
            StreamRegistry.Stream stream = StreamRegistry.live();
            Done done = Done.of(id).ok(stream != null).message(getString(stream != null
                    ? R.string.stream_action_disconnected : R.string.stream_action_no_stream));
            if (stream != null) {
                LimeLog.info("Disconnect asked by Retroid Tools");
                stream.disconnect();
            }
            return done;
        }
        return null;
    }

    // Sets the choice to RUN's value (absent: the next option) and answers the one now.
    private Done pick(Run run, String pref, String fallback, Choice choice, int name) {
        String now = MicSetting.string(this, pref, fallback);
        String value = run.pick(choice.values, now);
        if (value == null) {
            return Done.failed(run.id).value(now).message(getString(R.string.mic_action_unknown_value));
        }
        MicSetting.setCapture(this, pref, value);
        return Done.of(run.id).value(value).message(getString(R.string.mic_action_set, getString(name),
                choice.label(value)));
    }

    // A switch: RUN's "on", else the other state
    private Done toggle(Run run, String pref, int name) {
        boolean on = run.toggled(MicSetting.bool(this, pref, true));
        MicSetting.setCapture(this, pref, on);
        return Done.of(run.id).on(on).message(getString(R.string.mic_action_set, getString(name),
                getString(on ? R.string.stream_action_on : R.string.stream_action_off)));
    }

    private Choice pauseAfter() {
        return new Choice().add("0", getString(R.string.background_pause_off))
                .add("10", getString(R.string.background_pause_10s))
                .add("30", getString(R.string.background_pause_30s))
                .add("60", getString(R.string.background_pause_1min))
                .add("300", getString(R.string.background_pause_5min));
    }

    private Choice echo() {
        return new Choice().add("off", getString(R.string.mic_echo_cancel_off))
                .add(MicrophoneCaptureManager.ECHO_PLATFORM, getString(R.string.mic_echo_cancel_platform))
                .add(MicrophoneCaptureManager.ECHO_WEBRTC, getString(R.string.mic_action_echo_webrtc));
    }

    private Choice noise() {
        return new Choice().add("off", getString(R.string.mic_noise_suppress_off))
                .add("standard", getString(R.string.mic_noise_suppress_standard))
                .add("deepfilter", getString(R.string.mic_noise_suppress_deepfilter));
    }

    // The settings' list: Default, then each input device by id (ids change when devices come and go).
    private Choice devices() {
        Choice choice = new Choice().add("0", getString(R.string.mic_action_device_default));
        for (MicrophoneCaptureManager.InputDeviceEntry device
                : MicrophoneCaptureManager.getAvailableInputDevices(this)) {
            choice.add(Integer.toString(device.id), device.label);
        }
        return choice;
    }

    private ActionSpec choice(String id, int label, Choice choice, String now) {
        return ActionSpec.choice(id, getString(label), choice.options(), now);
    }
}
