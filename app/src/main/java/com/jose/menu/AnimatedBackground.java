package com.jose.menu;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/** Fondo negro profundo con luces suaves (azul noche, champán, ciruela) y polvo dorado. */
public class AnimatedBackground extends View {

    private static final int BASE = 0xFF040405;

    // x, y, radio (fracciones), velocidad, fase
    private final float[][] orbs = {
            {0.15f, 0.20f, 0.60f, 0.060f, 0.0f},
            {0.85f, 0.85f, 0.65f, 0.050f, 2.1f},
            {0.60f, 0.05f, 0.40f, 0.080f, 4.0f},
    };
    private final int[] orbColors = {
            Color.argb(60, 22, 34, 78),    // azul noche
            Color.argb(34, 150, 120, 70),  // champán
            Color.argb(40, 64, 28, 70),    // ciruela
    };

    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RadialGradient[] shaders = new RadialGradient[3];
    private final Matrix matrix = new Matrix();

    private static final int DOTS = 38;
    private final float[] dx = new float[DOTS], dy = new float[DOTS], ds = new float[DOTS], dr = new float[DOTS];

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
        Random r = new Random(11);
        for (int i = 0; i < DOTS; i++) {
            dx[i] = r.nextFloat();
            dy[i] = r.nextFloat();
            ds[i] = 0.003f + r.nextFloat() * 0.008f;
            dr[i] = 0.7f + r.nextFloat() * 1.6f;
        }
        dotPaint.setColor(0xFFE8D9B5);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        float big = Math.max(w, h);
        for (int i = 0; i < orbs.length; i++) {
            int c = orbColors[i];
            shaders[i] = new RadialGradient(0, 0, big * orbs[i][2],
                    new int[]{c, Color.argb(0, Color.red(c), Color.green(c), Color.blue(c))},
                    null, Shader.TileMode.CLAMP);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        canvas.drawColor(BASE);
        if (shaders[0] == null) return;

        for (int i = 0; i < orbs.length; i++) {
            float[] o = orbs[i];
            float x = w * (o[0] + 0.12f * (float) Math.sin(t * o[3] + o[4]));
            float y = h * (o[1] + 0.10f * (float) Math.cos(t * o[3] * 0.8f + o[4]));
            matrix.setTranslate(x, y);
            shaders[i].setLocalMatrix(matrix);
            orbPaint.setShader(shaders[i]);
            canvas.drawRect(0, 0, w, h, orbPaint);
        }

        for (int i = 0; i < DOTS; i++) {
            float y = (dy[i] - t * ds[i]) % 1f;
            if (y < 0) y += 1f;
            float x = dx[i] + 0.01f * (float) Math.sin(t * 0.4f + i);
            int alpha = (int) (20 + 45 * (0.5f + 0.5f * Math.sin(t * 0.7f + i * 1.7f)));
            dotPaint.setAlpha(alpha);
            canvas.drawCircle(x * w, y * h, dr[i], dotPaint);
        }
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
