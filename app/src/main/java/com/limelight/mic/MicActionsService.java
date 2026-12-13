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

import java.util.ArrayList;

/**
 * Retroid Tools' shortcut action "mic" (its SHORTCUT_ACTIONS.md): turns the microphone stream on or off, live in a
 * running stream, and tells its state, for Retroid Tools' Quick Panel switch and controller shortcuts. Only Retroid
 * Tools can bind it (its signature permission).
 */
public class MicActionsService extends Service {
    private final Messenger messenger = new Messenger(new Handler(Looper.getMainLooper(), this::handle));

    @Override
    public IBinder onBind(Intent intent) {
        return messenger.getBinder();
    }

    private boolean handle(Message msg) {
        Bundle reply = new Bundle();
        int answer;
        if (msg.what == MicToggle.MSG_LIST) {
            answer = MicToggle.MSG_ACTIONS;
            Bundle action = new Bundle();
            action.putString(MicToggle.KEY_ID, MicToggle.ACTION_ID);
            action.putString(MicToggle.KEY_LABEL, getString(R.string.mic_action_label));
            action.putString(MicToggle.KEY_SUMMARY, getString(R.string.mic_action_summary));
            action.putBoolean(MicToggle.KEY_ON, MicSetting.isOn(this));
            ArrayList<Bundle> actions = new ArrayList<>();
            actions.add(action);
            reply.putParcelableArrayList(MicToggle.KEY_ACTIONS, actions);
        } else if (msg.what == MicToggle.MSG_RUN) {
            answer = MicToggle.MSG_DONE;
            Bundle data = msg.getData();
            String id = data.getString(MicToggle.KEY_ID);
            reply.putString(MicToggle.KEY_ID, id);
            if (!MicToggle.ACTION_ID.equals(id)) {
                reply.putBoolean(MicToggle.KEY_OK, false);
            } else {
                Boolean wanted = data.containsKey(MicToggle.KEY_ON) ? data.getBoolean(MicToggle.KEY_ON) : null;
                Boolean on = MicSetting.set(this, wanted);
                reply.putBoolean(MicToggle.KEY_OK, on != null);
                reply.putBoolean(MicToggle.KEY_ON, on != null ? on : MicSetting.isOn(this));
                reply.putString(MicToggle.KEY_MESSAGE, getString(on == null ? R.string.mic_action_no_permission
                        : on ? R.string.mic_action_on : R.string.mic_action_off));
            }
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
}
