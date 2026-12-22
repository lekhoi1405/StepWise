package com.example.stepwise;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

/** Vẽ đường chạy từ danh sách (vĩ độ, kinh độ), không cần bản đồ nền. Ẩn khi dưới 2 điểm. */
public class RouteView extends View {
    private final List<double[]> points = new ArrayList<>();
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint startPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint endPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float density;

    public RouteView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        int primary = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, 0xFF176449);
        int error = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorError, 0xFFB3261E);
        linePaint.setColor(primary);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(4 * density);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        startPaint.setColor(primary);
        endPaint.setColor(error);
        setVisibility(GONE);
    }

    void setRoute(List<double[]> route) {
        points.clear();
        points.addAll(route);
        boolean enough = points.size() >= 2;
        setVisibility(enough ? VISIBLE : GONE);
        setContentDescription(enough
                ? getContext().getString(R.string.route_description, points.size()) : null);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (points.size() < 2) {
            return;
        }
        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        double minLng = Double.MAX_VALUE, maxLng = -Double.MAX_VALUE;
        for (double[] p : points) {
            minLat = Math.min(minLat, p[0]);
            maxLat = Math.max(maxLat, p[0]);
            minLng = Math.min(minLng, p[1]);
            maxLng = Math.max(maxLng, p[1]);
        }
        double xScale = Math.cos(Math.toRadians((minLat + maxLat) / 2)); // kinh độ ngắn dần về hai cực
        double dx = (maxLng - minLng) * xScale;
        double dy = maxLat - minLat;
        float pad = 24 * density;
        float w = getWidth() - 2 * pad;
        float h = getHeight() - 2 * pad;
        if (w <= 0 || h <= 0) {
            return;
        }
        double scale = 1;
        if (dx > 0 || dy > 0) {
            scale = Math.min(dx > 0 ? w / dx : Double.MAX_VALUE, dy > 0 ? h / dy : Double.MAX_VALUE);
        }
        float offsetX = (float) (pad + (w - dx * scale) / 2);
        float offsetY = (float) (pad + (h - dy * scale) / 2);
        path.reset();
        float startX = 0, startY = 0, endX = 0, endY = 0;
        for (int i = 0; i < points.size(); i++) {
            double[] p = points.get(i);
            float x = offsetX + (float) ((p[1] - minLng) * xScale * scale);
            float y = getHeight() - offsetY - (float) ((p[0] - minLat) * scale); // bắc ở trên
            if (i == 0) {
                path.moveTo(x, y);
                startX = x;
                startY = y;
            } else {
                path.lineTo(x, y);
            }
            endX = x;
            endY = y;
        }
        canvas.drawPath(path, linePaint);
        canvas.drawCircle(startX, startY, 6 * density, startPaint);
        canvas.drawCircle(endX, endY, 6 * density, endPaint);
    }
}