package com.limelight.lists;

import android.animation.AnimatorInflater;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.content.res.ColorStateList;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.look.Look;
import com.limelight.look.Looks;
import com.limelight.menu.MenuLook;

/** The look on a tile of the host or game list; its layout has the built-in one. Sizes, corners, pictures stay. */
public final class TileLook {
    private static final int[] FOCUSED = {android.R.attr.state_selected};

    private TileLook() {}

    /** The line under a host's name: {@code own}, or the look's. */
    public static int hint(int own) {
        Look look = Looks.now();
        return look.styled ? look.text2 : own;
    }

    /** After the adapter filled it. */
    public static void paint(View tile) {
        Look look = Looks.now();
        Object painted = tile.getTag(R.id.tile_look);
        if (painted == look || painted == null && !look.styled) {
            return;
        }
        tile.setTag(R.id.tile_look, look);
        View picture = tile.findViewById(R.id.grid_image_layout);
        if (picture != null) {
            host(tile, picture, look);
        } else {
            game(tile, look);
        }
    }

    private static void host(View tile, View picture, Look look) {
        ring(tile, look, R.drawable.host_tile, 12, 2, look.focus);
        grow(picture, look);
        ((TextView) tile.findViewById(R.id.grid_text)).setTextColor(look.styled ? look.text : 0xFFFFFFFF);
        ColorStateList tint = look.styled ? ColorStateList.valueOf(look.text) : null;
        ((ImageView) tile.findViewById(R.id.grid_image)).setImageTintList(tint);
        ((ImageView) tile.findViewById(R.id.grid_overlay)).setImageTintList(tint);
    }

    private static void game(View tile, Look look) {
        View ring = tile.findViewById(R.id.tile_ring);
        if (ring != null) {
            boolean small = ring.getLayoutParams() != null && tile.getLayoutParams() != null
                    && tile.getLayoutParams().width < MenuLook.dp(tile, 150);
            ring(ring, look, small ? R.drawable.tile_ring_small : R.drawable.tile_ring, small ? 10 : 18,
                    small ? 2 : 3, 0);
        }
        grow(tile, look);
    }

    private static void ring(View view, Look look, int own, int corner, int width, int fill) {
        if (!look.styled) {
            view.setBackgroundResource(own);
            return;
        }
        android.graphics.drawable.GradientDrawable ring = MenuLook.area(view.getContext(), fill, corner, 0);
        ring.setStroke(MenuLook.dp(view, width), look.accent);
        StateListDrawable states = new StateListDrawable();
        states.addState(FOCUSED, ring);
        view.setBackground(states);
    }

    // Without motion the tile with the focus is larger at once
    private static void grow(View view, Look look) {
        if (look.motion) {
            view.setStateListAnimator(AnimatorInflater.loadStateListAnimator(view.getContext(), R.animator.tile_focus));
            return;
        }
        StateListAnimator states = new StateListAnimator();
        states.addState(FOCUSED, to(view, 1.06f));
        states.addState(new int[0], to(view, 1f));
        view.setStateListAnimator(states);
    }

    private static ObjectAnimator to(View view, float scale) {
        return ObjectAnimator.ofPropertyValuesHolder(view,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, scale),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, scale)).setDuration(0);
    }
}
