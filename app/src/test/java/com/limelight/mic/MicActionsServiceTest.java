package com.limelight.mic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.profiles.ProfilesManager;
import com.limelight.profiles.SettingsProfile;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class MicActionsServiceTest {
    private Application app;
    private SharedPreferences prefs;
    private Messenger service;
    private final List<Message> replies = new ArrayList<>();
    private final List<Boolean> heard = new ArrayList<>();
    private final MicSetting.Listener listener = heard::add;

    @Before
    public void setUp() {
        app = ApplicationProvider.getApplicationContext();
        prefs = PreferenceManager.getDefaultSharedPreferences(app);
        prefs.edit().clear().commit();
        ProfilesManager.getInstance().setActive(null);
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO);
        service = new Messenger(Robolectric.setupService(MicActionsService.class).onBind(new Intent()));
        MicSetting.addListener(listener);
    }

    @After
    public void tearDown() {
        MicSetting.removeListener(listener);
        ProfilesManager.getInstance().setActive(null);
    }

    private Bundle send(int what, Bundle data) throws Exception {
        Message message = Message.obtain(null, what);
        message.setData(data);
        message.replyTo = new Messenger(new Handler(Looper.getMainLooper(), m -> {
            replies.add(Message.obtain(m));
            return true;
        }));
        service.send(message);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, replies.size());
        Message reply = replies.remove(0);
        assertEquals(what == MicToggle.MSG_LIST ? MicToggle.MSG_ACTIONS : MicToggle.MSG_DONE, reply.what);
        return reply.getData();
    }

    private Bundle run(Boolean on) throws Exception {
        Bundle data = new Bundle();
        data.putString(MicToggle.KEY_ID, MicToggle.ACTION_ID);
        if (on != null) {
            data.putBoolean(MicToggle.KEY_ON, on);
        }
        return send(MicToggle.MSG_RUN, data);
    }

    @Test
    public void listsTheToggleWithItsState() throws Exception {
        prefs.edit().putBoolean(MicToggle.PREF, true).commit();
        ArrayList<Bundle> actions = send(MicToggle.MSG_LIST, new Bundle())
                .getParcelableArrayList(MicToggle.KEY_ACTIONS, Bundle.class);
        assertNotNull(actions);
        assertEquals(1, actions.size());
        assertEquals(MicToggle.ACTION_ID, actions.get(0).getString(MicToggle.KEY_ID));
        assertTrue(actions.get(0).getBoolean(MicToggle.KEY_ON));
    }

    @Test
    public void runSetsTheSettingAndTellsTheStream() throws Exception {
        Bundle done = run(true);
        assertTrue(done.getBoolean(MicToggle.KEY_OK));
        assertTrue(done.getBoolean(MicToggle.KEY_ON));
        assertTrue(prefs.getBoolean(MicToggle.PREF, false));
        Bundle again = run(true); // already on: stays on
        assertTrue(again.getBoolean(MicToggle.KEY_ON));
        Bundle flipped = run(null);
        assertFalse(flipped.getBoolean(MicToggle.KEY_ON));
        assertFalse(prefs.getBoolean(MicToggle.PREF, true));
        assertEquals(List.of(true, false), heard);
        Intent last = shadowOf(app).getBroadcastIntents().get(shadowOf(app).getBroadcastIntents().size() - 1);
        assertEquals(MicToggle.BROADCAST, last.getAction());
        assertEquals(MicToggle.TOOLS_PACKAGE, last.getPackage());
        assertFalse(last.getBooleanExtra(MicToggle.KEY_ON, true));
    }

    @Test
    public void onIsRefusedWithoutThePermission() throws Exception {
        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO);
        Bundle done = run(true);
        assertFalse(done.getBoolean(MicToggle.KEY_OK, true));
        assertFalse(done.getBoolean(MicToggle.KEY_ON, true));
        assertNotNull(done.getString(MicToggle.KEY_MESSAGE));
        assertFalse(prefs.getBoolean(MicToggle.PREF, false));
    }

    @Test
    public void unknownActionFails() throws Exception {
        Bundle data = new Bundle();
        data.putString(MicToggle.KEY_ID, "gone");
        assertFalse(send(MicToggle.MSG_RUN, data).getBoolean(MicToggle.KEY_OK, true));
    }

    @Test
    public void aProfileThatSetsItChangesToo() throws Exception {
        Map<String, Object> options = new HashMap<>();
        options.put(MicToggle.PREF, false);
        SettingsProfile profile = new SettingsProfile(UUID.randomUUID(), "mic", 0, 0, options);
        ProfilesManager.getInstance().add(profile);
        ProfilesManager.getInstance().setActive(profile.getUuid());
        prefs.edit().putBoolean(MicToggle.PREF, true).commit(); // overridden by the profile
        assertFalse(MicSetting.isOn(app));
        heard.clear();
        Bundle done = run(true);
        assertTrue(done.getBoolean(MicToggle.KEY_ON));
        assertTrue(MicSetting.isOn(app));
        assertEquals(List.of(true), heard); // the settings didn't change, so told directly
        ProfilesManager.getInstance().delete(profile.getUuid());
    }
}
