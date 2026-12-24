package com.limelight.ui;

import android.app.Activity;
import android.view.View;

import com.limelight.R;
import com.limelight.profiles.ProfilesManager;

/**
 * ShortcutTrampoline's black screen while it asks the host: the look of Game's launch screen (launch_curtain), which
 * follows it. The logo only comes with a wait, so a quick launch doesn't show it, black, and Game's again.
 */
public final class LaunchScreen {
    static final long LOGO_DELAY_MS = 800;
    private static final long LOGO_FADE_MS = 150;

    private final View[] logo;

    public LaunchScreen(Activity activity) {
        activity.setContentView(R.layout.launch_curtain);
        // As Game: no system bar comes and goes between the two
        activity.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        logo = new View[]{activity.findViewById(R.id.launchCurtainRing), activity.findViewById(R.id.launchCurtainLogo)};
        boolean wanted = ProfilesManager.getInstance().getOverlayingSharedPreferences(activity)
                .getBoolean("checkbox_launch_animation", true);
        for (View view : logo) {
            view.setVisibility(wanted ? View.VISIBLE : View.GONE);
            view.setAlpha(0f);
            view.animate().alpha(1f).setStartDelay(LOGO_DELAY_MS).setDuration(LOGO_FADE_MS);
        }
    }

    /** A dialog is up (an error, the running game's reminder): nothing turns behind it. */
    public void onFocus(boolean focused) {
        for (View view : logo) {
            if (view.getVisibility() != View.GONE) {
                view.setVisibility(focused ? View.VISIBLE : View.INVISIBLE);
            }
        }
    }
}
