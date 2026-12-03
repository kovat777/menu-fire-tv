package com.jose.menu;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/** Fondo oscuro con luces suaves que se mueven lento y pequeñas partículas. */
public class AnimatedBackground extends View {

    private static final int BASE = 0xFF050507;

    // x, y, radio (fracciones de pantalla), velocidad, fase
    private final float[][] orbs = {
            {0.20f, 0.25f, 0.55f, 0.090f, 0.0f},
            {0.80f, 0.70f, 0.60f, 0.070f, 2.1f},
            {0.55f, 0.10f, 0.45f, 0.110f, 4.0f},
    };
    private final int[] orbColors = {
            Color.argb(70, 60, 64, 160),   // índigo
            Color.argb(50, 30, 120, 140),  // verde azulado
            Color.argb(45, 110, 50, 150),  // morado
    };

    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadePaint = new Paint();
    private final RadialGradient[] shaders = new RadialGradient[3];
    private final Matrix matrix = new Matrix();

    private static final int DOTS = 45;
    private final float[] dx = new float[DOTS];
    private final float[] dy = new float[DOTS];
    private final float[] ds = new float[DOTS];
    private final float[] dr = new float[DOTS];

    private float t = 0f;
    private boolean running = false;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            t += 0.033f;
            invalidate();
            postDelayed(this, 33);
        }
    };

    public AnimatedBackground(Context c) {
        super(c);
        Random r = new Random(7);
        for (int i = 0; i < DOTS; i++) {
            dx[i] = r.nextFloat();
            dy[i] = r.nextFloat();
            ds[i] = 0.004f + r.nextFloat() * 0.010f;
            dr[i] = 0.8f + r.nextFloat() * 1.8f;
        }
        dotPaint.setColor(Color.WHITE);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        float big = Math.max(w, h);
        for (int i = 0; i < orbs.length; i++) {
            float radius = big * orbs[i][2];
            int c = orbColors[i];
            shaders[i] = new RadialGradient(0, 0, radius,
                    new int[]{c, Color.argb(0, Color.red(c), Color.green(c), Color.blue(c))},
                    null, Shader.TileMode.CLAMP);
        }
        shadePaint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0x00000000, 0x00000000, 0x99000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        canvas.drawColor(BASE);
        if (shaders[0] == null) return;

        for (int i = 0; i < orbs.length; i++) {
            float[] o = orbs[i];
            float x = w * (o[0] + 0.14f * (float) Math.sin(t * o[3] + o[4]));
            float y = h * (o[1] + 0.12f * (float) Math.cos(t * o[3] * 0.8f + o[4]));
            matrix.setTranslate(x, y);
            shaders[i].setLocalMatrix(matrix);
            orbPaint.setShader(shaders[i]);
            canvas.drawRect(0, 0, w, h, orbPaint);
        }

        for (int i = 0; i < DOTS; i++) {
            float y = (dy[i] - t * ds[i]) % 1f;
            if (y < 0) y += 1f;
            float x = dx[i] + 0.01f * (float) Math.sin(t * 0.5f + i);
            int alpha = (int) (40 + 50 * (0.5f + 0.5f * Math.sin(t * 0.8f + i * 1.7f)));
            dotPaint.setAlpha(alpha);
            canvas.drawCircle(x * w, y * h, dr[i], dotPaint);
        }

        canvas.drawRect(0, 0, w, h, shadePaint);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        start();
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    public void start() {
        if (running) return;
        running = true;
        post(tick);
    }

    public void stop() {
        running = false;
        removeCallbacks(tick);
    }
}
