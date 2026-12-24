package com.limelight.stream;

import android.os.Handler;
import android.os.Looper;
import android.view.View;

import com.limelight.R;

import java.util.ArrayList;
import java.util.List;

/**
 * The launch screen's lift for one Game and its one stream. It keeps its own view: a recreated activity takes the
 * window over, so looking the view up later finds the next instance's launch screen. Main thread, but lift().
 */
public final class LaunchScreen {
    private static final int FADE_MS = 150;

    private final View curtain;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable lift = this::liftNow;
    private final List<Runnable> onceLifted = new ArrayList<>();
    private boolean lifting;
    private boolean over;

    public LaunchScreen(View curtain) {
        this.curtain = curtain;
    }

    /** Connected: with no picture at all for that long, the stream isn't left behind the screen. */
    public void streamStarted() {
        main.postDelayed(lift, LaunchCurtain.MAX_MS);
    }

    /** Any thread: the picture is the game's (LaunchCurtain). */
    public void lift() {
        main.post(lift);
    }

    /** The stream was suspended, lost or ended: its timer and late frames lift nothing any more. */
    public void streamOver() {
        over = true;
        main.removeCallbacks(lift);
        onceLifted.clear();
    }

    /** A dialog says why the stream ended: nothing on the screen behind it still waits or offers B. */
    public void failed() {
        for (int id : new int[] {R.id.launchCurtainRing, R.id.launchCurtainText}) {
            View view = curtain.findViewById(id);
            if (view != null) {
                view.setVisibility(View.GONE);
            }
        }
    }

    /** Runs {@code show} now, or as the screen lifts; not at all if the stream is over before. */
    public void onceLifted(Runnable show) {
        if (curtain.getVisibility() != View.VISIBLE || lifting) {
            show.run();
        } else if (!over) {
            onceLifted.add(show);
        }
    }

    private void liftNow() {
        if (over || lifting || curtain.getVisibility() != View.VISIBLE) {
            return;
        }
        lifting = true;
        main.removeCallbacks(lift);
        curtain.animate().alpha(0f).setDuration(FADE_MS).withEndAction(() -> curtain.setVisibility(View.GONE));
        for (Runnable show : onceLifted) {
            show.run();
        }
        onceLifted.clear();
    }
}
