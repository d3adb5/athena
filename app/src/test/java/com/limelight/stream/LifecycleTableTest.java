package com.limelight.stream;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

/**
 * Every life-cycle transition of Game (lifecycle-table.txt: scenario, step => effects | flags after it), run
 * against each adapter. The actual rendering goes to build/lifecycle-table.<adapter>.txt for a diff. A scenario
 * whose title ends in [legacy] or [lifecycle] runs against that adapter only: a behaviour changed since 8d19d962f.
 */
public class LifecycleTableTest {
    private static final int FROM_HISTORY = android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY;
    private static final String TABLE = "lifecycle-table.txt";

    @Test
    public void legacyGameMakesEveryTransitionOfTheTable() throws IOException {
        check("legacy", LegacyGame::new);
    }

    @Test
    public void streamLifecycleMakesTheSameTransitions() throws IOException {
        check("lifecycle", LifecycleGame::new);
    }

    static void check(String name, Supplier<LifecycleHarness> adapter) throws IOException {
        String expected = read();
        String actual = run(expected, name, adapter);
        File out = new File("build/lifecycle-table." + name + ".txt");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8)) {
            w.write(actual);
        }
        assertEquals(expected, actual);
    }

    private static String read() throws IOException {
        StringBuilder s = new StringBuilder();
        try (InputStream in = LifecycleTableTest.class.getResourceAsStream(TABLE);
             BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                s.append(line).append('\n');
            }
        }
        return s.toString();
    }

    // Replays the table's steps; comments, blank lines, titles and the other adapter's scenarios are kept as they are
    static String run(String table, String name, Supplier<LifecycleHarness> adapter) {
        StringBuilder out = new StringBuilder();
        LifecycleHarness game = null;
        boolean others = false;
        for (String line : table.split("\n", -1)) {
            if (line.startsWith("## ")) {
                game = adapter.get();
                others = line.endsWith("]") && !line.endsWith(" [" + name + "]");
            }
            if (others || line.startsWith("#") || line.trim().isEmpty()) {
                out.append(line).append('\n');
                continue;
            }
            String step = line.split("=>", 2)[0].trim();
            if (step.startsWith("set ")) {
                apply(game, step);
                out.append(step).append('\n');
                continue;
            }
            game.trace.clear();
            apply(game, step);
            out.append(step).append(" => ").append(String.join("; ", game.trace))
                    .append(" | ").append(game.flags()).append('\n');
        }
        // split(-1) adds one empty piece after the last newline
        return out.substring(0, out.length() - 1);
    }

    private static void apply(LifecycleHarness g, String step) {
        if (step.startsWith("set ")) {
            String[] p = step.split(" ");
            set(g, p[1], p[2]);
            return;
        }
        switch (step) {
            case "create": g.create(false); break;
            case "create continuing": g.create(true); break;
            case "create from card, restored": g.createFromCard(true, 0, 7); break;
            case "create from card, no state": g.createFromCard(false, FROM_HISTORY, 7); break;
            case "create reconnecting": g.createReconnecting(); break;
            case "reconnect timed out": g.reconnectTimedOut(); break;
            case "surface changed": g.surfaceChanged(); break;
            case "surface destroyed": g.surfaceDestroyed(); break;
            case "network ready": g.networkReady(); break;
            case "back key": g.backKey(); break;
            case "connected": g.connectionStarted(); break;
            case "terminated": g.connectionTerminated(false); break;
            case "terminated gracefully": g.connectionTerminated(true); break;
            case "stage failed": g.stageFailed(); break;
            case "stop": g.stop(); break;
            case "start": g.start(); break;
            case "resume": g.resume(); break;
            case "screen off": g.screenOffBroadcast(); break;
            case "pause timer": g.pauseTimer(); break;
            case "same stream launched": g.newIntent(true); break;
            case "other stream launched": g.newIntent(false); break;
            case "destroy": g.destroy(); break;
            case "disconnect": g.disconnect(); break;
            case "mic on": g.micSetting(true); break;
            case "mic off": g.micSetting(false); break;
            case "background setting on": g.backgroundSetting(true); break;
            case "background setting off": g.backgroundSetting(false); break;
            case "permission result": g.permissionResult(); break;
            case "display message": g.displayMessage("No running app"); break;
            case "notice": g.notice(); break;
            default: throw new IllegalArgumentException("Unknown step: " + step);
        }
    }

    private static void set(LifecycleHarness g, String name, String value) {
        try {
            Field f = LifecycleHarness.class.getDeclaredField(name);
            if (f.getType() == boolean.class) {
                f.setBoolean(g, Boolean.parseBoolean(value));
            } else {
                f.setInt(g, Integer.parseInt(value));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("Unknown condition: " + name, e);
        }
    }
}
