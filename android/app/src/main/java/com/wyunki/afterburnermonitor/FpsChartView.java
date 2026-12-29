package com.wyunki.afterburnermonitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** 60 秒 FPS 折线图，使用系统 Canvas，无第三方依赖。 */
final class FpsChartView extends View {
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Float> values = new ArrayList<>();
    private final Path linePath = new Path();
    private final Path fillPath = new Path();

    FpsChartView(Context context) {
        super(context);
        line.setColor(Ui.ACCENT);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Ui.dp(context, 2));
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        fill.setColor(0x257C5CFF);
        fill.setStyle(Paint.Style.FILL);
        grid.setColor(Ui.BORDER);
        grid.setStrokeWidth(Ui.dp(context, 1));
        text.setColor(Ui.FAINT);
        text.setTextSize(Ui.dp(context, 10));
        text.setTextAlign(Paint.Align.RIGHT);
    }

    void setPoints(List<Models.FpsPoint> points) {
        values.clear();
        if (points != null) {
            for (Models.FpsPoint point : points) {
                if (point.fps != null && Double.isFinite(point.fps) && point.fps >= 0) {
                    values.add(point.fps.floatValue());
                }
            }
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int height = MeasureSpec.makeMeasureSpec(Ui.dp(getContext(), 74), MeasureSpec.EXACTLY);
        super.onMeasure(widthMeasureSpec, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        float height = getHeight();
        float pad = Ui.dp(getContext(), 5);
        if (values.isEmpty()) {
            text.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("等待帧率数据…", width / 2f, height / 2f, text);
            text.setTextAlign(Paint.Align.RIGHT);
            return;
        }
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (float value : values) {
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        if (min == max) {
            min -= 1;
            max += 1;
        }
        float low = Math.max(0, min - (max - min) * 0.15f);
        float high = max + (max - min) * 0.12f;
        float baseline = height - pad;
        canvas.drawLine(0, baseline, width, baseline, grid);
        linePath.reset();
        fillPath.reset();
        int count = values.size();
        float firstX = pad;
        float lastX = pad;
        for (int i = 0; i < count; i++) {
            float x = count == 1 ? width / 2f : pad + i * (width - 2 * pad) / (count - 1);
            float y = height - pad - (values.get(i) - low) / (high - low) * (height - 2 * pad);
            if (i == 0) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, baseline);
                fillPath.lineTo(x, y);
                firstX = x;
            } else {
                linePath.lineTo(x, y);
                fillPath.lineTo(x, y);
            }
            lastX = x;
        }
        fillPath.lineTo(lastX, baseline);
        fillPath.lineTo(firstX, baseline);
        fillPath.close();
        canvas.drawPath(fillPath, fill);
        canvas.drawPath(linePath, line);
        if (count == 1) {
            float y = height - pad - (values.get(0) - low) / (high - low) * (height - 2 * pad);
            canvas.drawCircle(width / 2f, y, Ui.dp(getContext(), 2.5f), line);
        }
        canvas.drawText(String.valueOf(Math.round(high)), width - 2, Ui.dp(getContext(), 12), text);
        canvas.drawText(String.valueOf(Math.round(low)), width - 2, height - Ui.dp(getContext(), 2), text);
    }
}
