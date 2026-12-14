package com.limelight.mic;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;

import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.binding.audio.MicrophoneCaptureManager;
import com.limelight.binding.audio.UsbMicBoost;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.stream.StreamRegistry;

import java.util.ArrayList;
import java.util.List;

/**
 * Retroid Tools' shortcut actions (its SHORTCUT_ACTIONS.md, v3), for its Quick Panel and controller shortcuts: the
 * microphone on/off, its echo cancellation, noise suppression, USB boost and input device (each live in a running
 * stream), and Disconnect while a stream runs. Only Retroid Tools can bind it (its signature permission).
 */
public class MicActionsService extends Service {
    private static final String ECHO_PREF = PreferenceConfiguration.MIC_ECHO_CANCEL_PREF_STRING;
    private static final String NOISE_PREF = PreferenceConfiguration.MIC_NOISE_SUPPRESS_PREF_STRING;
    private static final String BOOST_PREF = PreferenceConfiguration.MIC_USB_BOOST_PREF_STRING;
    private static final String DEVICE_PREF = PreferenceConfiguration.MICROPHONE_DEVICE_PREF_STRING;
    private static final String PAUSE_PREF = PreferenceConfiguration.BACKGROUND_PAUSE_PREF_STRING;
    private static final String SUSPEND_PREF = PreferenceConfiguration.SUSPEND_AT_SCREEN_OFF_PREF_STRING;
    private static final String BACKGROUND_PREF = PreferenceConfiguration.BACKGROUND_SESSION_PREF_STRING;

    private final Messenger messenger = new Messenger(new Handler(Looper.getMainLooper(), this::handle));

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
    }

    @Override
    public IBinder onBind(Intent intent) {
        return messenger.getBinder();
    }

    private boolean handle(Message msg) {
        Bundle reply = new Bundle();
        int answer;
        Bundle data = msg.getData();
        if (msg.what == MicToggle.MSG_LIST) {
            answer = MicToggle.MSG_ACTIONS;
            reply.putParcelableArrayList(MicToggle.KEY_ACTIONS, list(data.getInt(MicActions.KEY_VERSION, 1)));
        } else if (msg.what == MicToggle.MSG_RUN) {
            answer = MicToggle.MSG_DONE;
            String id = data.getString(MicToggle.KEY_ID);
            reply.putString(MicToggle.KEY_ID, id);
            MicSetting.forTools(() -> {
                run(id, data, reply);
                return null;
            });
        } else {
            return false;
        }
        if (msg.replyTo != null) {
            Message message = Message.obtain(null, answer);
            message.setData(reply);
            try {
                msg.replyTo.send(message);
            } catch (RemoteException e) {
                LimeLog.warning("Microphone action: the reply failed: " + e);
            }
        }
        return true;
    }

    private ArrayList<Bundle> list(int version) {
        ArrayList<Bundle> actions = new ArrayList<>();
        Bundle mic = action(MicToggle.ACTION_ID, R.string.mic_action_label, R.string.mic_action_summary);
        mic.putBoolean(MicToggle.KEY_ON, MicSetting.isOn(this));
        actions.add(mic);
        actions.add(choice(MicActions.ECHO, R.string.mic_action_echo, echo(), MicSetting.string(this, ECHO_PREF, "off")));
        actions.add(choice(MicActions.NOISE, R.string.mic_action_noise, noise(),
                MicSetting.string(this, NOISE_PREF, "off")));
        if (MicActions.sendsRanges(version)) {
            Bundle boost = action(MicActions.BOOST, R.string.mic_action_boost, 0);
            boost.putString(MicActions.KEY_KIND, MicActions.KIND_RANGE);
            boost.putInt(MicActions.KEY_MIN, 0);
            boost.putInt(MicActions.KEY_MAX, UsbMicBoost.MAX_DB);
            boost.putInt(MicActions.KEY_STEP, 1);
            boost.putString(MicActions.KEY_UNIT, "dB");
            boost.putInt(MicActions.KEY_VALUE, MicSetting.integer(this, BOOST_PREF, 0));
            actions.add(boost);
        }
        actions.add(choice(MicActions.DEVICE, R.string.mic_action_device, devices(),
                MicSetting.string(this, DEVICE_PREF, "0")));
        // The Stream tab: settings the running session reads at its next background or screen off
        boolean background = MicSetting.bool(this, BACKGROUND_PREF, true);
        Bundle pause = choice(MicActions.PAUSE_AFTER, R.string.stream_action_pause_after, pauseAfter(),
                MicSetting.string(this, PAUSE_PREF, "30"));
        pause.putBoolean(MicActions.KEY_ENABLED, background);
        actions.add(pause);
        Bundle suspend = action(MicActions.SUSPEND, R.string.stream_action_suspend, 0);
        suspend.putBoolean(MicActions.KEY_ON, MicSetting.bool(this, SUSPEND_PREF, true));
        suspend.putBoolean(MicActions.KEY_ENABLED, background);
        actions.add(suspend);
        Bundle keep = action(MicActions.KEEP_BACKGROUND, R.string.stream_action_keep_background, 0);
        keep.putBoolean(MicActions.KEY_ON, background);
        actions.add(keep);
        Bundle disconnect = action(MicActions.DISCONNECT, R.string.game_menu_disconnect,
                R.string.stream_action_disconnect_summary);
        disconnect.putBoolean(MicActions.KEY_ENABLED, StreamRegistry.live() != null);
        actions.add(disconnect);
        return actions;
    }

    private void run(String id, Bundle data, Bundle reply) {
        if (MicToggle.ACTION_ID.equals(id)) {
            Boolean wanted = data.containsKey(MicToggle.KEY_ON) ? data.getBoolean(MicToggle.KEY_ON) : null;
            Boolean on = MicSetting.set(this, wanted);
            reply.putBoolean(MicToggle.KEY_OK, on != null);
            reply.putBoolean(MicToggle.KEY_ON, on != null ? on : MicSetting.isOn(this));
            reply.putString(MicToggle.KEY_MESSAGE, getString(on == null ? R.string.mic_action_no_permission
                    : on ? R.string.mic_action_on : R.string.mic_action_off));
        } else if (MicActions.ECHO.equals(id)) {
            pick(ECHO_PREF, "off", echo(), R.string.mic_action_echo, data, reply);
        } else if (MicActions.NOISE.equals(id)) {
            pick(NOISE_PREF, "off", noise(), R.string.mic_action_noise, data, reply);
        } else if (MicActions.DEVICE.equals(id)) {
            pick(DEVICE_PREF, "0", devices(), R.string.mic_action_device, data, reply);
        } else if (MicActions.BOOST.equals(id)) {
            Object wanted = data.get(MicActions.KEY_VALUE);
            if (!(wanted instanceof Integer)) {
                reply.putBoolean(MicToggle.KEY_OK, false); // a range needs a value
                return;
            }
            int db = MicActions.clamp((Integer) wanted, 0, UsbMicBoost.MAX_DB);
            MicSetting.setCapture(this, BOOST_PREF, db);
            reply.putInt(MicActions.KEY_VALUE, db);
            reply.putString(MicToggle.KEY_MESSAGE, getString(R.string.mic_action_boost_set, db));
        } else if (MicActions.PAUSE_AFTER.equals(id)) {
            pick(PAUSE_PREF, "30", pauseAfter(), R.string.stream_action_pause_after, data, reply);
        } else if (MicActions.SUSPEND.equals(id)) {
            toggle(SUSPEND_PREF, R.string.stream_action_suspend, data, reply);
        } else if (MicActions.KEEP_BACKGROUND.equals(id)) {
            toggle(BACKGROUND_PREF, R.string.stream_action_keep_background, data, reply);
            MicSetting.tellTools(this); // the other Stream rows follow it (enabled)
        } else if (MicActions.DISCONNECT.equals(id)) {
            StreamRegistry.Stream stream = StreamRegistry.live();
            reply.putBoolean(MicToggle.KEY_OK, stream != null);
            reply.putString(MicToggle.KEY_MESSAGE, getString(stream != null ? R.string.stream_action_disconnected
                    : R.string.stream_action_no_stream));
            if (stream != null) {
                LimeLog.info("Disconnect asked by Retroid Tools");
                stream.disconnect();
            }
        } else {
            reply.putBoolean(MicToggle.KEY_OK, false);
        }
    }

    // Sets the choice to RUN's value (absent: the next option) and answers the one now.
    private void pick(String pref, String fallback, Choice choice, int name, Bundle data, Bundle reply) {
        String now = MicSetting.string(this, pref, fallback);
        Object wanted = data.get(MicActions.KEY_VALUE);
        String value = MicActions.pick(choice.values, now, wanted instanceof String ? (String) wanted : null,
                data.containsKey(MicActions.KEY_VALUE));
        if (value == null) {
            reply.putBoolean(MicToggle.KEY_OK, false);
            reply.putString(MicActions.KEY_VALUE, now);
            reply.putString(MicToggle.KEY_MESSAGE, getString(R.string.mic_action_unknown_value));
            return;
        }
        MicSetting.setCapture(this, pref, value);
        reply.putString(MicActions.KEY_VALUE, value);
        reply.putString(MicToggle.KEY_MESSAGE, getString(R.string.mic_action_set, getString(name),
                choice.label(value)));
    }

    // A switch: RUN's "on", else the other state
    private void toggle(String pref, int name, Bundle data, Bundle reply) {
        boolean now = MicSetting.bool(this, pref, true);
        boolean on = data.containsKey(MicActions.KEY_ON) ? data.getBoolean(MicActions.KEY_ON) : !now;
        MicSetting.setCapture(this, pref, on);
        reply.putBoolean(MicActions.KEY_ON, on);
        reply.putString(MicToggle.KEY_MESSAGE, getString(R.string.mic_action_set, getString(name),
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
        for (MicrophoneCaptureManager.InputDeviceEntry device : MicrophoneCaptureManager.getAvailableInputDevices(this)) {
            choice.add(Integer.toString(device.id), device.label);
        }
        return choice;
    }

    private Bundle action(String id, int label, int summary) {
        Bundle action = new Bundle();
        action.putString(MicToggle.KEY_ID, id);
        action.putString(MicToggle.KEY_LABEL, getString(label));
        if (summary != 0) {
            action.putString(MicToggle.KEY_SUMMARY, getString(summary));
        }
        return action;
    }

    private Bundle choice(String id, int label, Choice choice, String now) {
        Bundle action = action(id, label, 0);
        action.putString(MicActions.KEY_KIND, MicActions.KIND_CHOICE);
        ArrayList<Bundle> options = new ArrayList<>();
        for (int i = 0; i < choice.values.size(); i++) {
            Bundle option = new Bundle();
            option.putString(MicActions.KEY_VALUE, choice.values.get(i));
            option.putString(MicToggle.KEY_LABEL, choice.labels.get(i));
            options.add(option);
        }
        action.putParcelableArrayList(MicActions.KEY_OPTIONS, options);
        action.putString(MicActions.KEY_VALUE, now);
        return action;
    }
}
