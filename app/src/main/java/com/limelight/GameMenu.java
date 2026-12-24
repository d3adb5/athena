package com.limelight;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.SystemClock;
import android.text.TextUtils;
import android.widget.Toast;

import com.limelight.binding.input.GameInputDevice;
import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.binding.video.StreamStats;
import com.limelight.grid.assets.DiskAssetLoader;
import com.limelight.menu.MenuItem;
import com.limelight.menu.MenuPage;
import com.limelight.menu.MenuStatus;
import com.limelight.menu.StreamMenu;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.utils.KeyConfigHelper;
import com.limelight.utils.KeyMapper;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Provide options for ongoing Game Stream.
 * <p>
 * Shown on back action in game activity.
 */
public class GameMenu implements Game.GameMenuCallbacks {

    public static final long KEY_UP_DELAY = 25;
    private static final long TEST_GAME_FOCUS_DELAY = 10;
    private static final int PICTURE_PX = 96; // at least; the header's picture is 32 dp

    public static final String PREF_NAME = "specialPrefs"; // SharedPreferences的名称

    public static final String KEY_NAME = "special_key"; // 要保存的键名称

    public static class MenuOption {
        private final String label;
        private final boolean withGameFocus;
        private final Runnable runnable;
        // Not null: a switch, which shows its state and leaves the menu open
        private MenuItem.State state;

        public MenuOption(String label, boolean withGameFocus, Runnable runnable) {
            this.label = label;
            this.withGameFocus = withGameFocus;
            this.runnable = runnable;
        }

        public MenuOption(String label, Runnable runnable) {
            this(label, false, runnable);
        }

        public MenuOption(String label, MenuItem.State state, Runnable runnable) {
            this(label, false, runnable);
            this.state = state;
        }
    }

    private final Game game;
    private final Context dialogScreenContext;

    private StreamMenu menu;

    public GameMenu(Game game, Context dialogScreenContext) {
        this.game = game;
        this.dialogScreenContext = dialogScreenContext;
    }

    public GameMenu(Game game) {
        this.game = game;
        this.dialogScreenContext = game;
    }

    private String getString(int id) {
        return game.getResources().getString(id);
    }


    private void sendKeys(short[] keys) {
        game.sendKeys(keys);
    }

    private void runWithGameFocus(Runnable runnable) {
        // Ensure that the Game activity is still active (not finished)
        if (game.isFinishing()) {
            return;
        }
        // Check if the game window has focus again, if not try again after delay
        if (!game.hasWindowFocus() && dialogScreenContext instanceof Game) {
            new Handler().postDelayed(() -> runWithGameFocus(runnable), TEST_GAME_FOCUS_DELAY);
            return;
        }
        // Game Activity has focus, run runnable
        runnable.run();
    }

    private void run(MenuOption option) {
        if (option.runnable == null) {
            return;
        }

        if (option.withGameFocus) {
            runWithGameFocus(option.runnable);
        } else {
            option.runnable.run();
        }
    }

    private MenuItem item(int icon, MenuOption option) {
        return option.state != null ? MenuItem.toggle(icon, option.label, option.state, option.runnable)
                : MenuItem.action(icon, option.label, () -> run(option));
    }

    private MenuItem item(int icon, int label, boolean withGameFocus, Runnable runnable) {
        return item(icon, new MenuOption(getString(label), withGameFocus, runnable));
    }

    private MenuItem toggle(int icon, int label, MenuItem.State state, Runnable runnable) {
        return item(icon, new MenuOption(getString(label), state, runnable));
    }

    /** A page's row, unless there is nothing on it. */
    private void addPage(MenuPage to, int icon, MenuPage page) {
        if (!page.isEmpty()) {
            to.add(MenuItem.page(icon, page.title, page));
        }
    }

    private MenuPage specialKeys() {
        List<MenuOption> options = new ArrayList<>();

        if(!PreferenceConfiguration.readPreferences(game).disableDefaultExtraKeys){
            options.add(new MenuOption(getString(R.string.game_menu_send_keys_esc),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_ESCAPE})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_f11),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_F11})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_f4),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_F4})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_enter),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_RETURN})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_v),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_V})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_d),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_D})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_g),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_G})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_tab),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_TAB})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_shift_tab),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_TAB})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_shift_left),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_LEFT})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_shift_f1),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL,KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_F1})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_shift_f12),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL,KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_F12})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_b),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_B})));
        }

        // Import custom shortcuts
        SharedPreferences preferences = game.getSharedPreferences(PREF_NAME, Activity.MODE_PRIVATE);
        String value = preferences.getString(KEY_NAME,"");

        if(!TextUtils.isEmpty(value)){
            try {
                KeyConfigHelper.ShortcutFile shortcutFile = KeyConfigHelper.parseShortcutFile(value);
                if (shortcutFile != null && shortcutFile.data != null && !shortcutFile.data.isEmpty()) {
                    List<KeyConfigHelper.Shortcut> data = shortcutFile.data;
                    for (KeyConfigHelper.Shortcut sc : data) {
                        List<String> keys = sc.keys;
                        short[] keyCodes = new short[keys.size()];

                        for (int i = 0; i < keys.size(); i++) {
                            String code = keys.get(i);
                            int keycode;

                            if (code.startsWith("0x")) {               // literal hex value
                                keycode = Integer.parseInt(code.substring(2), 16);
                            } else if (code.startsWith("VK_")) {       // symbolic constant in KeyMapper
                                Field field = KeyMapper.class.getDeclaredField(code);
                                keycode = field.getInt(null);
                            } else {                                   // unsupported
                                throw new IllegalArgumentException("Unknown key code: " + code);
                            }
                            keyCodes[i] = (short) keycode;
                        }

                        // Whatever MenuOption looks like in your project
                        MenuOption option = new MenuOption(sc.name, () -> sendKeys(keyCodes));
                        options.add(option);
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
                Toast.makeText(game,getString(R.string.wrong_import_format),Toast.LENGTH_SHORT).show();
            }
        }

        MenuPage page = new MenuPage(getString(R.string.game_menu_send_keys));
        for (MenuOption option : options) {
            page.add(item(R.drawable.ic_stream_menu_keyboard, option));
        }
        return page;
    }

    private MenuPage clipboard() {
        return new MenuPage(getString(R.string.stream_menu_clipboard))
                .add(item(R.drawable.ic_stream_menu_clipboard, R.string.game_menu_upload_clipboard, true,
                        () -> game.sendClipboard(true)))
                .add(item(R.drawable.ic_stream_menu_clipboard, R.string.game_menu_fetch_clipboard, true,
                        () -> game.getClipboard(0)));
    }

    private MenuPage serverCommands() {
        MenuPage page = new MenuPage(getString(R.string.game_menu_server_cmd));
        List<String> commands = game.getServerCmds();
        for (int i = 0; commands != null && i < commands.size(); i++) {
            final int index = i;
            page.add(item(R.drawable.ic_stream_menu_command, new MenuOption(commands.get(i), true,
                    () -> game.sendExecServerCmd(index))));
        }
        return page;
    }

    private MenuPage touchModes() {
        String[] names = game.getResources().getStringArray(R.array.stream_menu_touch_modes);
        String[] notes = game.getResources().getStringArray(R.array.stream_menu_touch_mode_notes);
        MenuPage page = new MenuPage(getString(R.string.stream_menu_touch_mode));
        for (int i = 0; i < names.length; i++) {
            final int mode = i;
            // As Game.selectMouseMode: touchpad or nothing on an external display
            if (!game.isOnExternalDisplay() || (mode >= 2 && mode <= 4)) {
                page.add(MenuItem.choice(R.drawable.ic_stream_menu_mouse, names[i], () -> game.getMouseMode() == mode,
                        () -> game.setMouseMode(mode)).note(TextUtils.isEmpty(notes[i]) ? null : notes[i]));
            }
        }
        return page.add(toggle(R.drawable.ic_stream_menu_mouse, R.string.stream_menu_local_cursor,
                game::isLocalCursorShown, game::toggleMouseLocalCursor)
                .note(getString(R.string.stream_menu_local_cursor_note)));
    }

    private MenuPage more(GameInputDevice device) {
        MenuPage page = new MenuPage(getString(R.string.stream_menu_more));
        if (game.allowChangeMouseMode) {
            String[] names = game.getResources().getStringArray(R.array.stream_menu_touch_modes);
            MenuPage modes = touchModes();
            page.add(MenuItem.page(R.drawable.ic_stream_menu_mouse, modes.title, modes).value(() -> {
                int mode = game.getMouseMode();
                return mode >= 0 && mode < names.length ? names[mode] : "";
            }));
        }
        if (device != null) {
            for (MenuOption option : device.getGameMenuOptions()) {
                page.add(item(R.drawable.ic_stream_menu_pad, option));
            }
        }
        page.add(toggle(R.drawable.ic_stream_menu_touch, R.string.stream_menu_floating_button,
                game::isFloatingButtonShown, game::toggleFloatingButtonVisibility));
        page.add(toggle(R.drawable.ic_stream_menu_touch, R.string.stream_menu_touch_sensitivity,
                game::isTouchSensitivityOn, game::switchTouchSensitivity));
        if (dialogScreenContext == game) {
            page.add(item(R.drawable.ic_stream_menu_rotate, R.string.game_menu_rotate_screen, true,
                    game::rotateScreen));
        }
        return page.add(item(R.drawable.ic_stream_menu_stats, R.string.game_menu_task_manager, true,
                () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LSHIFT,
                        KeyboardTranslator.VK_ESCAPE})));
    }

    MenuPage firstPage(GameInputDevice device) {
        MenuPage page = new MenuPage(null);
        page.rounds.add(toggle(R.drawable.ic_stream_menu_mic, R.string.stream_menu_microphone,
                game::isMicrophoneOn, game::toggleMicrophone));
        page.rounds.add(toggle(R.drawable.ic_stream_menu_stats, R.string.stream_menu_statistics,
                game::isHudShown, game::toggleHUD));
        page.rounds.add(item(R.drawable.ic_stream_menu_keyboard, R.string.stream_menu_keyboard, true,
                game::toggleKeyboard));
        page.rounds.add(toggle(R.drawable.ic_stream_menu_zoom, R.string.stream_menu_zoom,
                game::isZoomModeEnabled, game::toggleZoomMode));

        addPage(page, R.drawable.ic_stream_menu_clipboard, clipboard());
        addPage(page, R.drawable.ic_stream_menu_keyboard, specialKeys());
        addPage(page, R.drawable.ic_stream_menu_command, serverCommands());
        addPage(page, R.drawable.ic_stream_menu_more, more(device));

        page.last.add(item(R.drawable.ic_stream_menu_disconnect, R.string.game_menu_disconnect, false,
                game::disconnect).note(getString(R.string.stream_menu_disconnect_note)));
        String name = game.getAppName();
        page.last.add(MenuItem.question(R.drawable.ic_stream_menu_quit, getString(R.string.stream_menu_quit),
                name != null ? game.getString(R.string.stream_menu_quit_question, name)
                        : getString(R.string.stream_menu_quit_question_no_name),
                getString(R.string.stream_menu_quit_warning), getString(R.string.stream_menu_quit_stay),
                getString(R.string.stream_menu_quit_go), game::quitNow));
        return page;
    }

    public void showMenu(GameInputDevice device) {
        if (isMenuOpen() || game.isFinishing()) {
            return;
        }
        hideMenu(); // one still sliding out

        String name = game.getAppName();
        String host = game.getPcName();
        String from = host != null ? game.getString(R.string.stream_menu_streaming_from, host) : null;
        StreamMenu opened = new StreamMenu(dialogScreenContext, firstPage(device != null ? device : game.firstPad()),
                name != null ? name : getString(R.string.app_label), from, () -> {
            StreamStats stats = game.getStreamStats();
            return MenuStatus.numbers(Locale.getDefault(), stats,
                    stats != null ? MoonBridge.getEstimatedRttInfo() : -1, SystemClock.uptimeMillis());
        });
        menu = opened;
        opened.show();
        loadPicture(game.getBoxArt(), opened);
    }

    private void loadPicture(File file, StreamMenu into) {
        if (file == null) {
            return;
        }
        new Thread(() -> {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), options);
            options.inSampleSize = DiskAssetLoader.calculateInSampleSize(options, PICTURE_PX, PICTURE_PX);
            options.inJustDecodeBounds = false;
            Bitmap picture = BitmapFactory.decodeFile(file.getPath(), options);
            if (picture != null) {
                game.runOnUiThread(() -> into.setPicture(picture));
            }
        }).start();
    }

    @Override
    public void hideMenu() {
        if (menu != null) {
            menu.drop();
        }
        menu = null;
    }

    @Override
    public boolean isMenuOpen() {
        return menu != null && menu.isOpen();
    }
}
