package com.example.stepwise;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.google.android.material.color.MaterialColors;

/** Biểu đồ cột. Giá trị null nghĩa là chưa có dữ liệu (vẽ chấm), khác với 0 (cột rất thấp). */
public class BarChartView extends View {
    private Double[] values = new Double[0];
    private String[] labels = new String[0];
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mutedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;

    public BarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        int primary = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, 0xFF176449);
        int muted = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF666666);
        barPaint.setColor(primary);
        mutedPaint.setColor(muted);
        axisPaint.setColor(muted);
        axisPaint.setStrokeWidth(1 * density);
        textPaint.setColor(muted);
        textPaint.setTextSize(11 * density);
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    void setData(Double[] values, String[] labels) {
        this.values = values;
        this.labels = labels;
        setContentDescription(getContext().getString(R.string.chart_description, values.length));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int n = values.length;
        if (n == 0) {
            return;
        }
        float pad = 8 * density;
        float labelHeight = 18 * density;
        float left = pad;
        float right = getWidth() - pad;
        float top = pad;
        float bottom = getHeight() - labelHeight - pad;
        if (right <= left || bottom <= top) {
            return;
        }
        double max = 0;
        for (Double value : values) {
            if (value != null && value > max) {
                max = value;
            }
        }
        float slot = (right - left) / n;
        float barWidth = slot * 0.6f;
        int labelEvery = n > 10 ? 5 : 1;
        canvas.drawLine(left, bottom, right, bottom, axisPaint);
        for (int i = 0; i < n; i++) {
            float cx = left + slot * (i + 0.5f);
            Double value = values[i];
            if (value == null) {
                canvas.drawCircle(cx, bottom - 2 * density, 2 * density, mutedPaint);
            } else {
                float height = max > 0 ? (float) (value / max * (bottom - top)) : 0;
                height = Math.max(height, 2 * density);
                canvas.drawRoundRect(cx - barWidth / 2, bottom - height, cx + barWidth / 2, bottom,
                        2 * density, 2 * density, barPaint);
            }
            if (i % labelEvery == 0 && i < labels.length) {
                canvas.drawText(labels[i], cx, getHeight() - pad, textPaint);
            }
        }
    }
}