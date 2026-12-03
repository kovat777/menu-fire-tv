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

/**
 * Fondo vivo: luces suaves que cambian de color con la hora y partículas
 * (estrellas de noche, polvo de luz de día, nieve en temporada navideña).
 */
public class AnimatedBackground extends View {

    private final float[][] orbs = {
            {0.15f, 0.20f, 0.60f, 0.060f, 0.0f},
            {0.85f, 0.85f, 0.65f, 0.050f, 2.1f},
            {0.60f, 0.05f, 0.40f, 0.080f, 4.0f},
    };

    // colores actuales y destino (para cambiar suave)
    private final int[] cur = new int[3], target = new int[3];
    private int base = 0xFF040405, baseTarget = 0xFF040405;
    private int dotColor = 0xFFFFFFFF;
    private int mode = Theme.STARS;
    private float blend = 1f;

    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RadialGradient[] shaders = new RadialGradient[3];
    private final Matrix matrix = new Matrix();

    private static final int DOTS = 60;
    private final float[] dx = new float[DOTS], dy = new float[DOTS], ds = new float[DOTS], dr = new float[DOTS];

    private float t = 0f;
    private boolean running = false;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            t += 0.033f;
            if (blend < 1f) {
                blend = Math.min(1f, blend + 0.01f);
                rebuildShaders();
            }
            invalidate();
            postDelayed(this, 33);
        }
    };

    private int[] from = new int[3];
    private int baseFrom = 0xFF040405;

    public AnimatedBackground(Context c) {
        super(c);
        Random r = new Random(11);
        for (int i = 0; i < DOTS; i++) {
            dx[i] = r.nextFloat();
            dy[i] = r.nextFloat();
            ds[i] = r.nextFloat();
            dr[i] = 0.7f + r.nextFloat() * 1.8f;
        }
        Theme th = Theme.now("");
        for (int i = 0; i < 3; i++) cur[i] = target[i] = from[i] = th.orbs[i];
        base = baseTarget = baseFrom = th.base;
        dotColor = th.dot;
        mode = th.particles;
    }

    /** Cambia al estilo nuevo con una transición de unos segundos. */
    public void setTheme(Theme th) {
        boolean same = th.base == baseTarget;
        for (int i = 0; i < 3; i++) if (th.orbs[i] != target[i]) same = false;
        dotColor = th.dot;
        mode = th.particles;
        if (same) return;
        for (int i = 0; i < 3; i++) {
            from[i] = cur[i];
            target[i] = th.orbs[i];
        }
        baseFrom = base;
        baseTarget = th.base;
        blend = 0f;
    }

    private void rebuildShaders() {
        int w = getWidth(), h = getHeight();
        if (w == 0) return;
        float big = Math.max(w, h);
        for (int i = 0; i < 3; i++) {
            cur[i] = Theme.lerp(from[i], target[i], blend);
            int c = cur[i];
            shaders[i] = new RadialGradient(0, 0, big * orbs[i][2],
                    new int[]{c, Color.argb(0, Color.red(c), Color.green(c), Color.blue(c))},
                    null, Shader.TileMode.CLAMP);
        }
        base = Theme.lerp(baseFrom, baseTarget, blend);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        rebuildShaders();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        canvas.drawColor(base);
        if (shaders[0] == null) return;

        for (int i = 0; i < 3; i++) {
            float[] o = orbs[i];
            float x = w * (o[0] + 0.12f * (float) Math.sin(t * o[3] + o[4]));
            float y = h * (o[1] + 0.10f * (float) Math.cos(t * o[3] * 0.8f + o[4]));
            matrix.setTranslate(x, y);
            shaders[i].setLocalMatrix(matrix);
            orbPaint.setShader(shaders[i]);
            canvas.drawRect(0, 0, w, h, orbPaint);
        }

        dotPaint.setColor(dotColor);
        for (int i = 0; i < DOTS; i++) {
            float x, y, radius = dr[i];
            int alpha;
            if (mode == Theme.SNOW) {
                // copos que caen y se mecen
                float speed = 0.012f + ds[i] * 0.025f;
                y = (dy[i] + t * speed) % 1f;
                x = dx[i] + 0.02f * (float) Math.sin(t * (0.6f + ds[i]) + i);
                radius = dr[i] * 1.3f;
                alpha = (int) (70 + 80 * ds[i]);
            } else if (mode == Theme.STARS) {
                // estrellas casi quietas que titilan
                y = (dy[i] - t * 0.0015f * ds[i]) % 1f;
                x = dx[i];
                double tw = Math.sin(t * (0.6f + ds[i] * 1.6f) + i * 2.3f);
                alpha = (int) (25 + 110 * Math.max(0, tw) * Math.max(0, tw));
                radius = dr[i] * 0.8f;
            } else {
                // polvo de luz que sube lento
                float speed = 0.003f + ds[i] * 0.008f;
                y = (dy[i] - t * speed) % 1f;
                x = dx[i] + 0.01f * (float) Math.sin(t * 0.4f + i);
                alpha = (int) (20 + 45 * (0.5f + 0.5f * Math.sin(t * 0.7f + i * 1.7f)));
            }
            if (y < 0) y += 1f;
            if (x < 0) x += 1f;
            if (x > 1) x -= 1f;
            dotPaint.setAlpha(Math.max(0, Math.min(255, alpha)));
            canvas.drawCircle(x * w, y * h, radius, dotPaint);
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
