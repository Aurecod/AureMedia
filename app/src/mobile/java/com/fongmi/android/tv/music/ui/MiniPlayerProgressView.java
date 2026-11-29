package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.view.View;

import com.fongmi.android.tv.utils.ResUtil;

/**
 * ★ 原版 ToolbarCapsule 的 _ToolbarProgressBorderPainter：
 * 沿胶囊边框描边绘制进度环（stroke 2.4dp，primary 86%），平滑 Tween 更新。
 */
public class MiniPlayerProgressView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float progress;

    public MiniPlayerProgressView(Context context) {
        super(context);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ResUtil.dp2px(2.4f));
        paint.setColor(MusicTokens.PRIMARY & 0xDBFFFFFF); // primary @ 86%
        paint.setStrokeCap(Paint.Cap.ROUND);
        setClickable(false);
        setFocusable(false);
    }

    public void setProgress(float p) {
        float clamped = Math.max(0f, Math.min(1f, p));
        if (Math.abs(clamped - progress) < 0.001f) return;
        progress = clamped;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (progress <= 0f) return;
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float inset = paint.getStrokeWidth() / 2f;
        float radius = (h - paint.getStrokeWidth()) / 2f;
        RectF rect = new RectF(inset, inset, w - inset, h - inset);
        // 胶囊路径
        Path path = new Path();
        path.moveTo(rect.left + radius, rect.top);
        path.lineTo(rect.right - radius, rect.top);
        path.arcTo(new RectF(rect.right - 2 * radius, rect.top, rect.right, rect.top + 2 * radius),
                -90, 90);
        path.lineTo(rect.right, rect.bottom - radius);
        path.arcTo(new RectF(rect.right - 2 * radius, rect.bottom - 2 * radius, rect.right, rect.bottom),
                0, 90);
        path.lineTo(rect.left + radius, rect.bottom);
        path.arcTo(new RectF(rect.left, rect.bottom - 2 * radius, rect.left + 2 * radius, rect.bottom),
                90, 90);
        path.lineTo(rect.left, rect.top + radius);
        path.arcTo(new RectF(rect.left, rect.top, rect.left + 2 * radius, rect.top + 2 * radius),
                180, 90);
        path.close();
        // 按进度截取
        Path dash = new Path();
        dash.addPath(path);
        RectF bounds = new RectF();
        path.computeBounds(bounds, true);
        // 用 Measure 截取：drawPath with clip 按进度百分比沿路径
        float pathLen = pathMeasure(path);
        Path clipped = new Path();
        PathMeasure pm = new PathMeasure(path, false);
        pm.getSegment(0, pm.getLength() * progress, clipped, true);
        canvas.drawPath(clipped, paint);
    }

    private float pathMeasure(Path path) {
        PathMeasure pm = new PathMeasure(path, false);
        return pm.getLength();
    }
}
