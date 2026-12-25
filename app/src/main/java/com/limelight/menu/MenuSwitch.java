package com.limelight.menu;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import com.limelight.look.Look;

/** A row's switch, 40 x 22 dp: it only shows the state, the row takes the press. */
public final class MenuSwitch extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Look look;
    private boolean on;

    public MenuSwitch(Context context, Look look) {
        super(context);
        this.look = look;
    }

    public void paint(Look to) {
        look = to;
        invalidate();
    }

    public void set(boolean state) {
        on = state;
        invalidate();
    }

    @Override
    protected void onMeasure(int width, int height) {
        setMeasuredDimension(MenuLook.dp(this, 40), MenuLook.dp(this, 22));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float radius = getHeight() / 2f;
        paint.setColor(on ? look.accent : look.track);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, paint);
        paint.setColor(on ? look.onAccent : look.text);
        canvas.drawCircle(on ? getWidth() - radius : radius, radius, MenuLook.dp(this, 8), paint);
    }
}
