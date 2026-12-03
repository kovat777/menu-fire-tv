package com.jose.prisma;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Prisma: pantalla de inicio moderna para el proyector de José.
 * Dos diseños (Cine y Mosaico), seis estilos de color + automático,
 * ventanas rápidas, modo Turbo para liberar memoria y animación ajustable.
 */
public class Prisma extends Activity {

    private static final String NAME = "José";
    private static final String PREFS = "prisma";
    private static final int MAX_FAVS = 4;
    /** Herramientas del sistema que no deben ensuciar la lista (siguen accesibles desde las ventanas). */
    private static final java.util.Set<String> HIDDEN = new java.util.HashSet<>(Arrays.asList(
            "de.szalkowski.activitylauncher", "org.fdroid.fdroid",
            "com.softwinner.tv.factorymenu", "com.softwinner.awsource", "com.android.tv.settings",
            "com.android.settings", "com.htc.support", "com.hisilicon.explorer",
            "com.android.documentsui", "com.htc.luminaos", "com.softwinner.awmanager"));
    private static final String[] DEFAULT_FAVS = {
            "com.netflix.mediaclient",
            "com.google.android.youtube.tv",
    };

    /** Degradados vivos para las ventanas. */
    private static final int[][] VIVID = {
            {0xFFFF2BD6, 0xFF7C3AED},
            {0xFF00E5FF, 0xFF0057FF},
            {0xFF00FFA3, 0xFF009E60},
            {0xFFFFB020, 0xFFFF2E63},
            {0xFFB6FF00, 0xFF00B85C},
            {0xFF8A2BE2, 0xFF2D9CFF},
    };

    private SharedPreferences prefs;
    private float scale;
    private Palette pal;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, App> apps = new LinkedHashMap<>();

    private LiquidBackground bg;
    private LinearLayout content;
    private FrameLayout overlayHost;
    private boolean overlayOpen = false;
    private View focusBeforeOverlay;
    private TextView ramChip, netChip, greeting;

    static class App {
        String pkg;
        String label;
        Drawable icon;
        Drawable banner;
    }

    /** Una acción dentro de una ventana. */
    private static class Action {
        final String glyph, label;
        final int[] colors;
        final Intent intent;
        final Runnable run;

        Action(String glyph, String label, int[] colors, Intent intent, Runnable run) {
            this.glyph = glyph;
            this.label = label;
            this.colors = colors;
            this.intent = intent;
            this.run = run;
        }
    }

    private final Runnable statusTick = new Runnable() {
        @Override
        public void run() {
            updateStatus();
            handler.postDelayed(this, 5000);
        }
    };

    private final Runnable autoTick = new Runnable() {
        @Override
        public void run() {
            if (prefs.getInt("style", -1) == -1) {
                Palette p = Palette.auto();
                if (p != pal) {
                    pal = p;
                    bg.setPalette(pal);
                    if (!overlayOpen) render();
                }
            }
            if (greeting != null) greeting.setText(greetingText());
            handler.postDelayed(this, 60_000);
        }
    };

    // ======================= Ciclo de vida =======================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        int hPx = getResources().getDisplayMetrics().heightPixels;
        int wPx = getResources().getDisplayMetrics().widthPixels;
        // Todo se dibuja a escala de una pantalla de 1280x720, sin importar la densidad.
        scale = Math.min(hPx / 720f, wPx / 1280f);
        pal = Palette.get(prefs.getInt("style", -1));

        FrameLayout root = new FrameLayout(this);
        bg = new LiquidBackground(this);
        bg.setPalette(pal);
        bg.setMode(prefs.getInt("anim", LiquidBackground.VIVA));
        root.addView(bg, match());

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.setClipChildren(false);
        root.addView(scroll, match());

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        // margen seguro: los proyectores recortan un poco los bordes
        content.setPadding(u(64), u(40), u(64), u(44));
        content.setClipChildren(false);
        content.setClipToPadding(false);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        overlayHost = new FrameLayout(this);
        overlayHost.setVisibility(View.GONE);
        root.addView(overlayHost, match());

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadApps();
        if (prefs.getInt("style", -1) == -1) {
            pal = Palette.auto();
            bg.setPalette(pal);
        }
        if (!overlayOpen) render();
        bg.start();
        handler.post(statusTick);
        handler.postDelayed(autoTick, 60_000);
    }

    @Override
    protected void onPause() {
        bg.stop();
        handler.removeCallbacks(statusTick);
        handler.removeCallbacks(autoTick);
        super.onPause();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW) bg.stop();
    }

    @Override
    public void onBackPressed() {
        if (overlayOpen) closeOverlay();
        // en la pantalla principal "Atrás" no hace nada: esto ES el inicio
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            View f = getCurrentFocus();
            if (f != null && f.getTag() instanceof String && apps.containsKey((String) f.getTag())) {
                toggleFav((String) f.getTag());
            } else if (!overlayOpen) {
                showStyle();
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ======================= Pantalla principal =======================

    private void render() {
        View f = getCurrentFocus();
        Object focusTag = f != null ? f.getTag() : null;
        content.removeAllViews();
        content.addView(topBar());
        // espacio flexible: empuja los favoritos hacia abajo, deja respirar el reloj
        content.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1f));
        content.addView(favRow());
        content.addView(dock());
        if (focusTag != null) {
            View again = content.findViewWithTag(focusTag);
            if (again != null) {
                again.requestFocus();
                return;
            }
        }
        handler.post(() -> {
            View first = content.findViewWithTag("fav0");
            if (first == null) first = content.findViewWithTag("dock0");
            if (first != null) first.requestFocus();
        });
    }

    private View favRow() {
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        List<String> favs = favs();
        for (int i = 0; i < favs.size(); i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(u(270), u(160));
            if (i > 0) lp.leftMargin = u(22);
            row.addView(favCard(favs.get(i), i), lp);
        }
        if (favs.isEmpty()) row.addView(emptyFavs(), new LinearLayout.LayoutParams(u(560), u(160)));
        return row;
    }

    private View dock() {
        LinearLayout dock = new LinearLayout(this);
        dock.setClipChildren(false);
        String[][] items = {{"⊞", "Apps"}, {"📽", "Proyector"}, {"🎨", "Estilo"}, {"⚙", "Ajustes"}};
        Runnable[] acts = {this::showDrawer, this::showProjector, this::showStyle, this::showSettings};
        for (int i = 0; i < items.length; i++) {
            final Runnable r = acts[i];
            TextView t = text(items[i][0] + "   " + items[i][1], 16, Color.WHITE, "sans-serif-medium");
            t.setGravity(Gravity.CENTER);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(0x1FFFFFFF);
            shape.setCornerRadius(u(30));
            t.setBackground(shape);
            t.setPadding(u(26), u(12), u(26), u(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) lp.leftMargin = u(14);
            t.setTag("dock" + i);
            focusFx(t, shape, 1.08f);
            t.setOnFocusChangeListener((x, has) -> {
                shape.setColor(has ? pal.accent : 0x1FFFFFFF);
                ((TextView) x).setTextColor(has ? 0xFF0A0A12 : Color.WHITE);
                x.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(150).start();
            });
            t.setOnClickListener(v -> r.run());
            dock.addView(t, lp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = u(30);
        dock.setLayoutParams(lp);
        return dock;
    }

    private View topBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        greeting = text(greetingText(), 15, pal.accent, "sans-serif-medium");
        greeting.setLetterSpacing(0.2f);
        left.addView(greeting);

        LinearLayout clockRow = new LinearLayout(this);
        clockRow.setGravity(Gravity.BOTTOM);
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("h:mm");
        styleText(clock, 96, Color.WHITE, "sans-serif-thin");
        clock.setIncludeFontPadding(false);
        clockRow.addView(clock);
        TextClock ampm = new TextClock(this);
        ampm.setFormat12Hour(" a");
        ampm.setFormat24Hour(" a");
        styleText(ampm, 22, 0x99FFFFFF, "sans-serif-light");
        ampm.setPadding(0, 0, 0, u(16));
        clockRow.addView(ampm);
        left.addView(clockRow);

        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE, d 'de' MMMM");
        date.setFormat24Hour("EEEE, d 'de' MMMM");
        styleText(date, 17, 0x99FFFFFF, "sans-serif-light");
        left.addView(date);
        bar.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout chips = new LinearLayout(this);
        chips.setGravity(Gravity.TOP);
        netChip = chip("…", 0x00FFFFFF);
        ramChip = chip("…", 0x00FFFFFF);
        chips.addView(netChip);
        chips.addView(ramChip);
        bar.addView(chips, new LinearLayout.LayoutParams(-2, -2));
        updateStatus();
        return bar;
    }

    /** Diseño Cine: favoritos grandes arriba y una fila de ventanas de colores. */
    private void renderCine() {
        List<String> favs = favs();
        LinearLayout hero = new LinearLayout(this);
        hero.setClipChildren(false);
        for (int i = 0; i < favs.size(); i++) {
            View card = favCard(favs.get(i), i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, u(190), 1f);
            if (i > 0) lp.leftMargin = u(18);
            hero.addView(card, lp);
        }
        if (favs.isEmpty()) hero.addView(emptyFavs(), new LinearLayout.LayoutParams(-1, u(190)));
        content.addView(hero, new LinearLayout.LayoutParams(-1, -2));

        content.addView(sectionLabel("Ventanas"));
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        List<Action> wins = windows();
        for (int i = 0; i < wins.size(); i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, u(96), 1f);
            if (i > 0) lp.leftMargin = u(14);
            row.addView(windowTile(wins.get(i), i, true), lp);
        }
        content.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Diseño Mosaico: favoritos apilados a la izquierda y ventanas en cuadrícula. */
    private void renderMosaico() {
        LinearLayout split = new LinearLayout(this);
        split.setClipChildren(false);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setClipChildren(false);
        List<String> favs = favs();
        for (int i = 0; i < favs.size(); i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
            if (i > 0) lp.topMargin = u(14);
            left.addView(favCard(favs.get(i), i), lp);
        }
        if (favs.isEmpty()) left.addView(emptyFavs(), new LinearLayout.LayoutParams(-1, 0, 1f));
        split.addView(left, new LinearLayout.LayoutParams(0, u(300), 1.15f));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setClipChildren(false);
        List<Action> wins = windows();
        int cols = 3;
        for (int r = 0; r * cols < wins.size(); r++) {
            LinearLayout line = new LinearLayout(this);
            line.setClipChildren(false);
            for (int c = 0; c < cols; c++) {
                int idx = r * cols + c;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
                if (c > 0) lp.leftMargin = u(14);
                if (idx < wins.size()) line.addView(windowTile(wins.get(idx), idx, false), lp);
                else line.addView(new View(this), lp);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
            if (r > 0) lp.topMargin = u(14);
            right.addView(line, lp);
        }
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, u(300), 2f);
        rp.leftMargin = u(18);
        split.addView(right, rp);
        content.addView(split, new LinearLayout.LayoutParams(-1, -2));
    }

    private View appsRow() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClipChildren(false);
        box.addView(sectionLabel("Tus apps"));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipChildren(false);
        hs.setClipToPadding(false);
        hs.setPadding(u(6), u(6), u(6), u(6));
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        List<String> favs = favs();
        int n = 0;
        for (App a : apps.values()) {
            if (favs.contains(a.pkg)) continue;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(u(124), u(100));
            if (n++ > 0) lp.leftMargin = u(12);
            row.addView(appTile(a), lp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(u(124), u(100));
        if (n > 0) lp.leftMargin = u(12);
        row.addView(allAppsTile(), lp);
        hs.addView(row);
        box.addView(hs);
        return box;
    }

    private View hint() {
        TextView t = text("OK abrir   ·   Mantén OK en una app para hacerla favorita   ·   ☰ estilos",
                12, 0x77FFFFFF, "sans-serif");
        t.setLetterSpacing(0.05f);
        t.setPadding(u(4), u(14), 0, 0);
        return t;
    }

    // ======================= Piezas =======================

    private View favCard(String pkg, int index) {
        App a = apps.get(pkg);
        int[] colors = brandColors(pkg, index);
        FrameLayout card = new FrameLayout(this);
        GradientDrawable shape = gradient(colors, 26);
        card.setBackground(shape);
        card.setClipToOutline(true);

        if (a != null && a.banner != null) {
            ImageView img = new ImageView(this);
            img.setImageDrawable(a.banner);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
            lp.setMargins(u(26), u(22), u(26), u(54));
            card.addView(img, lp);
        } else if (a != null) {
            ImageView img = new ImageView(this);
            img.setImageDrawable(a.icon);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(u(92), u(92), Gravity.CENTER);
            lp.bottomMargin = u(24);
            card.addView(img, lp);
        }

        LinearLayout label = new LinearLayout(this);
        label.setGravity(Gravity.CENTER_VERTICAL);
        label.setPadding(u(22), 0, u(22), u(16));
        TextView play = text("▶", 15, Color.WHITE, "sans-serif-black");
        label.addView(play);
        TextView name = text(a != null ? a.label : "App no instalada", 18, Color.WHITE, "sans-serif-medium");
        name.setPadding(u(10), 0, 0, 0);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        label.addView(name);
        card.addView(label, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        card.setTag("fav" + index);
        focusFx(card, shape, 1.07f);
        card.setOnClickListener(v -> launch(pkg));
        card.setOnLongClickListener(v -> {
            toggleFav(pkg);
            return true;
        });
        return card;
    }

    private View emptyFavs() {
        TextView t = text("Mantén OK sobre una app para ponerla aquí ★", 18, 0xCCFFFFFF, "sans-serif-medium");
        t.setGravity(Gravity.CENTER);
        GradientDrawable shape = gradient(new int[]{0x33FFFFFF, 0x11FFFFFF}, 26);
        t.setBackground(shape);
        t.setTag("fav0");
        focusFx(t, shape, 1.03f);
        t.setOnClickListener(v -> showDrawer());
        return t;
    }

    private View windowTile(Action a, int index, boolean compact) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(compact ? Gravity.CENTER : Gravity.BOTTOM | Gravity.START);
        int pad = u(compact ? 8 : 18);
        tile.setPadding(pad, pad, pad, pad);
        GradientDrawable shape = gradient(a.colors, 22);
        tile.setBackground(shape);

        TextView g = text(a.glyph, compact ? 30 : 38, Color.WHITE, "sans-serif");
        TextView l = text(a.label, compact ? 15 : 19, Color.WHITE, "sans-serif-medium");
        l.setShadowLayer(u(6), 0, u(1), 0x66000000);
        l.setSingleLine(true);
        if (compact) {
            g.setGravity(Gravity.CENTER);
            l.setGravity(Gravity.CENTER);
        }
        tile.addView(g);
        tile.addView(l);

        tile.setTag("win" + index);
        focusFx(tile, shape, 1.08f);
        tile.setOnClickListener(v -> runAction(a));
        return tile;
    }

    private View appTile(App a) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(u(8), u(10), u(8), u(8));
        GradientDrawable shape = gradient(new int[]{0x30FFFFFF, 0x14FFFFFF}, 20);
        tile.setBackground(shape);

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(a.icon);
        tile.addView(icon, new LinearLayout.LayoutParams(u(50), u(50)));
        TextView l = text(a.label, 13, Color.WHITE, "sans-serif-medium");
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, u(8), 0, 0);
        tile.addView(l, new LinearLayout.LayoutParams(-1, -2));

        tile.setTag(a.pkg);
        focusFx(tile, shape, 1.1f);
        tile.setOnClickListener(v -> launch(a.pkg));
        tile.setOnLongClickListener(v -> {
            toggleFav(a.pkg);
            return true;
        });
        return tile;
    }

    private View allAppsTile() {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        GradientDrawable shape = gradient(new int[]{pal.accent2, pal.accent}, 20);
        tile.setBackground(shape);
        TextView g = text("⊞", 30, Color.WHITE, "sans-serif");
        g.setGravity(Gravity.CENTER);
        tile.addView(g);
        TextView l = text("Todas", 13, Color.WHITE, "sans-serif-medium");
        l.setGravity(Gravity.CENTER);
        tile.addView(l);
        tile.setTag("allapps");
        focusFx(tile, shape, 1.1f);
        tile.setOnClickListener(v -> showDrawer());
        return tile;
    }

    // ======================= Ventanas =======================

    private List<Action> windows() {
        List<Action> w = new ArrayList<>();
        w.add(new Action("⊞", "Apps", VIVID[0], null, this::showDrawer));
        w.add(new Action("📽", "Proyector", VIVID[1], null, this::showProjector));
        w.add(new Action("📶", "Conexión", VIVID[2], null, this::showConnect));
        w.add(new Action("🎨", "Estilo", VIVID[3], null, this::showStyle));
        w.add(new Action("⚡", "Turbo", VIVID[4], null, this::turbo));
        w.add(new Action("⚙", "Ajustes", VIVID[5], null, this::showSettings));
        return w;
    }

    private void showProjector() {
        List<Action> list = new ArrayList<>();
        list.add(new Action("🎯", "Enfoque", VIVID[1], pkgIntent("com.hysd.vafocus"), null));
        list.add(new Action("🖼", "Imagen", VIVID[5],
                new Intent(Settings.ACTION_DISPLAY_SETTINGS), null));
        list.add(new Action("🔌", "HDMI", VIVID[3], firstPkgIntent(
                "com.softwinner.awsource", "com.softwinner.awlivetv"), null));
        list.add(new Action("📱", "Misma pantalla", VIVID[0], pkgIntent("com.htc.samescreen"), null));
        list.add(new Action("◉", "AirPlay", VIVID[2], pkgIntent("com.mphotool.airplay"), null));
        list.add(new Action("📁", "Archivos", VIVID[4], firstPkgIntent(
                "com.hisilicon.explorer", "com.android.documentsui"), null));
        list.add(new Action("🔊", "Sonido", VIVID[3], new Intent(Settings.ACTION_SOUND_SETTINGS), null));
        list.add(new Action("◐", "Menú XGODY", VIVID[1],
                new Intent(Settings.ACTION_SETTINGS).setPackage("com.htc.luminaos"), null));
        showActions("📽  Proyector", "Imagen, enfoque, entradas y pantalla del celular", list);
    }

    private void showConnect() {
        List<Action> list = new ArrayList<>();
        list.add(new Action("📶", "Wi-Fi", VIVID[2], new Intent(Settings.ACTION_WIFI_SETTINGS), null));
        list.add(new Action("ᛒ", "Bluetooth", VIVID[1], new Intent(Settings.ACTION_BLUETOOTH_SETTINGS), null));
        list.add(new Action("📱", "Misma pantalla", VIVID[0], pkgIntent("com.htc.samescreen"), null));
        list.add(new Action("◉", "AirPlay", VIVID[5], pkgIntent("com.mphotool.airplay"), null));
        showActions("📶  Conexión", "Internet, parlantes y celular", list);
    }

    private void showSettings() {
        List<Action> list = new ArrayList<>();
        list.add(new Action("⚡", "Turbo", VIVID[4], null, this::turbo));
        list.add(new Action("📶", "Wi-Fi", VIVID[2], new Intent(Settings.ACTION_WIFI_SETTINGS), null));
        list.add(new Action("ᛒ", "Bluetooth", VIVID[1], new Intent(Settings.ACTION_BLUETOOTH_SETTINGS), null));
        list.add(new Action("⚙", "Ajustes", VIVID[5], new Intent(Settings.ACTION_SETTINGS), null));
        list.add(new Action("🤖", "Android", VIVID[2],
                new Intent(Settings.ACTION_SETTINGS).setPackage("com.android.tv.settings"), null));
        list.add(new Action("🕒", "Fecha y hora", VIVID[1], new Intent(Settings.ACTION_DATE_SETTINGS), null));
        list.add(new Action("💾", "Almacenamiento", VIVID[3],
                new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), null));
        list.add(new Action("🧩", "Desarrollador", VIVID[4], new Intent().setComponent(new ComponentName(
                "com.android.tv.settings",
                "com.android.tv.settings.system.development.DevelopmentActivity")), null));
        list.add(new Action("🏠", "Inicio", VIVID[0], new Intent(Settings.ACTION_HOME_SETTINGS), null));
        showActions("⚙  Ajustes", "Todo el sistema a un clic", list);
    }

    private void showActions(String title, String sub, List<Action> actions) {
        LinearLayout panel = panel(title, sub);
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        int shown = 0;
        for (Action a : actions) {
            if (a.run == null && !canStart(a.intent)) continue; // limitación: si la app no existe, no se muestra
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = u(170);
            lp.height = u(108);
            lp.setMargins(u(8), u(8), u(8), u(8));
            View tile = windowTile(a, 100 + shown, true);
            tile.setTag("act" + shown);
            grid.addView(tile, lp);
            shown++;
        }
        if (shown == 0) panel.addView(text("No hay opciones disponibles en este equipo.", 16, 0xCCFFFFFF, "sans-serif"));
        panel.addView(grid);
        openOverlay(panel, -2, -2);
    }

    // ======================= Estilo =======================

    private void showStyle() {
        LinearLayout panel = panel("🎨  Estilo", "Colores, diseño y movimiento");
        int current = prefs.getInt("style", -1);

        panel.addView(smallLabel("Colores"));
        LinearLayout colors = new LinearLayout(this);
        colors.setClipChildren(false);
        colors.addView(styleSwatch(-1, "Auto", Palette.auto(), current == -1));
        for (int i = 0; i < Palette.ALL.length; i++) {
            colors.addView(styleSwatch(i, Palette.ALL[i].name, Palette.ALL[i], current == i));
        }
        panel.addView(colors);

        panel.addView(smallLabel("Movimiento del fondo"));
        LinearLayout anims = new LinearLayout(this);
        anims.setClipChildren(false);
        int an = prefs.getInt("anim", LiquidBackground.VIVA);
        anims.addView(option("✨  Viva", an == 0, () -> setPref("anim", 0)));
        anims.addView(option("🌙  Suave", an == 1, () -> setPref("anim", 1)));
        anims.addView(option("⏸  Quieta", an == 2, () -> setPref("anim", 2)));
        panel.addView(anims);

        openOverlay(panel, -2, -2);
    }

    private View styleSwatch(int index, String name, Palette p, boolean selected) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        GradientDrawable shape = gradient(new int[]{p.orbs[0], p.orbs[2], p.orbs[1]}, 18);
        box.setBackground(shape);
        TextView l = text((selected ? "✓ " : "") + name, 14, Color.WHITE, "sans-serif-medium");
        l.setShadowLayer(u(6), 0, u(1), 0x99000000);
        box.addView(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(u(112), u(72));
        lp.setMargins(u(6), u(6), u(6), u(6));
        box.setLayoutParams(lp);
        box.setTag("style" + index);
        focusFx(box, shape, 1.1f);
        box.setOnClickListener(v -> setPref("style", index));
        return box;
    }

    private View option(String label, boolean selected, Runnable r) {
        TextView t = text((selected ? "✓ " : "") + label, 16, Color.WHITE, "sans-serif-medium");
        t.setGravity(Gravity.CENTER);
        GradientDrawable shape = gradient(selected
                ? new int[]{pal.accent2, pal.accent}
                : new int[]{0x30FFFFFF, 0x18FFFFFF}, 30);
        t.setBackground(shape);
        t.setPadding(u(22), u(12), u(22), u(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(u(6), u(6), u(6), u(6));
        t.setLayoutParams(lp);
        t.setTag("opt" + label);
        focusFx(t, shape, 1.08f);
        t.setOnClickListener(v -> r.run());
        return t;
    }

    private void setPref(String key, int value) {
        prefs.edit().putInt(key, value).apply();
        if (key.equals("style")) {
            pal = Palette.get(value);
            bg.setPalette(pal);
        } else if (key.equals("anim")) {
            bg.setMode(value);
        }
        closeOverlay();
        render();
        showStyle();
        if (key.equals("style")) {
            View again = overlayHost.findViewWithTag("style" + value);
            if (again != null) handler.post(again::requestFocus);
        }
    }

    // ======================= Todas las apps =======================

    private void showDrawer() {
        LinearLayout panel = panel("⊞  Todas las apps",
                "OK abre · Mantén OK para agregar o quitar de favoritos (máx. " + MAX_FAVS + ")");
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipChildren(false);
        sv.setClipToPadding(false);
        sv.setPadding(u(6), u(6), u(6), u(6));
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(6);
        grid.setClipChildren(false);
        List<String> favs = favs();
        for (App a : apps.values()) {
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = u(150);
            lp.height = u(112);
            lp.setMargins(u(7), u(7), u(7), u(7));
            View tile = appTile(a);
            if (favs.contains(a.pkg)) {
                TextView star = text("★", 14, pal.accent, "sans-serif-black");
                ((LinearLayout) tile).addView(star, 0);
            }
            grid.addView(tile, lp);
        }
        sv.addView(grid);
        panel.addView(sv, new LinearLayout.LayoutParams(-2, 0, 1f));
        int h = getResources().getDisplayMetrics().heightPixels;
        openOverlay(panel, -2, (int) (h * 0.88f));
    }

    // ======================= Turbo =======================

    private void turbo() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        long before = availMb();
        for (ApplicationInfo ai : getPackageManager().getInstalledApplications(0)) {
            if (ai.packageName.equals(getPackageName())) continue;
            try {
                am.killBackgroundProcesses(ai.packageName);
            } catch (Exception ignored) {
            }
        }
        System.gc();
        Toast.makeText(this, "⚡ Liberando memoria…", Toast.LENGTH_SHORT).show();
        handler.postDelayed(() -> {
            long gained = Math.max(0, availMb() - before);
            Toast.makeText(this, "⚡ Turbo listo: +" + gained + " MB libres (" + availMb() + " MB)",
                    Toast.LENGTH_LONG).show();
            updateStatus();
        }, 1500);
    }

    // ======================= Overlay (ventanas flotantes) =======================

    private LinearLayout panel(String title, String sub) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setClipChildren(false);
        p.setClipToPadding(false);
        p.setPadding(u(30), u(24), u(30), u(24));
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xF2140F24, 0xF20A0812});
        shape.setCornerRadius(u(30));
        shape.setStroke(u(2), (pal.accent & 0x00FFFFFF) | 0x66000000);
        p.setBackground(shape);
        TextView t = text(title, 28, Color.WHITE, "sans-serif-medium");
        p.addView(t);
        TextView s = text(sub, 14, 0xAAFFFFFF, "sans-serif");
        s.setPadding(0, u(2), 0, u(14));
        p.addView(s);
        return p;
    }

    private void openOverlay(View panel, int w, int h) {
        focusBeforeOverlay = getCurrentFocus();
        overlayHost.removeAllViews();
        View dim = new View(this);
        dim.setBackgroundColor(0xB3000000);
        dim.setClickable(true);
        overlayHost.addView(dim, match());
        overlayHost.addView(panel, new FrameLayout.LayoutParams(w, h, Gravity.CENTER));
        overlayHost.setVisibility(View.VISIBLE);
        overlayOpen = true;
        // limitación corregida: el foco no se "escapa" al fondo mientras la ventana está abierta
        content.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        panel.setAlpha(0f);
        panel.setScaleX(0.92f);
        panel.setScaleY(0.92f);
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220)
                .setInterpolator(new OvershootInterpolator(1.1f)).start();
        handler.post(() -> {
            View first = firstFocusable(panel);
            if (first != null) first.requestFocus();
        });
    }

    private void closeOverlay() {
        overlayHost.removeAllViews();
        overlayHost.setVisibility(View.GONE);
        overlayOpen = false;
        content.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (focusBeforeOverlay != null && focusBeforeOverlay.isAttachedToWindow()) {
            focusBeforeOverlay.requestFocus();
        }
    }

    private View firstFocusable(View v) {
        if (v.isFocusable() && v.getVisibility() == View.VISIBLE) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View f = firstFocusable(g.getChildAt(i));
                if (f != null) return f;
            }
        }
        return null;
    }

    // ======================= Apps y favoritos =======================

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Map<String, App> found = new LinkedHashMap<>();
        String[] cats = {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER};
        for (String cat : cats) {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || found.containsKey(pkg) || HIDDEN.contains(pkg)) continue;
                App a = new App();
                a.pkg = pkg;
                a.label = String.valueOf(ri.loadLabel(pm));
                try {
                    a.icon = ri.loadIcon(pm);
                    Drawable b = ri.activityInfo.loadBanner(pm);
                    if (b == null) b = ri.activityInfo.applicationInfo.loadBanner(pm);
                    a.banner = b;
                } catch (Exception ignored) {
                }
                found.put(pkg, a);
            }
        }
        List<App> sorted = new ArrayList<>(found.values());
        Collections.sort(sorted, (x, y) -> x.label.compareToIgnoreCase(y.label));
        apps.clear();
        for (App a : sorted) apps.put(a.pkg, a);
    }

    private List<String> favs() {
        String saved = prefs.getString("favs", null);
        List<String> list = new ArrayList<>();
        if (saved == null) list.addAll(Arrays.asList(DEFAULT_FAVS));
        else if (!saved.isEmpty()) list.addAll(Arrays.asList(saved.split(",")));
        list.removeIf(p -> !apps.containsKey(p));
        return list;
    }

    private void toggleFav(String pkg) {
        if (!apps.containsKey(pkg)) return;
        List<String> f = favs();
        String label = apps.get(pkg).label;
        if (f.contains(pkg)) {
            f.remove(pkg);
            toast("Quitada de favoritos: " + label);
        } else if (f.size() >= MAX_FAVS) {
            toast("Máximo " + MAX_FAVS + " favoritas. Quita una primero.");
            return;
        } else {
            f.add(pkg);
            toast("★ Favorita: " + label);
        }
        prefs.edit().putString("favs", TextUtils.join(",", f)).apply();
        boolean wasDrawer = overlayOpen;
        if (wasDrawer) closeOverlay();
        render();
        if (wasDrawer) showDrawer();
    }

    private void launch(String pkg) {
        Intent i = pkgIntent(pkg);
        if (i == null || !safeStart(i)) toast("No se pudo abrir");
        else if (overlayOpen) closeOverlay();
    }

    private void runAction(Action a) {
        if (a.run != null) {
            a.run.run();
            return;
        }
        if (!safeStart(a.intent)) toast("No disponible en este proyector");
        else if (overlayOpen) closeOverlay();
    }

    private Intent pkgIntent(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i != null) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    private Intent firstPkgIntent(String... pkgs) {
        for (String p : pkgs) {
            Intent i = pkgIntent(p);
            if (i != null) return i;
        }
        return null;
    }

    private boolean canStart(Intent i) {
        return i != null && i.resolveActivity(getPackageManager()) != null;
    }

    private boolean safeStart(Intent i) {
        if (i == null) return false;
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ======================= Estado =======================

    private void updateStatus() {
        if (ramChip == null) return;
        long mb = availMb();
        ramChip.setText(mb + " MB libres");
        int c = mb > 160 ? 0x1AFFFFFF : 0xCCFF1744;
        ((GradientDrawable) ramChip.getBackground()).setColor(c);

        boolean online = false;
        boolean wifi = false;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            NetworkCapabilities caps = n != null ? cm.getNetworkCapabilities(n) : null;
            if (caps != null) {
                online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
                wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            }
        } catch (Exception ignored) {
        }
        netChip.setText(online ? (wifi ? "Wi-Fi ✓" : "Red ✓") : "Sin internet");
        ((GradientDrawable) netChip.getBackground()).setColor(online ? 0x1AFFFFFF : 0xCCFF1744);
    }

    private long availMb() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.availMem / (1024 * 1024);
    }

    private String greetingText() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String s = (h < 5 || h >= 19) ? "Buenas noches" : (h < 12 ? "Buenos días" : "Buenas tardes");
        return s.toUpperCase() + ", " + NAME.toUpperCase();
    }

    private String styleName() {
        int s = prefs.getInt("style", -1);
        return s == -1 ? "Auto · " + pal.name : pal.name;
    }

    private int[] brandColors(String pkg, int index) {
        if (pkg.contains("netflix")) return new int[]{0xFFE50914, 0xFF2A0004};
        if (pkg.contains("youtube")) return new int[]{0xFFFF0033, 0xFF7C3AED};
        if (pkg.contains("spotify")) return new int[]{0xFF1DB954, 0xFF04361A};
        if (pkg.contains("disney")) return new int[]{0xFF0063E5, 0xFF02153D};
        if (pkg.contains("prime") || pkg.contains("amazon")) return new int[]{0xFF00A8E1, 0xFF0A2540};
        int[] v = VIVID[(index + 3) % VIVID.length];
        return new int[]{v[0], v[1]};
    }

    // ======================= Utilidades visuales =======================

    /** Efecto de foco: crece, se ilumina el borde y sube. Muy visible a distancia. */
    private void focusFx(View v, GradientDrawable shape, float grow) {
        v.setFocusable(true);
        v.setClickable(true);
        shape.setStroke(u(2), 0x22FFFFFF);
        v.setOnFocusChangeListener((x, has) -> {
            shape.setStroke(has ? u(4) : u(2), has ? Color.WHITE : 0x22FFFFFF);
            x.animate().scaleX(has ? grow : 1f).scaleY(has ? grow : 1f)
                    .translationZ(has ? u(18) : 0)
                    .setDuration(160).setInterpolator(new DecelerateInterpolator()).start();
        });
    }

    private GradientDrawable gradient(int[] colors, int radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        g.setCornerRadius(u(radius));
        return g;
    }

    private TextView chip(String s, int color) {
        TextView t = text(s, 13, Color.WHITE, "sans-serif-medium");
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(u(20));
        t.setBackground(g);
        t.setPadding(u(14), u(6), u(14), u(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = u(10);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView sectionLabel(String s) {
        TextView t = text(s.toUpperCase(), 13, 0xB3FFFFFF, "sans-serif-medium");
        t.setLetterSpacing(0.18f);
        t.setPadding(u(4), u(20), 0, u(10));
        return t;
    }

    private TextView smallLabel(String s) {
        TextView t = text(s.toUpperCase(), 12, pal.accent, "sans-serif-medium");
        t.setLetterSpacing(0.15f);
        t.setPadding(u(6), u(14), 0, u(4));
        return t;
    }

    private TextView text(String s, float size, int color, String family) {
        TextView t = new TextView(this);
        t.setText(s);
        styleText(t, size, color, family);
        return t;
    }

    private void styleText(TextView t, float size, int color, String family) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, u(size));
        t.setTextColor(color);
        t.setTypeface(Typeface.create(family, Typeface.NORMAL));
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(-1, -1);
    }

    private int u(float v) {
        return Math.round(v * scale);
    }
}
