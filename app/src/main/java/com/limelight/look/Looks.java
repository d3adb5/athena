package com.limelight.look;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.PreferenceManager;

import com.limelight.AppView;
import com.limelight.Game;
import com.limelight.LimeLog;
import com.limelight.PcView;
import com.limelight.preferences.StreamSettings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import local.retroid.client.PanelLookClient;
import local.retroid.client.protocol.PanelLook;

/**
 * The look in force. While following, Retroid Tools is asked off the main thread as a list, the settings or a stream
 * comes to the front (it has no change signal, and nothing polls). Nothing waits for its answer: the last one counts
 * until then, Athena's own look if there never was one. Main thread, but for {@link #now()}.
 */
public final class Looks {
    public static final String FOLLOW = "look_follow";
    private static final String PREFIX = "look_";
    private static final String STORE = "panel_look"; // the last answer, for the next start
    private static final String ANSWER = "answer";
    private static final long STALLED_MS = 15_000; // a question unanswered this long no longer holds up the next

    public interface Listener {
        void lookChanged(Look look);
    }

    /** Asks Retroid Tools; replaced in tests. */
    interface Source {
        PanelLookClient.Peer peer(Context context);

        PanelLook read(Context context);
    }

    private static final Source TOOLS = new Source() {
        @Override
        public PanelLookClient.Peer peer(Context context) {
            return PanelLookClient.peer(context);
        }

        @Override
        public PanelLook read(Context context) {
            return PanelLookClient.read(context);
        }
    };

    private static volatile Look now = Look.BUILT_IN;
    private static Looks current;

    private final Application app;
    private final SharedPreferences prefs;
    private final SharedPreferences store;
    private final Source source;
    private final Executor worker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    // Kept here: SharedPreferences holds its listeners weakly
    private final SharedPreferences.OnSharedPreferenceChangeListener saved = (changed, key) -> saved(key);
    private PanelLookClient.Peer peer = PanelLookClient.Peer.ABSENT;
    private PanelLook answer;
    private boolean asking;
    private long askedAt;
    private LookRow triedRow;
    private int tried;

    private Looks(Application app, Source source, Executor worker) {
        this.app = app;
        this.source = source;
        this.worker = worker;
        prefs = PreferenceManager.getDefaultSharedPreferences(app);
        store = app.getSharedPreferences(STORE, Context.MODE_PRIVATE);
        String last = store.getString(ANSWER, null);
        answer = last == null ? null : PanelLook.parse(last);
        if (follows()) {
            peer = source.peer(app);
        }
        prefs.registerOnSharedPreferenceChangeListener(saved);
    }

    /** From the application's onCreate. */
    public static void install(Application app) {
        install(app, TOOLS, run -> new Thread(run, "PanelLook").start());
        Front front = new Front(app.getResources().getConfiguration().uiMode);
        app.registerActivityLifecycleCallbacks(front);
        app.registerComponentCallbacks(front);
    }

    static void install(Application app, Source source, Executor worker) {
        if (current != null) {
            current.prefs.unregisterOnSharedPreferenceChangeListener(current.saved);
        }
        current = new Looks(app, source, worker);
        now = current.resolve();
    }

    public static Look now() {
        return now;
    }

    /** Until {@code owner} is destroyed. */
    public static void listen(LifecycleOwner owner, Listener listener) {
        Looks looks = current;
        if (looks == null) {
            return;
        }
        looks.listeners.add(listener);
        owner.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onDestroy(@NonNull LifecycleOwner gone) {
                looks.listeners.remove(listener);
            }
        });
    }

    /** Which Retroid Tools there was when last looked. */
    public static PanelLookClient.Peer peer() {
        return current == null ? PanelLookClient.Peer.ABSENT : current.peer;
    }

    /** Retroid Tools may have come, gone or been updated. */
    public static void lookForTools() {
        if (current != null) {
            current.peer = current.source.peer(current.app);
            current.update();
        }
    }

    /** Shows {@code colour} for {@code row} without saving it; row null: what is saved again. */
    public static void attempt(@Nullable LookRow row, int colour) {
        if (current != null) {
            current.triedRow = row;
            current.tried = colour;
            current.update();
        }
    }

    /** A colour shows that isn't saved. */
    public static boolean attempting() {
        return current != null && current.triedRow != null;
    }

    /** Asks again, if following. */
    static void refresh() {
        if (current != null) {
            current.ask();
        }
    }

    private boolean follows() {
        return prefs.getBoolean(FOLLOW, false);
    }

    private void saved(String key) {
        if (key == null || key.startsWith(PREFIX)) {
            if (key == null || key.equals(FOLLOW)) {
                if (follows()) {
                    peer = source.peer(app);
                }
                ask();
            }
            update();
        }
    }

    private void ask() {
        long at = SystemClock.elapsedRealtime();
        if (!follows() || asking && at - askedAt < STALLED_MS) {
            return;
        }
        asking = true;
        askedAt = at;
        PanelLookClient.Peer known = peer;
        worker.execute(() -> {
            PanelLookClient.Peer there = known;
            PanelLook read = null;
            try {
                there = source.peer(app);
                read = there == PanelLookClient.Peer.READY ? source.read(app) : null;
            } catch (RuntimeException e) {
                LimeLog.warning("Look: " + e); // never the app's end: it only looks as before
            }
            PanelLookClient.Peer found = there;
            PanelLook got = read;
            main.post(() -> answered(found, got));
        });
    }

    private void answered(PanelLookClient.Peer there, PanelLook read) {
        asking = false;
        peer = there;
        if (read != null) {
            answer = read;
            store.edit().putString(ANSWER, read.format()).apply();
        } else if (there == PanelLookClient.Peer.READY) {
            LimeLog.warning("Look: Retroid Tools didn't answer, " + (answer == null ? "own look" : "last answer kept"));
        }
        update();
    }

    private Look resolve() {
        Map<String, Object> values = new HashMap<>(prefs.getAll());
        if (triedRow != null) {
            values.put(triedRow.key, LookRow.hex(tried));
        }
        boolean following = follows() && peer == PanelLookClient.Peer.READY;
        return Look.resolve(values, following ? answer : null);
    }

    private void update() {
        Look next = resolve();
        if (!next.equals(now)) {
            now = next;
            for (Listener listener : new ArrayList<>(listeners)) {
                listener.lookChanged(next);
            }
        }
    }

    /** What the look needs from every activity, without a hook in each. */
    private static final class Front implements Application.ActivityLifecycleCallbacks, ComponentCallbacks {
        // Retroid Tools hears of light or dark at about the same time as Athena
        private static final long THEME_MS = 500;

        private final Handler main = new Handler(Looper.getMainLooper());
        private int uiMode;
        private Activity shown;

        Front(int uiMode) {
            this.uiMode = uiMode;
        }

        @Override
        public void onConfigurationChanged(@NonNull Configuration config) {
            boolean other = ((config.uiMode ^ uiMode) & Configuration.UI_MODE_NIGHT_MASK) != 0;
            uiMode = config.uiMode;
            if (other && shown != null) {
                main.postDelayed(Looks::refresh, THEME_MS);
            }
        }

        @Override
        public void onLowMemory() {}

        @Override
        public void onActivityCreated(@NonNull Activity activity, Bundle state) {
            if (activity instanceof FragmentActivity) {
                ((FragmentActivity) activity).getSupportFragmentManager()
                        .registerFragmentLifecycleCallbacks(new DialogLook.OfFragments(), true);
            }
        }

        @Override
        public void onActivityResumed(@NonNull Activity activity) {
            if (activity instanceof PcView || activity instanceof AppView || activity instanceof StreamSettings
                    || activity instanceof Game) {
                shown = activity;
                refresh();
            }
        }

        @Override
        public void onActivityStarted(@NonNull Activity activity) {}

        @Override
        public void onActivityPaused(@NonNull Activity activity) {
            if (shown == activity) {
                shown = null;
            }
        }

        @Override
        public void onActivityStopped(@NonNull Activity activity) {}

        @Override
        public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) {}

        @Override
        public void onActivityDestroyed(@NonNull Activity activity) {}
    }
}
