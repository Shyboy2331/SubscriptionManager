package com.example.subscriptionmanager.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 轻量级饼图 View，用于展示各订阅分类的月均费用占比。
 */
public class PieChartView extends View {

    public static class Slice {
        public final String label;
        public final float value;
        public final int color;

        public Slice(String label, float value, int color) {
            this.label = label;
            this.value = value;
            this.color = color;
        }
    }

    private final List<Slice> slices = new ArrayList<>();
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();
    private final float density;

    public PieChartView(Context context) {
        this(context, null);
    }

    public PieChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        arcPaint.setStyle(Paint.Style.FILL);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2f * density);
        linePaint.setColor(Color.WHITE);
        textPaint.setColor(Color.parseColor("#9CA3AF"));
        textPaint.setTextSize(14f * density);
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(List<Slice> data) {
        slices.clear();
        if (data != null) {
            slices.addAll(data);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float size = Math.min(w, h) - 16f * density;
        if (size <= 0) {
            return;
        }
        float cx = w / 2f;
        float cy = h / 2f;
        arcRect.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);

        float total = 0;
        for (Slice s : slices) {
            total += Math.max(0f, s.value);
        }
        if (slices.isEmpty() || total <= 0) {
            arcPaint.setColor(Color.parseColor("#E5E7EB"));
            canvas.drawArc(arcRect, 0f, 360f, true, arcPaint);
            canvas.drawText("暂无数据", cx, cy + 5f * density, textPaint);
            return;
        }

        int validCount = 0;
        for (Slice s : slices) {
            if (s.value > 0) {
                validCount++;
            }
        }
        float start = -90f;
        float radius = size / 2f;
        for (Slice s : slices) {
            if (s.value <= 0) {
                continue;
            }
            float sweep = s.value / total * 360f;
            arcPaint.setColor(s.color);
            canvas.drawArc(arcRect, start, sweep, true, arcPaint);
            if (validCount > 1) {
                double rad = Math.toRadians(start);
                float ex = cx + (float) Math.cos(rad) * radius;
                float ey = cy + (float) Math.sin(rad) * radius;
                canvas.drawLine(cx, cy, ex, ey, linePaint);
            }
            start += sweep;
        }
    }
}
