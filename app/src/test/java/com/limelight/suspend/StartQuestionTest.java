package com.limelight.suspend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.os.SystemClock;
import android.view.KeyEvent;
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
public class StartQuestionTest {
    private final List<String> did = new ArrayList<>();
    private FrameLayout curtain;

    @Before
    public void setUp() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        curtain = new FrameLayout(activity);
        activity.setContentView(curtain);
        idle();
    }

    private static void idle() {
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
    }

    private StartQuestion ask(boolean gone) {
        StartQuestion question = new StartQuestion(curtain, "title", "line", () -> did.add("close"),
                gone ? () -> did.add("start") : null);
        question.show();
        idle();
        return question;
    }

    private static boolean press(StartQuestion question, int key) {
        long now = SystemClock.uptimeMillis();
        question.takesKey(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, key, 0));
        return question.takesKey(new KeyEvent(now, now, KeyEvent.ACTION_UP, key, 0));
    }

    private void texts(View view, List<String> into) {
        if (view instanceof TextView) {
            into.add(((TextView) view).getText().toString());
        } else if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                texts(((ViewGroup) view).getChildAt(i), into);
            }
        }
    }

    private List<String> shown() {
        List<String> into = new ArrayList<>();
        texts(curtain, into);
        return into;
    }

    @Test
    public void focusStartsOnCloseSoAStrayAStartsNothing() {
        StartQuestion question = ask(true);
        assertEquals(0, question.focused());
        assertEquals(curtain.getContext().getString(R.string.start_it), shown().get(3));
        press(question, KeyEvent.KEYCODE_BUTTON_A);
        assertEquals("close", did.get(0));
    }

    @Test
    public void rightThenAStarts_once() {
        StartQuestion question = ask(true);
        press(question, KeyEvent.KEYCODE_DPAD_RIGHT);
        press(question, KeyEvent.KEYCODE_BUTTON_A);
        press(question, KeyEvent.KEYCODE_BUTTON_A);
        assertEquals("[start]", did.toString());
    }

    @Test
    public void bCloses() {
        StartQuestion question = ask(true);
        press(question, KeyEvent.KEYCODE_DPAD_RIGHT);
        press(question, KeyEvent.KEYCODE_BUTTON_B);
        assertEquals("[close]", did.toString());
    }

    @Test
    public void aButtonHeldFromBeforeDoesNothing() {
        long before = SystemClock.uptimeMillis();
        idle();
        StartQuestion question = ask(true);
        question.takesKey(new KeyEvent(before, before, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_A, 0));
        assertTrue(did.isEmpty());
    }

    @Test
    public void anotherGameRunningOffersNoStart() {
        StartQuestion question = ask(false);
        assertEquals(3, shown().size());
        press(question, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(0, question.focused());
        assertFalse(question.takesKey(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)));
    }
}
