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
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.preferences.PreferenceConfiguration;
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

import local.retroid.client.Tools;
import local.retroid.client.protocol.ActionProtocol;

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
    private int captureChanges;
    private final MicSetting.CaptureListener captureListener = () -> captureChanges++;

    @Before
    public void setUp() {
        app = ApplicationProvider.getApplicationContext();
        prefs = PreferenceManager.getDefaultSharedPreferences(app);
        prefs.edit().clear().commit();
        ProfilesManager.getInstance().setActive(null);
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO);
        // Retroid Tools, as the sender of every message (its uid): the service answers no one else
        PackageInfo tools = new PackageInfo();
        tools.packageName = Tools.PACKAGE;
        tools.applicationInfo = new ApplicationInfo();
        tools.applicationInfo.packageName = Tools.PACKAGE;
        tools.applicationInfo.uid = Process.myUid();
        shadowOf(app.getPackageManager()).installPackage(tools);
        service = new Messenger(Robolectric.setupService(MicActionsService.class).onBind(new Intent()));
        MicSetting.addListener(listener);
        MicSetting.addCaptureListener(captureListener);
    }

    @After
    public void tearDown() {
        MicSetting.removeListener(listener);
        MicSetting.removeCaptureListener(captureListener);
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
        assertEquals(what == ActionProtocol.MSG_LIST ? ActionProtocol.MSG_ACTIONS : ActionProtocol.MSG_DONE, reply.what);
        return reply.getData();
    }

    private Bundle run(Boolean on) throws Exception {
        Bundle data = new Bundle();
        data.putString(ActionProtocol.KEY_ID, MicActions.MIC);
        if (on != null) {
            data.putBoolean(ActionProtocol.KEY_ON, on);
        }
        return send(ActionProtocol.MSG_RUN, data);
    }

    @Test
    public void listsTheToggleWithItsState() throws Exception {
        prefs.edit().putBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, true).commit();
        ArrayList<Bundle> actions = send(ActionProtocol.MSG_LIST, new Bundle())
                .getParcelableArrayList(ActionProtocol.KEY_ACTIONS, Bundle.class);
        assertNotNull(actions);
        assertEquals(8, actions.size()); // a version 1 LIST: no range
        assertEquals(MicActions.MIC, actions.get(0).getString(ActionProtocol.KEY_ID));
        assertTrue(actions.get(0).getBoolean(ActionProtocol.KEY_ON));
    }

    @Test
    public void runSetsTheSettingAndTellsTheStream() throws Exception {
        Bundle done = run(true);
        assertTrue(done.getBoolean(ActionProtocol.KEY_OK));
        assertTrue(done.getBoolean(ActionProtocol.KEY_ON));
        assertTrue(prefs.getBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, false));
        Bundle again = run(true); // already on: stays on
        assertTrue(again.getBoolean(ActionProtocol.KEY_ON));
        Bundle flipped = run(null);
        assertFalse(flipped.getBoolean(ActionProtocol.KEY_ON));
        assertFalse(prefs.getBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, true));
        assertEquals(List.of(true, false), heard);
        Intent last = shadowOf(app).getBroadcastIntents().get(shadowOf(app).getBroadcastIntents().size() - 1);
        assertEquals(MicToggle.BROADCAST, last.getAction());
        assertEquals(Tools.PACKAGE, last.getPackage());
        assertFalse(last.getBooleanExtra(MicToggle.EXTRA_ON, true));
    }

    @Test
    public void onIsRefusedWithoutThePermission() throws Exception {
        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO);
        Bundle done = run(true);
        assertFalse(done.getBoolean(ActionProtocol.KEY_OK, true));
        assertFalse(done.getBoolean(ActionProtocol.KEY_ON, true));
        assertNotNull(done.getString(ActionProtocol.KEY_MESSAGE));
        assertFalse(prefs.getBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, false));
    }

    @Test
    public void unknownActionFails() throws Exception {
        Bundle data = new Bundle();
        data.putString(ActionProtocol.KEY_ID, "gone");
        assertFalse(send(ActionProtocol.MSG_RUN, data).getBoolean(ActionProtocol.KEY_OK, true));
    }

    @Test
    public void aProfileThatSetsItChangesToo() throws Exception {
        Map<String, Object> options = new HashMap<>();
        options.put(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, false);
        SettingsProfile profile = new SettingsProfile(UUID.randomUUID(), "mic", 0, 0, options);
        ProfilesManager.getInstance().add(profile);
        ProfilesManager.getInstance().setActive(profile.getUuid());
        prefs.edit().putBoolean(PreferenceConfiguration.ENABLE_MICROPHONE_PREF_STRING, true).commit(); // overridden by the profile
        assertFalse(MicSetting.isOn(app));
        heard.clear();
        Bundle done = run(true);
        assertTrue(done.getBoolean(ActionProtocol.KEY_ON));
        assertTrue(MicSetting.isOn(app));
        assertEquals(List.of(true), heard); // the settings didn't change, so told directly
        ProfilesManager.getInstance().delete(profile.getUuid());
    }

    private ArrayList<Bundle> list(int version) throws Exception {
        Bundle data = new Bundle();
        data.putInt(ActionProtocol.KEY_VERSION, version);
        return send(ActionProtocol.MSG_LIST, data).getParcelableArrayList(ActionProtocol.KEY_ACTIONS, Bundle.class);
    }

    private static Bundle find(List<Bundle> actions, String id) {
        for (Bundle action : actions) {
            if (id.equals(action.getString(ActionProtocol.KEY_ID))) {
                return action;
            }
        }
        return null;
    }

    private Bundle runValue(String id, Object value) throws Exception {
        Bundle data = new Bundle();
        data.putString(ActionProtocol.KEY_ID, id);
        data.putInt(ActionProtocol.KEY_VERSION, 3);
        if (value instanceof Integer) {
            data.putInt(ActionProtocol.KEY_VALUE, (Integer) value);
        } else if (value != null) {
            data.putString(ActionProtocol.KEY_VALUE, (String) value);
        }
        return send(ActionProtocol.MSG_RUN, data);
    }

    private long changedBroadcasts() {
        return shadowOf(app).getBroadcastIntents().stream()
                .filter(i -> ActionProtocol.CHANGED.equals(i.getAction())).count();
    }

    @Test
    public void version3ListsChoicesRangeAndDisconnect() throws Exception {
        prefs.edit().putString("list_mic_noise_suppress", "deepfilter").putInt("seekbar_mic_usb_boost", 12).commit();
        ArrayList<Bundle> actions = list(3);
        assertEquals(9, actions.size());
        Bundle noise = find(actions, MicActions.NOISE);
        assertEquals(ActionProtocol.KIND_CHOICE, noise.getString(ActionProtocol.KEY_KIND));
        assertEquals("deepfilter", noise.getString(ActionProtocol.KEY_VALUE));
        assertEquals(3, noise.getParcelableArrayList(ActionProtocol.KEY_OPTIONS, Bundle.class).size());
        Bundle boost = find(actions, MicActions.BOOST);
        assertEquals(ActionProtocol.KIND_RANGE, boost.getString(ActionProtocol.KEY_KIND));
        assertEquals(12, boost.getInt(ActionProtocol.KEY_VALUE));
        assertEquals(36, boost.getInt(ActionProtocol.KEY_MAX));
        Bundle device = find(actions, MicActions.DEVICE);
        assertEquals("0", device.getString(ActionProtocol.KEY_VALUE));
        assertFalse(find(actions, MicActions.DISCONNECT).getBoolean(ActionProtocol.KEY_ENABLED, true)); // no stream
    }

    @Test
    public void olderVersionsGetNoRange() throws Exception {
        ArrayList<Bundle> actions = list(2);
        assertEquals(8, actions.size());
        assertEquals(null, find(actions, MicActions.BOOST));
    }

    @Test
    public void aChoiceSetsTheSettingLive() throws Exception {
        long before = changedBroadcasts();
        Bundle done = runValue(MicActions.ECHO, "webrtc");
        assertTrue(done.getBoolean(ActionProtocol.KEY_OK, true));
        assertEquals("webrtc", done.getString(ActionProtocol.KEY_VALUE));
        assertEquals("webrtc", prefs.getString("list_mic_echo_cancel", null));
        assertEquals(1, captureChanges);
        assertEquals(before, changedBroadcasts()); // its own change: DONE says it
        Bundle next = runValue(MicActions.ECHO, null); // a shortcut: the next one, wrapping
        assertEquals("off", next.getString(ActionProtocol.KEY_VALUE));
        assertEquals("off", prefs.getString("list_mic_echo_cancel", null));
    }

    @Test
    public void anUnknownOptionFails() throws Exception {
        Bundle done = runValue(MicActions.NOISE, "loud");
        assertFalse(done.getBoolean(ActionProtocol.KEY_OK, true));
        assertEquals("off", done.getString(ActionProtocol.KEY_VALUE));
        assertFalse(prefs.contains("list_mic_noise_suppress"));
        assertEquals(0, captureChanges);
    }

    @Test
    public void theBoostIsClampedAndNeedsAValue() throws Exception {
        Bundle done = runValue(MicActions.BOOST, 50);
        assertEquals(36, done.getInt(ActionProtocol.KEY_VALUE));
        assertEquals(36, prefs.getInt("seekbar_mic_usb_boost", 0));
        assertFalse(runValue(MicActions.BOOST, null).getBoolean(ActionProtocol.KEY_OK, true));
        assertFalse(runValue(MicActions.BOOST, "12").getBoolean(ActionProtocol.KEY_OK, true));
    }

    @Test
    public void disconnectWithoutAStreamFails() throws Exception {
        Bundle done = runValue(MicActions.DISCONNECT, null);
        assertFalse(done.getBoolean(ActionProtocol.KEY_OK, true));
        assertNotNull(done.getString(ActionProtocol.KEY_MESSAGE));
    }

    @Test
    public void theSettingsChangingTellsRetroidTools() {
        long before = changedBroadcasts();
        prefs.edit().putString("list_mic_noise_suppress", "standard").commit();
        assertEquals(1, captureChanges);
        assertEquals(before + 1, changedBroadcasts());
        Intent last = shadowOf(app).getBroadcastIntents().get(shadowOf(app).getBroadcastIntents().size() - 1);
        assertEquals(Tools.PACKAGE, last.getPackage());
        assertEquals(app.getPackageName(), last.getStringExtra(ActionProtocol.EXTRA_PACKAGE));
    }

    @Test
    public void aProfileThatSetsACaptureSettingChangesToo() throws Exception {
        Map<String, Object> options = new HashMap<>();
        options.put("list_mic_echo_cancel", "platform");
        SettingsProfile profile = new SettingsProfile(UUID.randomUUID(), "echo", 0, 0, options);
        ProfilesManager.getInstance().add(profile);
        ProfilesManager.getInstance().setActive(profile.getUuid());
        prefs.edit().putString("list_mic_echo_cancel", "webrtc").commit();
        captureChanges = 0;
        Bundle done = runValue(MicActions.ECHO, "webrtc"); // the settings already say so; the profile doesn't
        assertEquals("webrtc", done.getString(ActionProtocol.KEY_VALUE));
        assertEquals("webrtc", MicSetting.string(app, "list_mic_echo_cancel", "off"));
        assertEquals(1, captureChanges);
        ProfilesManager.getInstance().delete(profile.getUuid());
    }

    @Test
    public void theStreamTab() throws Exception {
        ArrayList<Bundle> actions = list(3);
        List<String> ids = new ArrayList<>();
        for (Bundle action : actions) {
            ids.add(action.getString(ActionProtocol.KEY_ID));
        }
        assertEquals(List.of(MicActions.PAUSE_AFTER, MicActions.SUSPEND, MicActions.KEEP_BACKGROUND,
                MicActions.DISCONNECT), ids.subList(ids.size() - 4, ids.size()));
        assertEquals("30", find(actions, MicActions.PAUSE_AFTER).getString(ActionProtocol.KEY_VALUE));
        assertTrue(find(actions, MicActions.SUSPEND).getBoolean(ActionProtocol.KEY_ON));
        assertTrue(find(actions, MicActions.KEEP_BACKGROUND).getBoolean(ActionProtocol.KEY_ON));

        assertEquals("60", runValue(MicActions.PAUSE_AFTER, "60").getString(ActionProtocol.KEY_VALUE));
        assertEquals("60", prefs.getString("list_background_pause", null));
        Bundle data = new Bundle();
        data.putString(ActionProtocol.KEY_ID, MicActions.SUSPEND);
        assertFalse(send(ActionProtocol.MSG_RUN, data).getBoolean(ActionProtocol.KEY_ON, true)); // flipped
        assertFalse(prefs.getBoolean("checkbox_suspend_at_screen_off", true));

        long before = changedBroadcasts();
        data = new Bundle();
        data.putString(ActionProtocol.KEY_ID, MicActions.KEEP_BACKGROUND);
        data.putBoolean(ActionProtocol.KEY_ON, false);
        assertFalse(send(ActionProtocol.MSG_RUN, data).getBoolean(ActionProtocol.KEY_ON, true));
        assertEquals(before + 1, changedBroadcasts()); // the rows that follow it re-list
        ArrayList<Bundle> after = list(3);
        assertFalse(find(after, MicActions.PAUSE_AFTER).getBoolean(ActionProtocol.KEY_ENABLED, true));
        assertFalse(find(after, MicActions.SUSPEND).getBoolean(ActionProtocol.KEY_ENABLED, true));
    }

    private void toolsUid(int uid) {
        PackageInfo tools = new PackageInfo();
        tools.packageName = Tools.PACKAGE;
        tools.applicationInfo = new ApplicationInfo();
        tools.applicationInfo.packageName = Tools.PACKAGE;
        tools.applicationInfo.uid = uid;
        shadowOf(app.getPackageManager()).installPackage(tools);
    }

    private void sendUnanswered(int what, Bundle data) throws Exception {
        Message message = Message.obtain(null, what);
        message.setData(data);
        message.replyTo = new Messenger(new Handler(Looper.getMainLooper(), m -> {
            replies.add(Message.obtain(m));
            return true;
        }));
        service.send(message);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(0, replies.size());
    }

    // New with retroid-client: the sender's uid is checked (the binding permission alone decided before)
    @Test
    public void anotherAppIsNeitherAnsweredNorObeyed() throws Exception {
        toolsUid(Process.myUid() + 1);
        Bundle data = new Bundle();
        data.putString(ActionProtocol.KEY_ID, MicActions.MIC);
        data.putBoolean(ActionProtocol.KEY_ON, true);
        sendUnanswered(ActionProtocol.MSG_RUN, data);
        sendUnanswered(ActionProtocol.MSG_LIST, new Bundle());
        assertFalse(MicSetting.isOn(app));
        assertEquals(0, heard.size());
    }

    @Test
    public void withoutRetroidToolsNoOneIsAnswered() throws Exception {
        shadowOf(app.getPackageManager()).removePackage(Tools.PACKAGE);
        sendUnanswered(ActionProtocol.MSG_LIST, new Bundle());
    }

    @Test
    public void aRunThatWantsNoReplyStillRuns() throws Exception {
        Message message = Message.obtain(null, ActionProtocol.MSG_RUN);
        Bundle data = new Bundle();
        data.putString(ActionProtocol.KEY_ID, MicActions.MIC);
        data.putBoolean(ActionProtocol.KEY_ON, true);
        message.setData(data);
        service.send(message);
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(MicSetting.isOn(app));
    }

    // Changed with retroid-client: an "on" that isn't a boolean counts as absent (before: as false). Retroid Tools
    // only sends booleans.
    @Test
    public void anOnThatIsNoBooleanFlips() throws Exception {
        Bundle data = new Bundle();
        data.putString(ActionProtocol.KEY_ID, MicActions.MIC);
        data.putString(ActionProtocol.KEY_ON, "yes");
        assertTrue(send(ActionProtocol.MSG_RUN, data).getBoolean(ActionProtocol.KEY_ON));
        assertTrue(MicSetting.isOn(app));
    }
}
