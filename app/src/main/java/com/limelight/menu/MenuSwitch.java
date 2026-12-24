package com.limelight.menu;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A row's switch, 40 x 22 dp: it only shows the state, the row takes the press. */
final class MenuSwitch extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean on;

    MenuSwitch(Context context) {
        super(context);
    }

    void set(boolean state) {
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
        paint.setColor(on ? MenuLook.ACCENT : MenuLook.TRACK);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, paint);
        paint.setColor(on ? MenuLook.ON_ACCENT : MenuLook.TEXT);
        canvas.drawCircle(on ? getWidth() - radius : radius, radius, MenuLook.dp(this, 8), paint);
    }
}
