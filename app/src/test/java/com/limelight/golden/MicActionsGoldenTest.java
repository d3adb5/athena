package com.limelight.golden;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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

import com.limelight.Game;
import com.limelight.mic.MicActionsService;
import com.limelight.profiles.ProfilesManager;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Every LIST and RUN reply of Athena's shortcut actions, with the settings and broadcasts each RUN leaves. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class MicActionsGoldenTest {
    private static final String[] KEYS = {"checkbox_enable_microphone", "list_mic_echo_cancel",
            "list_mic_noise_suppress", "seekbar_mic_usb_boost", "list_microphone_device", "list_background_pause",
            "checkbox_suspend_at_screen_off", "checkbox_background_session"};

    private Application app;
    private SharedPreferences prefs;
    private Messenger service;
    private final List<Message> replies = new ArrayList<>();
    private final StringBuilder out = new StringBuilder();
    private int broadcastsSeen;

    @Before
    public void setUp() {
        app = ApplicationProvider.getApplicationContext();
        prefs = PreferenceManager.getDefaultSharedPreferences(app);
        prefs.edit().clear().commit();
        ProfilesManager.getInstance().setActive(null);
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO);
        // Retroid Tools, as the sender of every message (its uid)
        PackageInfo tools = new PackageInfo();
        tools.packageName = "local.retroid.tools";
        tools.applicationInfo = new ApplicationInfo();
        tools.applicationInfo.packageName = tools.packageName;
        tools.applicationInfo.uid = Process.myUid();
        shadowOf(app.getPackageManager()).installPackage(tools);
        service = new Messenger(Robolectric.setupService(MicActionsService.class).onBind(new Intent()));
    }

    @After
    public void tearDown() {
        Game.instance = null;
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
        if (replies.size() != 1) {
            return null;
        }
        Message reply = replies.remove(0);
        Bundle bundle = reply.getData();
        bundle.putInt("<what>", reply.what);
        return bundle;
    }

    private void list(String name, Integer version) throws Exception {
        Bundle data = new Bundle();
        if (version != null) {
            data.putInt("version", version);
        }
        Bundle reply = send(1, data);
        out.append("LIST ").append(name).append('\n');
        if (reply == null) {
            out.append("  no reply\n");
            return;
        }
        out.append("  what=").append(reply.getInt("<what>")).append('\n');
        reply.remove("<what>");
        List<?> actions = reply.getParcelableArrayList("actions", Bundle.class);
        reply.remove("actions");
        out.append("  other=").append(Golden.render(reply)).append('\n');
        for (Object action : actions) {
            out.append("  ").append(Golden.render(action)).append('\n');
        }
    }

    private void run(String name, String id, Object... extras) throws Exception {
        Bundle data = new Bundle();
        if (id != null) {
            data.putString("id", id);
        }
        data.putInt("version", 3);
        data.putBoolean("toast", true);
        data.putString("app", "rip.moth.cocoonshell.imago");
        for (int i = 0; i < extras.length; i += 2) {
            String key = (String) extras[i];
            Object value = extras[i + 1];
            if (value instanceof Boolean) {
                data.putBoolean(key, (Boolean) value);
            } else if (value instanceof Integer) {
                data.putInt(key, (Integer) value);
            } else {
                data.putString(key, (String) value);
            }
        }
        Bundle reply = send(2, data);
        out.append("RUN ").append(name).append('\n');
        out.append("  reply=").append(Golden.render(reply)).append('\n');
        TreeMap<String, Object> now = new TreeMap<>();
        for (String key : KEYS) {
            if (prefs.contains(key)) {
                now.put(key, prefs.getAll().get(key));
            }
        }
        out.append("  prefs=").append(now).append('\n');
        List<Intent> sent = shadowOf(app).getBroadcastIntents();
        for (Intent intent : sent.subList(broadcastsSeen, sent.size())) {
            out.append("  broadcast ").append(intent.getAction()).append(" to ").append(intent.getPackage())
                    .append(' ').append(Golden.render(intent.getExtras())).append('\n');
        }
        broadcastsSeen = sent.size();
    }

    private Game stream(boolean connected, boolean finishing) {
        Game game = mock(Game.class);
        game.connected = connected;
        when(game.isFinishing()).thenReturn(finishing);
        Game.instance = game;
        return game;
    }

    @Test
    public void listAndRun() throws Exception {
        list("no version", null);
        list("v1", 1);
        list("v2", 2);
        list("v3", 3);

        run("mic on", "mic", "on", true);
        run("mic on again", "mic", "on", true);
        run("mic flip", "mic");
        run("mic off", "mic", "on", false);
        run("echo webrtc", "mic.echo", "value", "webrtc");
        run("echo next", "mic.echo");
        run("echo unknown", "mic.echo", "value", "loud");
        run("echo not a string", "mic.echo", "value", 3);
        run("noise deepfilter", "mic.noise", "value", "deepfilter");
        run("noise next", "mic.noise");
        run("device default", "mic.device", "value", "0");
        run("device next", "mic.device");
        run("device unknown", "mic.device", "value", "5");
        run("boost 12", "mic.boost", "value", 12);
        run("boost 50", "mic.boost", "value", 50);
        run("boost -3", "mic.boost", "value", -3);
        run("boost none", "mic.boost");
        run("boost string", "mic.boost", "value", "12");
        run("pause 60", "stream.pause_after", "value", "60");
        run("pause next", "stream.pause_after");
        run("pause unknown", "stream.pause_after", "value", "45");
        run("suspend flip", "stream.suspend");
        run("suspend on", "stream.suspend", "on", true);
        run("keep off", "stream.keep_background", "on", false);
        list("v3 after the runs", 3);
        list("v2 after the runs", 2);
        run("keep flip", "stream.keep_background");
        run("disconnect, no stream", "stream.disconnect");
        run("unknown", "gone");
        run("no id", null);

        prefs.edit().putString("list_microphone_device", "7").commit();
        list("v3 device 7", 3);
        broadcastsSeen = shadowOf(app).getBroadcastIntents().size();

        stream(true, true);
        list("v3 finishing stream", 3);
        run("disconnect, finishing", "stream.disconnect");
        stream(false, false);
        run("disconnect, not connected", "stream.disconnect");
        Game game = stream(true, false);
        list("v3 live stream", 3);
        run("disconnect, live", "stream.disconnect");
        verify(game).disconnect();
        Game.instance = null;

        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO);
        prefs.edit().putBoolean("checkbox_enable_microphone", false).commit();
        broadcastsSeen = shadowOf(app).getBroadcastIntents().size();
        run("mic on without permission", "mic", "on", true);
        run("mic flip without permission", "mic");
        run("mic off without permission", "mic", "on", false);

        Golden.check("mic-actions", out.toString());
    }
}
