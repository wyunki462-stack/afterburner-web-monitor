package com.wyunki.afterburnermonitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

final class LevelBarView extends View {
    private final Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint foreground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float percent;

    LevelBarView(Context context) {
        super(context);
        background.setColor(0xFF252A37);
        foreground.setColor(Ui.GREEN);
    }

    void setPercent(float value) {
        percent = Math.max(0, Math.min(100, value));
        foreground.setColor(percent < 60 ? Ui.GREEN : percent < 85 ? Ui.YELLOW : Ui.RED);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec,
                MeasureSpec.makeMeasureSpec(Ui.dp(getContext(), 5), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float radius = getHeight() / 2f;
        rect.set(0, 0, getWidth(), getHeight());
        canvas.drawRoundRect(rect, radius, radius, background);
        rect.set(0, 0, getWidth() * percent / 100f, getHeight());
        if (rect.width() > 0) canvas.drawRoundRect(rect, radius, radius, foreground);
    }
}
