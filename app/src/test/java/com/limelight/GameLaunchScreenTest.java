package com.limelight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Activity;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.widget.FrameLayout;

import com.limelight.binding.input.ControllerHandler;
import com.limelight.binding.input.capture.InputCaptureProvider;
import com.limelight.mic.StreamMicrophone;
import com.limelight.shadows.ShadowMoonBridge;
import com.limelight.stream.LaunchScreen;
import com.limelight.stream.StreamLifecycle;
import com.limelight.suspend.ResumeWait;
import com.limelight.suspend.StartQuestion;
import com.limelight.ui.StreamView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Game's side of the launch screen. Keys go to the stream's view before the activity: its question and its wait must
 *  get them from there. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class GameLaunchScreenTest {
    private final List<String> did = new ArrayList<>();
    private Game game;
    private ResumeWait wait;
    private StreamView view;

    @Before
    public void setUp() {
        game = Robolectric.buildActivity(Game.class).get(); // not created: only its key handling runs
        wait = mock(ResumeWait.class);
        ReflectionHelpers.setField(game, "resumeWait", wait);
        Activity shown = Robolectric.buildActivity(Activity.class).setup().get();
        view = new StreamView(shown);
        view.setInputCallbacks(game);
    }

    private void press(int key) {
        long now = SystemClock.uptimeMillis();
        assertTrue(view.onKeyPreIme(key, new KeyEvent(now, now, KeyEvent.ACTION_DOWN, key, 0)));
        assertTrue(view.onKeyPreIme(key, new KeyEvent(now, now, KeyEvent.ACTION_UP, key, 0)));
    }

    private void ask() {
        StartQuestion question = new StartQuestion(new FrameLayout(view.getContext()), "title", "line",
                () -> did.add("close"), () -> did.add("start"));
        question.show();
        ReflectionHelpers.setField(game, "startQuestion", question);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
    }

    @Test
    public void theQuestionGetsRightAndA() {
        ask();
        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        press(KeyEvent.KEYCODE_BUTTON_A);
        assertEquals("[start]", did.toString());
    }

    @Test
    public void theQuestionGetsB() {
        ask();
        press(KeyEvent.KEYCODE_BUTTON_B);
        assertEquals("[close]", did.toString());
    }

    @Test
    public void theWaitGetsB() {
        when(wait.takesKey(any())).thenReturn(true);
        press(KeyEvent.KEYCODE_BUTTON_B);
        verify(wait, times(2)).takesKey(any());
    }

    @Test
    public void aReconnectGivenUpLosesItsHintBeforeTheDialog() {
        LaunchScreen screen = mock(LaunchScreen.class);
        StreamLifecycle lifecycle = mock(StreamLifecycle.class);
        when(lifecycle.connectionLost()).thenReturn(List.of(StreamLifecycle.Effect.CONTINUE)); // it ends
        ReflectionHelpers.setField(game, "launchScreen", screen);
        ReflectionHelpers.setField(game, "lifecycle", lifecycle);
        ReflectionHelpers.setField(game, "microphone", mock(StreamMicrophone.class));
        ReflectionHelpers.setField(game, "controllerHandler", mock(ControllerHandler.class));
        ReflectionHelpers.setField(game, "inputCaptureProvider", mock(InputCaptureProvider.class));
        ShadowDialog.reset();

        game.connectionTerminated(-1);
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        verify(screen).failed();
        assertTrue(ShadowDialog.getLatestDialog().isShowing());
    }

    @Test
    public void aStoppedStreamsLaunchScreenIsOver() {
        LaunchScreen screen = mock(LaunchScreen.class);
        ReflectionHelpers.setField(game, "launchScreen", screen);
        ReflectionHelpers.setField(game, "microphone", mock(StreamMicrophone.class));
        ReflectionHelpers.setField(game, "lifecycle", mock(StreamLifecycle.class));
        ReflectionHelpers.callInstanceMethod(game, "stopConnection");
        verify(screen).streamOver();
    }
}
