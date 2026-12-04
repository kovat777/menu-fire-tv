package com.jose.prisma;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Logo Maracaibo: el sol sobre el puente y las olas del lago, en dorado. Puede "dibujarse" solo. */
public class MaracaiboLogo extends View {

    static final int GOLD = 0xFFF5C26B;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Path> parts = new ArrayList<>();
    private final List<Float> lengths = new ArrayList<>();
    private final float strokeVb;
    private float progress = 1f;
    private float builtScale = -1f;

    public MaracaiboLogo(Context c, float strokeInViewBox) {
        super(c);
        strokeVb = strokeInViewBox;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(GOLD);
    }

    void setProgress(float p) {
        progress = Math.max(0f, Math.min(1f, p));
        invalidate();
    }

    private void build(float s) {
        parts.clear();
        lengths.clear();
        Path sun = new Path();
        sun.addCircle(32 * s, 13 * s, 6 * s, Path.Direction.CW);
        parts.add(sun);
        float[][] lines = {
                {2, 26, 62, 26}, {20, 30, 20, 9}, {44, 30, 44, 9},
                {20, 9, 8, 26}, {20, 9, 13, 26}, {20, 9, 26, 26}, {20, 9, 32, 26},
                {44, 9, 32, 26}, {44, 9, 38, 26}, {44, 9, 51, 26}, {44, 9, 56, 26},
        };
        for (float[] l : lines) {
            Path p = new Path();
            p.moveTo(l[0] * s, l[1] * s);
            p.lineTo(l[2] * s, l[3] * s);
            parts.add(p);
        }
        Path w1 = new Path();
        w1.moveTo(6 * s, 33 * s);
        for (int i = 0; i < 4; i++) w1.rCubicTo(4 * s, -2 * s, 8 * s, 2 * s, 12 * s, 0);
        parts.add(w1);
        Path w2 = new Path();
        w2.moveTo(14 * s, 37 * s);
        for (int i = 0; i < 3; i++) w2.rCubicTo(3 * s, -1.5f * s, 6 * s, 1.5f * s, 9 * s, 0);
        parts.add(w2);
        for (Path p : parts) lengths.add(new PathMeasure(p, false).getLength());
        builtScale = s;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float s = Math.min(getWidth() / 64f, getHeight() / 40f);
        if (s <= 0) return;
        if (s != builtScale) build(s);
        paint.setStrokeWidth(strokeVb * s);
        canvas.save();
        canvas.translate((getWidth() - 64 * s) / 2f, (getHeight() - 40 * s) / 2f);
        for (int i = 0; i < parts.size(); i++) {
            float len = lengths.get(i);
            if (progress < 1f) {
                paint.setPathEffect(new DashPathEffect(new float[]{len, len}, len * (1f - progress)));
            } else {
                paint.setPathEffect(null);
            }
            canvas.drawPath(parts.get(i), paint);
        }
        canvas.restore();
    }
}
