package com.limelight.golden;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Looper;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.ui.ConnectionWarning;
import com.limelight.ui.StreamNotice;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.util.Locale;

import local.retroid.client.protocol.NoticeStyle;

/** The in-stream messages with the notice style on, and the wording with it off (drawn as before by their callers). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class StreamMessagesGoldenTest {
    private final StringBuilder out = new StringBuilder();
    private FrameLayout root;

    private void idle(long ms) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    private void describe(View view, String indent) {
        out.append(indent).append(view.getClass().getSimpleName());
        if (view.getVisibility() != View.VISIBLE) {
            out.append(" gone\n");
            return;
        }
        if (view.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) view.getLayoutParams();
            out.append(String.format(Locale.ROOT, " gravity=%X margins=%d,%d", p.gravity, p.topMargin, p.rightMargin));
        }
        if (view.getBackground() instanceof GradientDrawable) {
            out.append(" corner=").append(((GradientDrawable) view.getBackground()).getCornerRadius());
        }
        if (view.getPaddingLeft() > 0) {
            out.append(" padding=").append(view.getPaddingLeft()).append(',').append(view.getPaddingTop());
        }
        if (view instanceof TextView) {
            text((TextView) view);
        }
        out.append('\n');
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                describe(((ViewGroup) view).getChildAt(i), indent + "  ");
            }
        }
    }

    private void text(TextView view) {
        out.append(String.format(Locale.ROOT, " colour=%08X size=%.0f \"%s\"", view.getCurrentTextColor(),
                view.getTextSize(), view.getText().toString().replace("\n", "\\n")));
        if (!(view.getText() instanceof Spanned)) {
            return;
        }
        Spanned spans = (Spanned) view.getText();
        for (ForegroundColorSpan s : spans.getSpans(0, spans.length(), ForegroundColorSpan.class)) {
            out.append(String.format(Locale.ROOT, " [%d-%d %08X]", spans.getSpanStart(s), spans.getSpanEnd(s),
                    s.getForegroundColor()));
        }
        for (AbsoluteSizeSpan s : spans.getSpans(0, spans.length(), AbsoluteSizeSpan.class)) {
            out.append(String.format(Locale.ROOT, " [%d-%d %dsp]", spans.getSpanStart(s), spans.getSpanEnd(s),
                    s.getSize()));
        }
    }

    private void step(String title) {
        out.append("## ").append(title).append('\n');
        for (int i = 0; i < root.getChildCount(); i++) {
            describe(root.getChildAt(i), "");
        }
    }

    private boolean firstVisible() {
        return root.getChildAt(0).getVisibility() == View.VISIBLE;
    }

    @Test
    public void messages() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        root = new FrameLayout(activity);
        activity.setContentView(root);
        NoticeStyle style = NoticeStyle.parse("enabled = true\n");

        out.append("## style off (Toasts and the old overlay)\n");
        for (int id : new int[] {R.string.mouse_emulation_on, R.string.mouse_emulation_off,
                R.string.slow_connection_msg, R.string.poor_connection_msg}) {
            out.append(activity.getString(id).replace("\n", "\\n")).append('\n');
        }

        StreamNotice notice = new StreamNotice(root);
        notice.showCard(style, "Ares ✓ Isolated session\n1920×1080 at 120 FPS · HEVC · NVENC\nNetwork latency 4 ms");
        idle(200);
        step("session information");
        idle(StreamNotice.CARD_MS - 300);
        out.append("visible before 4 s: ").append(firstVisible()).append('\n');
        idle(400);
        out.append("visible after 4 s: ").append(firstVisible()).append('\n');
        notice.show(style, activity.getString(R.string.notice_mouse_on), false);
        idle(200);
        step("mouse on");
        notice.show(style, activity.getString(R.string.notice_mouse_off), false);
        idle(200);
        step("mouse off");
        root.removeAllViews();

        ConnectionWarning warning = new ConnectionWarning(root);
        String title = activity.getString(R.string.notice_slow_connection);
        String advice = activity.getString(R.string.notice_reduce_bitrate);
        warning.show(style, title, advice);
        idle(200);
        step("warning");
        idle(ConnectionWarning.FULL_MS);
        idle(1000);
        step("warning after 3.5 s");
        warning.show(style, title, advice);
        out.append("stays small when reported again: ").append(warning.isSmall()).append('\n');
        warning.setHidden(true);
        step("in picture-in-picture");
        warning.setHidden(false);
        warning.clear();
        idle(300);
        step("connection good again");
        warning.show(style, activity.getString(R.string.notice_poor_connection), null);
        idle(200);
        step("poor, nothing to reduce");
        Golden.check("stream-messages", out.toString());
    }
}
