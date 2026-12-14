package com.limelight.golden;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.sessions.StreamSession;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

import local.retroid.client.SessionAnnouncer;

/** The calls Athena's `stream` session makes on Retroid Tools' session provider, in order. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class SessionsGoldenTest {
    /** Retroid Tools' provider: records each call, answers ok with its token. */
    public static final class Recorder extends ContentProvider {
        static final List<String> calls = new ArrayList<>();
        private final Binder token = new Binder();

        @Override
        public Bundle call(String method, String arg, Bundle extras) {
            synchronized (calls) {
                calls.add(method + " " + arg + " " + Golden.render(extras));
                calls.notifyAll();
            }
            Bundle reply = new Bundle();
            reply.putBoolean("ok", true);
            reply.putBinder("token", token);
            return reply;
        }

        @Override public boolean onCreate() { return true; }
        @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
        @Override public String getType(Uri uri) { return null; }
        @Override public Uri insert(Uri uri, ContentValues values) { return null; }
        @Override public int delete(Uri uri, String s, String[] a) { return 0; }
        @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
    }

    private static void await(int count) throws InterruptedException {
        long end = System.currentTimeMillis() + 5000;
        synchronized (Recorder.calls) {
            while (Recorder.calls.size() < count && System.currentTimeMillis() < end) {
                Recorder.calls.wait(100);
            }
        }
    }

    @Test
    public void aStreamsSession() throws Exception {
        Robolectric.setupContentProvider(Recorder.class, "local.retroid.tools.sessions");
        SessionAnnouncer sessions = SessionAnnouncer.get(ApplicationProvider.getApplicationContext());
        sessions.set(StreamSession.ID, StreamSession.state(StreamSession.STARTING, "gilgamesh", "Portal 2", 120f, true,
                false, false));
        sessions.set(StreamSession.ID, StreamSession.state(StreamSession.ACTIVE, "gilgamesh", "Portal 2", 120f, true,
                false, false));
        sessions.set(StreamSession.ID, StreamSession.state(StreamSession.ACTIVE, "gilgamesh", "Portal 2", 120f, true,
                true, false));
        sessions.set(StreamSession.ID, StreamSession.state(StreamSession.PAUSED, "gilgamesh", "Portal 2", 120f, false,
                true, true));
        sessions.set(StreamSession.ID, StreamSession.state(StreamSession.SUSPENDED, null, "", 0, false, true, false));
        sessions.close(StreamSession.ID);
        sessions.close(StreamSession.ID); // nothing open: nothing sent
        sessions.set(StreamSession.ID, StreamSession.state(StreamSession.STARTING, "h",
                new String(new char[100]).replace('\0', 'x'), 59.94f, false, false, false));
        sessions.close(StreamSession.ID);
        await(8);
        Thread.sleep(200); // a ninth call would be wrong
        StringBuilder out = new StringBuilder();
        synchronized (Recorder.calls) {
            for (String call : Recorder.calls) {
                out.append(call).append('\n');
            }
        }
        Golden.check("sessions", out.toString());
    }
}
