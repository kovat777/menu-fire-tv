package com.jose.menu;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Ciudad de neón viva: tres capas de edificios que se desplazan lento (paralaje),
 * ventanas que se encienden y apagan, letreros de neón que laten y parpadean,
 * autos con luces en la calle mojada, lluvia que va y viene, avión cruzando el cielo,
 * estrellas, luna y reloj.
 */
public class CityView extends View {

    private static final int[] NEON = {0xFFFF2BD6, 0xFF22E8FF, 0xFFB44BFF, 0xFFFF4B6E, 0xFF2BFFB0, 0xFFFFB02B};
    private static final String[] SIGNS = {"HOTEL", "BAR", "NEON", "24H", "CAFÉ", "CLUB", "SUSHI", "JOSÉ", "OPEN", "TOKYO", "LIVE", "MOTEL", "RAMEN", "ARCADE"};
    private static final int[] WINDOW = {0xFFFFD27A, 0xFFFFE9B8, 0xFFBFE3FF, 0xFFFF9BE6, 0xFF8CF3FF};

    private final Random rnd = new Random();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint clockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect src = new Rect();
    private final RectF dst = new RectF();

    private int W, H;
    private float s;            // escala respecto a 1080p
    private float groundY;
    private boolean ready = false;

    private Paint skyPaint, glowPaint;
    private Bitmap moon;
    private Bitmap[] glow;      // brillos por color de NEON
    private Bitmap glowWhite, glowRed, glowAmber;

    private final List<Layer> layers = new ArrayList<>();
    private final List<Car> cars = new ArrayList<>();
    private float[] starX, starY, starP;
    private float[] rainX, rainY, rainV;
    private float planeX = -1, planeY, planeV;
    private float[] cloudX, cloudY, cloudW;

    private final long startMs = SystemClock.uptimeMillis();
    private long lastMs = startMs;
    private float t = 0f;
    private boolean running = false;

    private String clockText = "", dateText = "";
    private long lastClock = 0;
    private float clockDriftX = 0, clockDriftY = 0;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            invalidate();
            postDelayed(this, 33);
        }
    };

    static class Window {
        float x, y, w, h;
        int color;
        boolean on;
    }

    static class Sign {
        Bitmap bmp;
        float x, y;
        int colorIdx;
        float phase;
        float flickerUntil;
    }

    static class Beacon {
        float x, y, phase;
    }

    static class Layer {
        Bitmap bmp;
        int lw, lh;
        float speed;
        float dim;
        final List<Window> windows = new ArrayList<>();
        final List<Sign> signs = new ArrayList<>();
        final List<Beacon> beacons = new ArrayList<>();
    }

    static class Car {
        float x, y, v, len;
        boolean right;
        int bodyColor;
    }

    public CityView(Context c) {
        super(c);
        setBackgroundColor(Color.BLACK);
        clockPaint.setColor(0xF2FFFFFF);
        clockPaint.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        datePaint.setColor(0xB3FFFFFF);
        datePaint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        datePaint.setLetterSpacing(0.25f);
    }

    // ===================== Construcción de la escena =====================

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (w == 0 || h == 0) return;
        W = w;
        H = h;
        s = h / 1080f;
        groundY = H * 0.80f;
        build();
    }

    private void build() {
        ready = false;
        for (Layer l : layers) if (l.bmp != null) l.bmp.recycle();
        layers.clear();
        cars.clear();

        skyPaint = new Paint();
        skyPaint.setShader(new LinearGradient(0, 0, 0, groundY,
                new int[]{0xFF05020E, 0xFF120626, 0xFF2A0B40, 0xFF4E1258},
                new float[]{0f, 0.45f, 0.82f, 1f}, Shader.TileMode.CLAMP));
        glowPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

        int gs = 64;
        glow = new Bitmap[NEON.length];
        for (int i = 0; i < NEON.length; i++) glow[i] = makeGlow(NEON[i], gs);
        glowWhite = makeGlow(0xFFFFF4E0, gs);
        glowRed = makeGlow(0xFFFF2A2A, gs);
        glowAmber = makeGlow(0xFFFFB347, gs);
        moon = makeMoon((int) (90 * s));

        // Estrellas
        int ns = 140;
        starX = new float[ns]; starY = new float[ns]; starP = new float[ns];
        for (int i = 0; i < ns; i++) {
            starX[i] = rnd.nextFloat() * W;
            starY[i] = rnd.nextFloat() * groundY * 0.55f;
            starP[i] = rnd.nextFloat() * 10f;
        }
        // Nubes
        int nc = 5;
        cloudX = new float[nc]; cloudY = new float[nc]; cloudW = new float[nc];
        for (int i = 0; i < nc; i++) {
            cloudX[i] = rnd.nextFloat() * W;
            cloudY[i] = H * (0.08f + rnd.nextFloat() * 0.25f);
            cloudW[i] = W * (0.25f + rnd.nextFloat() * 0.3f);
        }
        // Lluvia
        int nr = 160;
        rainX = new float[nr]; rainY = new float[nr]; rainV = new float[nr];
        for (int i = 0; i < nr; i++) {
            rainX[i] = rnd.nextFloat() * W;
            rainY[i] = rnd.nextFloat() * H;
            rainV[i] = (700 + rnd.nextFloat() * 500) * s;
        }

        // Capas de edificios: lejana, media, cercana
        layers.add(makeLayer(0xFF1D1033, H * 0.12f, H * 0.34f, 60 * s, 150 * s, 6 * s, 0.45f, false, 0.10f));
        layers.add(makeLayer(0xFF120A24, H * 0.16f, H * 0.46f, 90 * s, 200 * s, 14 * s, 0.75f, true, 0.14f));
        layers.add(makeLayer(0xFF07040F, H * 0.22f, H * 0.62f, 140 * s, 290 * s, 26 * s, 1f, true, 0.18f));

        for (int i = 0; i < 7; i++) spawnCar(true);
        ready = true;
    }

    private Layer makeLayer(int color, float minH, float maxH, float minW, float maxW,
                            float speed, float dim, boolean neon, float lit) {
        Layer L = new Layer();
        L.lw = W * 2;
        L.lh = (int) (maxH + 40 * s);
        L.speed = speed;
        L.dim = dim;
        L.bmp = Bitmap.createBitmap(L.lw, L.lh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(L.bmp);
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint dark = new Paint();
        dark.setColor(Theme.lerp(color, 0xFF2A2540, 0.35f));
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStrokeWidth(Math.max(1f, 2f * s));

        float cell = (neon ? 15f : 11f) * s * (0.8f + dim * 0.4f);
        float x = 0;
        while (x < L.lw) {
            float bw = minW + rnd.nextFloat() * (maxW - minW);
            float bh = minH + rnd.nextFloat() * (maxH - minH);
            float top = L.lh - bh;
            int shade = Theme.lerp(color, 0xFF000000, rnd.nextFloat() * 0.35f);
            bp.setColor(shade);

            for (int pass = 0; pass < 2; pass++) {
                float ox = pass == 0 ? 0 : -L.lw;
                if (pass == 1 && x + bw <= L.lw) break;
                c.drawRect(x + ox, top, x + bw + ox, L.lh, bp);
                // remate: escalón superior o antena
                if (rnd.nextFloat() < 0.5f) {
                    float sw = bw * (0.35f + rnd.nextFloat() * 0.35f);
                    float sh = bh * (0.06f + rnd.nextFloat() * 0.1f);
                    float sx = x + ox + (bw - sw) / 2f;
                    c.drawRect(sx, top - sh, sx + sw, top + 1, bp);
                    if (rnd.nextFloat() < 0.6f) {
                        float ah = 30 * s + rnd.nextFloat() * 50 * s;
                        bp.setStrokeWidth(Math.max(1f, 2 * s));
                        c.drawLine(sx + sw / 2f, top - sh, sx + sw / 2f, top - sh - ah, bp);
                        if (pass == 0) {
                            Beacon b = new Beacon();
                            b.x = sx + sw / 2f;
                            b.y = top - sh - ah;
                            b.phase = rnd.nextFloat() * 6f;
                            L.beacons.add(b);
                        }
                    }
                }
                // borde de neón en el techo
                if (neon && rnd.nextFloat() < 0.35f) {
                    int nc = NEON[rnd.nextInt(NEON.length)];
                    edge.setColor(Theme.withAlpha(nc, 170));
                    edge.setShadowLayer(10 * s, 0, 0, nc);
                    c.drawLine(x + ox + 2, top + 2, x + bw + ox - 2, top + 2, edge);
                    if (rnd.nextFloat() < 0.5f) {
                        c.drawLine(x + ox + 2, top + 2, x + ox + 2, top + bh * 0.4f, edge);
                    }
                }
            }

            // ventanas
            float pad = cell * 0.9f;
            int cols = (int) ((bw - pad * 2) / cell);
            int rows = (int) ((bh - pad * 2) / (cell * 1.35f));
            boolean vertical = rnd.nextFloat() < 0.3f;
            for (int r = 0; r < rows; r++) {
                for (int k = 0; k < cols; k++) {
                    float wx = x + pad + k * cell;
                    float wy = top + pad + r * cell * 1.35f;
                    float ww = vertical ? cell * 0.35f : cell * 0.6f;
                    float wh = cell * 0.7f;
                    float dx = wx >= L.lw ? -L.lw : 0;
                    c.drawRect(wx + dx, wy, wx + ww + dx, wy + wh, dark);
                    if (rnd.nextFloat() < lit) {
                        Window w = new Window();
                        w.x = wx + dx;
                        w.y = wy;
                        w.w = ww;
                        w.h = wh;
                        w.color = WINDOW[rnd.nextInt(WINDOW.length)];
                        w.on = rnd.nextFloat() < 0.65f;
                        L.windows.add(w);
                    }
                }
            }

            // letreros de neón en las capas media y cercana
            if (neon && bh > H * 0.25f && rnd.nextFloat() < (dim > 0.9f ? 0.55f : 0.3f)) {
                Sign sg = new Sign();
                sg.colorIdx = rnd.nextInt(NEON.length);
                boolean vert = rnd.nextFloat() < 0.5f;
                float size = (dim > 0.9f ? 34f : 22f) * s;
                sg.bmp = makeSign(SIGNS[rnd.nextInt(SIGNS.length)], NEON[sg.colorIdx], size, vert);
                float sx = x + (bw - sg.bmp.getWidth()) / 2f;
                if (vert) sx = x + (rnd.nextBoolean() ? -sg.bmp.getWidth() * 0.15f : bw - sg.bmp.getWidth() * 0.85f);
                sg.x = sx >= L.lw ? sx - L.lw : sx;
                sg.y = top + bh * (0.12f + rnd.nextFloat() * 0.25f);
                sg.phase = rnd.nextFloat() * 6f;
                L.signs.add(sg);
            }

            x += bw + (rnd.nextFloat() < 0.3f ? rnd.nextFloat() * 20 * s : 0);
        }
        return L;
    }

    private Bitmap makeGlow(int color, int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
        gp.setShader(new RadialGradient(size / 2f, size / 2f, size / 2f,
                new int[]{Theme.withAlpha(color, 255), Theme.withAlpha(color, 90), Theme.withAlpha(color, 0)},
                new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(size / 2f, size / 2f, size / 2f, gp);
        return b;
    }

    private Bitmap makeMoon(int r) {
        int size = r * 6;
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
        mp.setShader(new RadialGradient(size / 2f, size / 2f, size / 2f,
                new int[]{0x55FFD9F2, 0x18B44BFF, 0x00000000}, new float[]{0f, 0.4f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(size / 2f, size / 2f, size / 2f, mp);
        mp.setShader(new RadialGradient(size / 2f - r * 0.3f, size / 2f - r * 0.3f, r * 1.3f,
                new int[]{0xFFFFF6FB, 0xFFE8D2EE}, null, Shader.TileMode.CLAMP));
        c.drawCircle(size / 2f, size / 2f, r, mp);
        mp.setShader(null);
        mp.setColor(0x22B08AC0);
        c.drawCircle(size / 2f - r * 0.35f, size / 2f + r * 0.1f, r * 0.22f, mp);
        c.drawCircle(size / 2f + r * 0.3f, size / 2f - r * 0.3f, r * 0.14f, mp);
        c.drawCircle(size / 2f + r * 0.15f, size / 2f + r * 0.45f, r * 0.1f, mp);
        return b;
    }

    private Bitmap makeSign(String text, int color, float size, boolean vertical) {
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        tp.setTextSize(size);
        tp.setLetterSpacing(vertical ? 0f : 0.12f);
        Paint.FontMetrics fm = tp.getFontMetrics();
        float lineH = fm.descent - fm.ascent;
        int pad = (int) (size * 0.9f);
        int w, h;
        if (vertical) {
            float maxW = 0;
            for (int i = 0; i < text.length(); i++) maxW = Math.max(maxW, tp.measureText(text.substring(i, i + 1)));
            w = (int) (maxW + pad * 2);
            h = (int) (lineH * 0.92f * text.length() + pad * 2);
        } else {
            w = (int) (tp.measureText(text) + pad * 2);
            h = (int) (lineH + pad * 2);
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);

        // marco del letrero
        Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
        frame.setStyle(Paint.Style.STROKE);
        frame.setStrokeWidth(Math.max(1.5f, size * 0.06f));
        frame.setColor(Theme.withAlpha(color, 200));
        frame.setShadowLayer(size * 0.5f, 0, 0, color);
        float inset = pad * 0.45f;
        c.drawRoundRect(new RectF(inset, inset, w - inset, h - inset), size * 0.25f, size * 0.25f, frame);

        Paint glowT = new Paint(tp);
        glowT.setColor(color);
        glowT.setShadowLayer(size * 0.6f, 0, 0, color);
        Paint core = new Paint(tp);
        core.setColor(Theme.lerp(color, 0xFFFFFFFF, 0.65f));

        if (vertical) {
            for (int i = 0; i < text.length(); i++) {
                String ch = text.substring(i, i + 1);
                float cx = (w - tp.measureText(ch)) / 2f;
                float cy = pad - fm.ascent + i * lineH * 0.92f;
                c.drawText(ch, cx, cy, glowT);
                c.drawText(ch, cx, cy, core);
            }
        } else {
            float cx = pad;
            float cy = pad - fm.ascent;
            c.drawText(text, cx, cy, glowT);
            c.drawText(text, cx, cy, glowT);
            c.drawText(text, cx, cy, core);
        }
        return b;
    }

    private void spawnCar(boolean anywhere) {
        Car car = new Car();
        car.right = rnd.nextBoolean();
        float streetH = H - groundY;
        car.y = groundY + streetH * (car.right ? 0.38f : 0.68f);
        float base = (car.right ? 140 : 190) * s;
        car.v = base + rnd.nextFloat() * 120 * s;
        car.len = (car.right ? 70 : 95) * s;
        car.bodyColor = Theme.lerp(0xFF0D0A16, NEON[rnd.nextInt(NEON.length)], 0.12f);
        if (anywhere) car.x = rnd.nextFloat() * W;
        else car.x = car.right ? -car.len - rnd.nextFloat() * W * 0.5f : W + rnd.nextFloat() * W * 0.5f;
        cars.add(car);
    }

    // ===================== Dibujo =====================

    @Override
    protected void onDraw(Canvas canvas) {
        if (!ready) return;
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(0.1f, (now - lastMs) / 1000f);
        lastMs = now;
        t += dt;

        float rain = Math.max(0f, (float) Math.sin(t / 45f) * 1.3f - 0.3f); // la lluvia va y viene

        drawSky(canvas, rain);
        for (int i = 0; i < layers.size(); i++) drawLayer(canvas, layers.get(i), dt);
        drawStreet(canvas, dt);
        drawRain(canvas, dt, rain);
        drawClock(canvas);
    }

    private void drawSky(Canvas c, float rain) {
        c.drawRect(0, 0, W, groundY, skyPaint);

        // brillo del horizonte que respira
        float pulse = 0.5f + 0.5f * (float) Math.sin(t / 9f);
        int hz = Theme.lerp(0xFFB0208C, 0xFF5B2BD6, pulse);
        p.setShader(new LinearGradient(0, groundY - H * 0.35f, 0, groundY,
                Theme.withAlpha(hz, 0), Theme.withAlpha(hz, 110), Shader.TileMode.CLAMP));
        c.drawRect(0, groundY - H * 0.35f, W, groundY, p);
        p.setShader(null);

        // estrellas
        p.setColor(0xFFFFFFFF);
        float starsVis = 1f - rain * 0.8f;
        for (int i = 0; i < starX.length; i++) {
            float tw = 0.5f + 0.5f * (float) Math.sin(t * (0.7f + (i % 7) * 0.2f) + starP[i]);
            p.setAlpha((int) (starsVis * (30 + 150 * tw * tw)));
            float x = (starX[i] - t * 1.5f * s) % W;
            if (x < 0) x += W;
            c.drawCircle(x, starY[i], (i % 5 == 0 ? 1.6f : 1f) * s, p);
        }

        // luna
        p.setAlpha((int) (255 * (1f - rain * 0.5f)));
        c.drawBitmap(moon, W * 0.78f - moon.getWidth() / 2f, H * 0.16f - moon.getHeight() / 2f, p);
        p.setAlpha(255);

        // nubes
        for (int i = 0; i < cloudX.length; i++) {
            cloudX[i] += (6 + i * 2) * s * 0.033f;
            if (cloudX[i] - cloudW[i] > W) cloudX[i] = -cloudW[i];
            dst.set(cloudX[i] - cloudW[i] / 2f, cloudY[i] - cloudW[i] * 0.08f, cloudX[i] + cloudW[i] / 2f, cloudY[i] + cloudW[i] * 0.08f);
            glowPaint.setAlpha((int) (40 + 70 * rain));
            c.drawBitmap(glow[2], null, dst, glowPaint);
        }

        // avión cruzando con luces
        if (planeX < 0 && rnd.nextFloat() < 0.002f) {
            planeX = 0.0001f;
            planeY = H * (0.1f + rnd.nextFloat() * 0.25f);
            planeV = (35 + rnd.nextFloat() * 25) * s;
        }
        if (planeX > 0) {
            planeX += planeV * 0.033f;
            float px = planeX - 40 * s;
            boolean blink = ((int) (t * 1.5f)) % 2 == 0;
            drawGlow(c, glowRed, px, planeY, 18 * s, blink ? 230 : 60);
            drawGlow(c, glowWhite, px + 14 * s, planeY + 2 * s, 12 * s, blink ? 80 : 220);
            if (planeX > W + 80 * s) planeX = -1;
        }
    }

    private void drawLayer(Canvas c, Layer L, float dt) {
        float off = (t * L.speed) % L.lw;
        float top = groundY - L.lh;
        c.drawBitmap(L.bmp, -off, top, null);
        c.drawBitmap(L.bmp, L.lw - off, top, null);

        // ventanas: unas pocas cambian cada instante
        int toggles = Math.max(1, (int) (L.windows.size() * 0.004f));
        for (int i = 0; i < toggles; i++) {
            if (rnd.nextFloat() < 0.6f) {
                Window w = L.windows.get(rnd.nextInt(L.windows.size()));
                w.on = !w.on;
            }
        }
        for (Window w : L.windows) {
            if (!w.on) continue;
            float sx = w.x - off;
            if (sx < -w.w) sx += L.lw;
            if (sx > W) continue;
            p.setColor(w.color);
            p.setAlpha((int) (210 * L.dim));
            c.drawRect(sx, top + w.y, sx + w.w, top + w.y + w.h, p);
        }

        // balizas rojas en las antenas
        for (Beacon b : L.beacons) {
            float sx = b.x - off;
            if (sx < -20) sx += L.lw;
            if (sx > W + 20) continue;
            float on = (float) Math.sin(t * 2.2f + b.phase);
            if (on > 0.3f) drawGlow(c, glowRed, sx, top + b.y, 16 * s * (0.6f + L.dim * 0.5f), (int) (230 * L.dim));
        }

        // letreros de neón
        for (Sign sg : L.signs) {
            float sx = sg.x - off;
            if (sx < -sg.bmp.getWidth()) sx += L.lw;
            if (sx > W) continue;
            if (sg.flickerUntil < t && rnd.nextFloat() < 0.0015f) sg.flickerUntil = t + 0.25f + rnd.nextFloat() * 0.5f;
            float a = 0.82f + 0.18f * (float) Math.sin(t * 1.6f + sg.phase);
            if (sg.flickerUntil > t && rnd.nextFloat() < 0.5f) a *= 0.15f;
            p.setAlpha((int) (255 * a * (0.55f + 0.45f * L.dim)));
            c.drawBitmap(sg.bmp, sx, top + sg.y, p);
            p.setAlpha(255);

            // reflejo en la calle mojada (solo capa cercana)
            if (L.dim > 0.9f) {
                float rw = sg.bmp.getWidth();
                dst.set(sx - rw * 0.1f, groundY + 4 * s, sx + rw * 1.1f, groundY + (H - groundY) * 0.95f);
                glowPaint.setAlpha((int) (70 * a));
                c.drawBitmap(glow[sg.colorIdx], null, dst, glowPaint);
            }
        }
    }

    private void drawStreet(Canvas c, float dt) {
        float streetH = H - groundY;
        p.setShader(new LinearGradient(0, groundY, 0, H, 0xFF0B0716, 0xFF020105, Shader.TileMode.CLAMP));
        c.drawRect(0, groundY, W, H, p);
        p.setShader(null);

        // banqueta con línea de neón
        int curb = Theme.lerp(0xFF22E8FF, 0xFFFF2BD6, 0.5f + 0.5f * (float) Math.sin(t / 7f));
        p.setColor(curb);
        p.setAlpha(170);
        c.drawRect(0, groundY, W, groundY + 2 * s, p);
        dst.set(0, groundY - 10 * s, W, groundY + 14 * s);
        glowPaint.setAlpha(60);
        src.set(0, 28, 64, 36);
        c.drawBitmap(glow[1], src, dst, glowPaint);

        // líneas del carril que se mueven con la cámara
        float laneY = groundY + streetH * 0.53f;
        float dash = 60 * s, gap = 70 * s;
        float off = (t * 40 * s) % (dash + gap);
        p.setColor(0x55FFE9B8);
        for (float x = -off; x < W; x += dash + gap) c.drawRect(x, laneY, x + dash, laneY + 3 * s, p);

        // autos
        for (int i = cars.size() - 1; i >= 0; i--) {
            Car car = cars.get(i);
            car.x += (car.right ? car.v : -car.v) * dt;
            if ((car.right && car.x > W + car.len * 3) || (!car.right && car.x < -car.len * 3)) {
                cars.remove(i);
                continue;
            }
            drawCar(c, car);
        }
        if (cars.size() < 7 && rnd.nextFloat() < 0.03f) spawnCar(false);
    }

    private void drawCar(Canvas c, Car car) {
        float h = car.len * 0.28f;
        float y = car.y;
        float x0 = car.x, x1 = car.x + car.len;
        float front = car.right ? x1 : x0;
        float back = car.right ? x0 : x1;
        float dir = car.right ? 1 : -1;

        // estela de luz trasera
        p.setShader(new LinearGradient(back, 0, back - dir * car.len * 2.2f, 0, 0x88FF2A2A, 0x00FF2A2A, Shader.TileMode.CLAMP));
        float ty = y - h * 0.45f;
        c.drawRect(Math.min(back, back - dir * car.len * 2.2f), ty - 1.5f * s, Math.max(back, back - dir * car.len * 2.2f), ty + 1.5f * s, p);
        p.setShader(null);

        // carrocería
        p.setColor(car.bodyColor);
        dst.set(x0, y - h, x1, y);
        c.drawRoundRect(dst, h * 0.35f, h * 0.35f, p);
        dst.set(x0 + car.len * 0.22f, y - h * 1.55f, x1 - car.len * 0.25f, y - h * 0.8f);
        c.drawRoundRect(dst, h * 0.3f, h * 0.3f, p);
        // reflejo de neón en el techo
        p.setColor(0x33FF2BD6);
        c.drawRect(x0 + car.len * 0.25f, y - h * 1.55f, x1 - car.len * 0.28f, y - h * 1.45f, p);

        // faros y calaveras
        drawGlow(c, glowWhite, front, y - h * 0.5f, 34 * s, 230);
        drawGlow(c, glowRed, back, y - h * 0.45f, 20 * s, 220);

        // haz de luz al frente sobre el piso
        p.setShader(new LinearGradient(front, 0, front + dir * car.len * 1.6f, 0, 0x55FFF4E0, 0x00FFF4E0, Shader.TileMode.CLAMP));
        dst.set(Math.min(front, front + dir * car.len * 1.6f), y - h * 0.7f, Math.max(front, front + dir * car.len * 1.6f), y + h * 0.2f);
        c.drawOval(dst, p);
        p.setShader(null);

        // reflejo en el piso mojado
        drawGlow(c, glowAmber, (x0 + x1) / 2f, y + h * 0.6f, car.len * 0.6f, 40);
    }

    private void drawRain(Canvas c, float dt, float rain) {
        if (rain <= 0.02f) return;
        int n = (int) (rainX.length * Math.min(1f, rain));
        p.setColor(0xFFCFE3FF);
        p.setStrokeWidth(Math.max(1f, 1.2f * s));
        float slant = 0.18f;
        for (int i = 0; i < n; i++) {
            rainY[i] += rainV[i] * dt;
            rainX[i] -= rainV[i] * slant * dt;
            if (rainY[i] > H) {
                rainY[i] = -20 * s;
                rainX[i] = rnd.nextFloat() * W * 1.2f;
            }
            float len = 22 * s;
            p.setAlpha((int) (35 + 35 * rain));
            c.drawLine(rainX[i], rainY[i], rainX[i] + len * slant, rainY[i] - len, p);
            // salpicadura en la calle
            if (rainY[i] > groundY && rnd.nextFloat() < 0.04f) {
                p.setAlpha(60);
                c.drawCircle(rainX[i], rainY[i], 1.5f * s, p);
            }
        }
    }

    private void drawClock(Canvas c) {
        long now = System.currentTimeMillis();
        if (now - lastClock > 1000) {
            lastClock = now;
            Date d = new Date(now);
            clockText = new SimpleDateFormat("h:mm", Locale.getDefault()).format(d);
            dateText = new SimpleDateFormat("EEEE d MMMM", new Locale("es")).format(d).toUpperCase(new Locale("es"));
            // se mueve un poco cada minuto para cuidar la pantalla
            long min = now / 60000;
            clockDriftX = (float) Math.sin(min * 1.7) * 18 * s;
            clockDriftY = (float) Math.cos(min * 1.3) * 12 * s;
        }
        float x = 80 * s + clockDriftX;
        float y = 150 * s + clockDriftY;
        clockPaint.setTextSize(96 * s);
        clockPaint.setShadowLayer(24 * s, 0, 0, 0xAA22E8FF);
        c.drawText(clockText, x, y, clockPaint);
        datePaint.setTextSize(18 * s);
        datePaint.setShadowLayer(10 * s, 0, 0, 0x88FF2BD6);
        c.drawText(dateText, x + 6 * s, y + 42 * s, datePaint);
    }

    private void drawGlow(Canvas c, Bitmap g, float cx, float cy, float r, int alpha) {
        dst.set(cx - r, cy - r, cx + r, cy + r);
        glowPaint.setAlpha(Math.max(0, Math.min(255, alpha)));
        c.drawBitmap(g, null, dst, glowPaint);
    }

    // ===================== Ciclo =====================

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
        lastMs = SystemClock.uptimeMillis();
        post(tick);
    }

    public void stop() {
        running = false;
        removeCallbacks(tick);
    }
}
