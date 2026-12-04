package com.jose.prisma;

import android.animation.ArgbEvaluator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/**
 * Fondo vivo estilo atardecer sobre el lago: dos luces que flotan, un destello que cruza
 * y el color cambia suave según la app enfocada. Sin bitmaps (el proyector tiene 1 GB de RAM).
 */
public class HeroBackground extends View {

    private static final int BASE = 0xFF050507;
    private static final int HERO_BASE = 0xFF0B0A12;

    private final ArgbEvaluator argb = new ArgbEvaluator();
    private int c1 = 0xFFC42840, c2 = 0xFFF5963C;
    private int fromC1 = c1, fromC2 = c2, toC1 = c1, toC2 = c2;
    private float blend = 1f;
    private float t = 0f;
    private boolean running = false;

    private int w, h, heroH;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fadePaint = new Paint();
    private final Paint leftPaint = new Paint();
    private final Paint sweepPaint = new Paint();
    private final Matrix m = new Matrix();
    private RadialGradient orb1, orb2;
    private float r1, r2;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            t += 0.033f;
            if (blend < 1f) {
                blend = Math.min(1f, blend + 0.05f);
                c1 = (int) argb.evaluate(blend, fromC1, toC1);
                c2 = (int) argb.evaluate(blend, fromC2, toC2);
                buildOrbs();
            }
            invalidate();
            postDelayed(this, 33);
        }
    };

    public HeroBackground(Context c) {
        super(c);
    }

    void setColors(int a, int b) {
        if (a == toC1 && b == toC2) return;
        fromC1 = c1;
        fromC2 = c2;
        toC1 = a;
        toC2 = b;
        blend = 0f;
    }

    void start() {
        if (running) return;
        running = true;
        post(tick);
    }

    void stop() {
        running = false;
        removeCallbacks(tick);
    }

    @Override
    protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        w = nw;
        h = nh;
        heroH = Math.round(h * 0.6f);
        r1 = w * 0.25f;
        r2 = w * 0.21f;
        buildOrbs();
        fadePaint.setShader(new LinearGradient(0, heroH * 0.5f, 0, heroH,
                0x00050507, BASE, Shader.TileMode.CLAMP));
        leftPaint.setShader(new LinearGradient(0, 0, w * 0.56f, 0,
                0xC0050507, 0x00050507, Shader.TileMode.CLAMP));
        sweepPaint.setShader(new LinearGradient(0, 0, w * 0.24f, 0,
                new int[]{0x00FFFFFF, 0x10FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
    }

    private void buildOrbs() {
        if (r1 <= 0) return;
        orb1 = new RadialGradient(0, 0, r1,
                new int[]{alpha(c1, 0xC0), alpha(c1, 0x55), 0x00000000},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
        orb2 = new RadialGradient(0, 0, r2,
                new int[]{alpha(c2, 0x77), alpha(c2, 0x2E), 0x00000000},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
    }

    private static int alpha(int c, int a) {
        return (c & 0x00FFFFFF) | (a << 24);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(BASE);
        if (orb1 == null) return;
        canvas.save();
        canvas.clipRect(0, 0, w, heroH);
        canvas.drawColor(HERO_BASE);

        // luz 1: va y viene en 22 s
        float p1 = (float) Math.sin(t * 2 * Math.PI / 22f);
        float x1 = w * 0.74f - w * 0.094f * (p1 + 1) / 2f;
        float y1 = heroH * 0.35f + heroH * 0.1f * (p1 + 1) / 2f;
        float s1 = 1f + 0.2f * (p1 + 1) / 2f;
        m.setScale(s1, s1);
        m.postTranslate(x1, y1);
        orb1.setLocalMatrix(m);
        paint.setShader(orb1);
        canvas.drawCircle(x1, y1, r1 * s1, paint);

        // luz 2: en 28 s, en sentido contrario
        float p2 = (float) Math.sin(t * 2 * Math.PI / 28f);
        float x2 = w * 0.87f + w * 0.11f * (p2 + 1) / 2f;
        float y2 = heroH * 0.75f - heroH * 0.07f * (p2 + 1) / 2f;
        float s2 = 1.1f - 0.2f * (p2 + 1) / 2f;
        m.setScale(s2, s2);
        m.postTranslate(x2, y2);
        orb2.setLocalMatrix(m);
        paint.setShader(orb2);
        canvas.drawCircle(x2, y2, r2 * s2, paint);

        // destello que cruza cada 14 s
        float sx = -w * 0.4f + (t % 14f) / 14f * w * 1.6f;
        canvas.save();
        canvas.translate(sx, 0);
        canvas.drawRect(0, 0, w * 0.24f, heroH, sweepPaint);
        canvas.restore();

        canvas.drawRect(0, 0, w, heroH, leftPaint);
        canvas.drawRect(0, 0, w, heroH, fadePaint);
        canvas.restore();
    }
}
