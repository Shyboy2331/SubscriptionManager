package com.example.subscriptionmanager.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 轻量级横向条形图 View，用于展示单项订阅月均费用排行。
 */
public class BarChartView extends View {

    public static class Bar {
        public final String label;
        public final float value;
        public final String valueText;
        public final int color;

        public Bar(String label, float value, String valueText, int color) {
            this.label = label;
            this.value = value;
            this.valueText = valueText;
            this.color = color;
        }
    }

    private final List<Bar> bars = new ArrayList<>();
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint valuePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint emptyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;

    public BarChartView(Context context) {
        this(context, null);
    }

    public BarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        labelPaint.setColor(Color.parseColor("#1F2937"));
        labelPaint.setTextSize(12f * density);
        valuePaint.setColor(Color.parseColor("#1F2937"));
        valuePaint.setTextSize(12f * density);
        valuePaint.setTextAlign(Paint.Align.RIGHT);
        emptyPaint.setColor(Color.parseColor("#9CA3AF"));
        emptyPaint.setTextSize(13f * density);
        emptyPaint.setTextAlign(Paint.Align.CENTER);
        trackPaint.setColor(Color.parseColor("#EEF2FF"));
        barPaint.setStyle(Paint.Style.FILL);
    }

    public void setData(List<Bar> data) {
        bars.clear();
        if (data != null) {
            bars.addAll(data);
        }
        requestLayout();
        invalidate();
    }

    private float rowHeight() {
        return 44f * density;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = getDefaultSize(getSuggestedMinimumWidth(), widthMeasureSpec);
        int rows = Math.max(1, bars.size());
        int desiredHeight = (int) (getPaddingTop() + getPaddingBottom() + rows * rowHeight());
        int height = resolveSize(desiredHeight, heightMeasureSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (bars.isEmpty()) {
            canvas.drawText("暂无数据", w / 2f, h / 2f + 5f * density, emptyPaint);
            return;
        }

        float labelWidth = 88f * density;
        float valueWidth = 72f * density;
        float barLeft = getPaddingLeft() + labelWidth;
        float barRight = w - getPaddingRight() - valueWidth;
        float barHeight = 10f * density;
        if (barRight <= barLeft) {
            barRight = barLeft + 1f;
        }

        float max = 0f;
        for (Bar b : bars) {
            max = Math.max(max, b.value);
        }

        float rh = rowHeight();
        for (int i = 0; i < bars.size(); i++) {
            Bar b = bars.get(i);
            float cy = getPaddingTop() + i * rh + rh / 2f;

            // 左侧名称（过长时截断加省略号）
            String label = ellipsize(b.label, labelWidth - 8f * density, labelPaint);
            float baseline = cy - (labelPaint.descent() + labelPaint.ascent()) / 2f;
            canvas.drawText(label, getPaddingLeft(), baseline, labelPaint);

            // 背景轨道
            float radius = barHeight / 2f;
            rect.set(barLeft, cy - radius, barRight, cy + radius);
            canvas.drawRoundRect(rect, radius, radius, trackPaint);

            // 实际数值条
            float ratio = max > 0 ? Math.max(0f, b.value) / max : 0f;
            float fillRight = barLeft + (barRight - barLeft) * ratio;
            if (ratio > 0 && fillRight - barLeft < barHeight) {
                fillRight = Math.min(barRight, barLeft + barHeight);
            }
            if (fillRight > barLeft) {
                barPaint.setColor(b.color);
                rect.set(barLeft, cy - radius, fillRight, cy + radius);
                canvas.drawRoundRect(rect, radius, radius, barPaint);
            }

            // 右侧金额
            canvas.drawText(b.valueText, w - getPaddingRight(), baseline, valuePaint);
        }
    }

    private String ellipsize(String text, float maxWidth, Paint paint) {
        if (text == null) {
            return "";
        }
        if (paint.measureText(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "…";
        int len = text.length();
        while (len > 1 && paint.measureText(text.substring(0, len) + ellipsis) > maxWidth) {
            len--;
        }
        return text.substring(0, len) + ellipsis;
    }
}
