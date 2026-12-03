package com.jose.prisma;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/**
 * Fondo "líquido": tres luces de color que flotan despacio.
 * Ligero a propósito (sin bitmaps) porque el proyector solo tiene 1 GB de RAM.
 * Modos: 0 = viva (30 fps), 1 = suave (15 fps), 2 = quieta (sin animación).
 */
public class LiquidBackground extends View {

    static final int VIVA = 0, SUAVE = 1, QUIETA = 2;

    // cx, cy, amplitud x, amplitud y, velocidad x, velocidad y
    private static final float[][] PATH = {
            {0.18f, 0.22f, 0.16f, 0.14f, 0.21f, 0.17f},
            {0.82f, 0.72f, 0.14f, 0.18f, 0.15f, 0.23f},
            {0.55f, 0.08f, 0.24f, 0.10f, 0.11f, 0.19f},
    };

    private Palette pal = Palette.auto();
    private int mode = VIVA;
    private boolean running = false;
    private float t = 0f;
    private int w, h;
    private float radius;

    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint veilPaint = new Paint();
    private final RadialGradient[] shaders = new RadialGradient[3];
    private final Matrix matrix = new Matrix();

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running || mode == QUIETA) return;
            t += mode == VIVA ? 0.033f : 0.066f;
            invalidate();
            postDelayed(this, mode == VIVA ? 33 : 66);
        }
    };

    public LiquidBackground(Context c) {
        super(c);
    }

    void setPalette(Palette p) {
        pal = p;
        buildShaders();
        invalidate();
    }

    void setMode(int m) {
        mode = m;
        if (running) {
            removeCallbacks(tick);
            post(tick);
        }
        invalidate();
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
        radius = Math.max(w, h) * 0.55f;
        buildShaders();
        // velo inferior para que el texto siempre se lea
        veilPaint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0x22000000, 0x55000000, 0xCC000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
    }

    private void buildShaders() {
        if (radius <= 0) return;
        for (int i = 0; i < 3; i++) {
            int c = pal.orbs[i];
            int strong = (c & 0x00FFFFFF) | 0x70000000;
            int clear = c & 0x00FFFFFF;
            shaders[i] = new RadialGradient(0, 0, radius,
                    new int[]{strong, (c & 0x00FFFFFF) | 0x20000000, clear},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(pal.base);
        if (shaders[0] == null) return;
        for (int i = 0; i < 3; i++) {
            float[] p = PATH[i];
            float cx = w * (p[0] + p[2] * (float) Math.sin(t * p[4] + i * 2.1f));
            float cy = h * (p[1] + p[3] * (float) Math.cos(t * p[5] + i * 1.3f));
            matrix.setTranslate(cx, cy);
            shaders[i].setLocalMatrix(matrix);
            orbPaint.setShader(shaders[i]);
            canvas.drawCircle(cx, cy, radius, orbPaint);
        }
        canvas.drawRect(0, 0, w, h, veilPaint);
    }
}
