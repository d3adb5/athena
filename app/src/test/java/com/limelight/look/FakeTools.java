package com.limelight.look;

import android.app.Application;
import android.content.Context;

import java.util.ArrayList;
import java.util.List;

import local.retroid.client.PanelLookClient;
import local.retroid.client.protocol.PanelLook;

/** A Retroid Tools for the tests: what it is, what it answers, and when. */
public final class FakeTools implements Looks.Source {
    public PanelLookClient.Peer peer = PanelLookClient.Peer.READY;
    /** Null: the call fails. */
    public PanelLook answer = PanelLook.parse(LookTest.PANEL);
    /** The call throws. */
    public boolean broken;
    public int asked;
    private final List<Runnable> waiting = new ArrayList<>();

    public static FakeTools install(Application app) {
        FakeTools tools = new FakeTools();
        tools.start(app);
        return tools;
    }

    /** As the process starts. */
    void start(Application app) {
        waiting.clear();
        Looks.install(app, this, waiting::add);
    }

    /** The worker gets to run; the main thread hears of it when it is idle. */
    public void work() {
        List<Runnable> now = new ArrayList<>(waiting);
        waiting.clear();
        now.forEach(Runnable::run);
    }

    @Override
    public PanelLookClient.Peer peer(Context context) {
        return peer;
    }

    @Override
    public PanelLook read(Context context) {
        asked++;
        if (broken) {
            throw new IllegalStateException("broken");
        }
        return answer;
    }
}
