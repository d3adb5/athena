package com.limelight.look;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;

import com.limelight.R;
import com.limelight.menu.MenuItem;
import com.limelight.menu.MenuPage;
import com.limelight.menu.StreamMenu;

/** The stream's menu over a drawn picture, as it looks now. Its switches flip and its rows close it; no more. */
public final class LookPreview {
    private static final String[] NUMBERS = {"119.8", "4", "2.1", "48"};

    private LookPreview() {}

    public static StreamMenu show(Activity activity) {
        String game = activity.getString(R.string.look_preview_game);
        StreamMenu menu = new StreamMenu(activity, page(activity, game), game,
                activity.getString(R.string.stream_menu_streaming_from, activity.getString(R.string.look_preview_host)),
                () -> NUMBERS).behind(new Picture());
        menu.show();
        return menu;
    }

    private static MenuPage page(Activity activity, String game) {
        MenuPage page = new MenuPage(null);
        page.rounds.add(toggle(activity, R.drawable.ic_stream_menu_mic, R.string.stream_menu_microphone, true));
        page.rounds.add(toggle(activity, R.drawable.ic_stream_menu_stats, R.string.stream_menu_statistics, false));
        page.rounds.add(toggle(activity, R.drawable.ic_stream_menu_keyboard, R.string.stream_menu_keyboard, false));
        page.rounds.add(toggle(activity, R.drawable.ic_stream_menu_zoom, R.string.stream_menu_zoom, false));
        page.add(open(activity, R.drawable.ic_stream_menu_clipboard, R.string.stream_menu_clipboard,
                R.string.game_menu_upload_clipboard, R.string.game_menu_fetch_clipboard));
        page.add(open(activity, R.drawable.ic_stream_menu_keyboard, R.string.game_menu_send_keys,
                R.string.game_menu_send_keys_esc, R.string.game_menu_send_keys_f11,
                R.string.game_menu_send_keys_alt_f4));
        page.add(open(activity, R.drawable.ic_stream_menu_more, R.string.stream_menu_more,
                R.string.game_menu_rotate_screen, R.string.game_menu_task_manager));
        page.last.add(MenuItem.action(R.drawable.ic_stream_menu_disconnect,
                activity.getString(R.string.game_menu_disconnect), null)
                .note(activity.getString(R.string.stream_menu_disconnect_note)));
        page.last.add(MenuItem.question(R.drawable.ic_stream_menu_quit, activity.getString(R.string.stream_menu_quit),
                activity.getString(R.string.stream_menu_quit_question, game),
                activity.getString(R.string.stream_menu_quit_warning),
                activity.getString(R.string.stream_menu_quit_stay), activity.getString(R.string.stream_menu_quit_go),
                null));
        return page;
    }

    private static MenuItem toggle(Activity activity, int icon, int label, boolean on) {
        boolean[] state = {on};
        return MenuItem.toggle(icon, activity.getString(label), () -> state[0], () -> state[0] = !state[0]);
    }

    private static MenuItem open(Activity activity, int icon, int title, int... rows) {
        MenuPage page = new MenuPage(activity.getString(title));
        for (int row : rows) {
            page.add(MenuItem.action(icon, activity.getString(row), null));
        }
        return MenuItem.page(icon, page.title, page);
    }

    /** A lighthouse between hills: something light and something dark to look through. */
    private static final class Picture extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Shader sky;

        @Override
        protected void onBoundsChange(@NonNull Rect bounds) {
            sky = new LinearGradient(0, 0, 0, Math.max(1, bounds.height() * .7f), 0xFF4B6FA8, 0xFF9DB9DA,
                    Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            float w = getBounds().width();
            float h = getBounds().height();
            paint.setShader(sky);
            canvas.drawRect(getBounds(), paint);
            paint.setShader(null);
            hill(canvas, .42f * w, 1.08f * w, .46f * h, 1.54f * h, 0xFF3C7450);
            paint.setColor(0xFFE8E2D4);
            canvas.drawRect(.22f * w, .42f * h, .25f * w, .7f * h, paint);
            paint.setColor(0xFFB8503A);
            canvas.drawArc(.212f * w, .37f * h, .258f * w, .47f * h, 180, 180, true, paint);
            hill(canvas, -.08f * w, .5f * w, .62f * h, 1.38f * h, 0xFF4E8C63);
        }

        private void hill(Canvas canvas, float left, float right, float top, float bottom, int colour) {
            paint.setColor(colour);
            canvas.drawOval(left, top, right, bottom, paint);
        }

        @Override
        public void setAlpha(int alpha) {}

        @Override
        public void setColorFilter(ColorFilter filter) {}

        @Override
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }
}
