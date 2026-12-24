package com.limelight.stream;

import static org.junit.Assert.assertEquals;

import android.app.Activity;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.limelight.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class LaunchScreenTest {
    private final List<String> did = new ArrayList<>();
    private Activity activity;
    private View curtain;
    private LaunchScreen screen;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        curtain = newCurtain();
        screen = new LaunchScreen(curtain);
    }

    // As a recreate() does: the window stays, the next instance's launch screen has the same id
    private View newCurtain() {
        View view = new FrameLayout(activity);
        view.setId(R.id.launchCurtain);
        activity.setContentView(view);
        return view;
    }

    private static void pass(long ms) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    @Test
    public void liftsOnThePicture() {
        screen.streamStarted();
        screen.lift();
        pass(500);
        assertEquals(View.GONE, curtain.getVisibility());
    }

    @Test
    public void liftsInTheEndWithoutAPicture() {
        screen.streamStarted();
        pass(LaunchCurtain.MAX_MS - 1000);
        assertEquals(View.VISIBLE, curtain.getVisibility());
        pass(2000);
        assertEquals(View.GONE, curtain.getVisibility());
    }

    @Test
    public void anEndedStreamLiftsNothing() {
        screen.streamStarted();
        pass(10_000);
        screen.streamOver();
        screen.lift(); // a late frame
        pass(LaunchCurtain.MAX_MS);
        assertEquals(View.VISIBLE, curtain.getVisibility());
    }

    @Test
    public void neverLiftsTheNextInstancesScreen() {
        screen.streamStarted();
        View next = newCurtain();
        pass(LaunchCurtain.MAX_MS + 1000);
        assertEquals(View.VISIBLE, next.getVisibility());
        assertEquals(1f, next.getAlpha(), 0f);
    }

    @Test
    public void behindAFailuresDialogNothingWaitsOrOffersB() {
        ViewGroup group = (ViewGroup) curtain;
        View ring = new View(activity);
        ring.setId(R.id.launchCurtainRing);
        View text = new TextView(activity);
        text.setId(R.id.launchCurtainText);
        group.addView(ring);
        group.addView(text);
        screen.failed();
        assertEquals(View.GONE, ring.getVisibility());
        assertEquals(View.GONE, text.getVisibility());
        assertEquals(View.VISIBLE, curtain.getVisibility()); // the black stays under the dialog
    }

    @Test
    public void whatLiesUnderItWaitsForTheLift() {
        screen.onceLifted(() -> did.add("info"));
        pass(7000);
        assertEquals("[]", did.toString());
        screen.lift();
        pass(500);
        assertEquals("[info]", did.toString());
        screen.onceLifted(() -> did.add("later"));
        assertEquals("[info, later]", did.toString());
    }

    @Test
    public void withoutTheScreenItShowsAtOnce() {
        curtain.setVisibility(View.GONE);
        screen.onceLifted(() -> did.add("info"));
        assertEquals("[info]", did.toString());
    }
}
