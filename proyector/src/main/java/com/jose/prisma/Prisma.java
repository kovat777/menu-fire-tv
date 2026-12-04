package com.jose.prisma;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Prisma Pro · Maracaibo — pantalla de inicio de lujo para el proyector de José.
 * Escenario superior que cambia de color con la app enfocada, fila de apps estilo Apple TV,
 * panel lateral del proyector y bienvenida animada al encender.
 */
public class Prisma extends Activity {

    private static final String NAME = "José";
    private static final String PREFS = "prisma";
    private static final int GOLD = MaracaiboLogo.GOLD;
    private static final int MAX_FAVS = 5;
    private static final String[] DEFAULT_FAVS = {
            "com.netflix.mediaclient", "com.google.android.youtube.tv", "com.anthropic.claude",
    };
    private static final Set<String> HIDDEN = new HashSet<>(Arrays.asList(
            "de.szalkowski.activitylauncher", "org.fdroid.fdroid",
            "com.softwinner.tv.factorymenu", "com.softwinner.awsource", "com.android.tv.settings",
            "com.android.settings", "com.htc.support", "com.hisilicon.explorer",
            "com.android.documentsui", "com.htc.luminaos", "com.softwinner.awmanager"));

    private SharedPreferences prefs;
    private float scale;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, App> apps = new LinkedHashMap<>();

    private HeroBackground bg;
    private FrameLayout stage;
    private FrameLayout overlay;
    private FrameLayout splash;
    private boolean overlayOpen = false;
    private boolean splashPending = false;
    private View focusBeforeOverlay;
    private TextView heroKicker, heroTitle, heroSub;
    private TextView primaryBtn, secondaryBtn;
    private Item heroItem;

    static class App {
        String pkg, label;
        Drawable icon, banner;
    }

    /** Un elemento de la fila: una app o una acción (HDMI, celular…). */
    private static class Item {
        String key, label, kicker, sub;
        int c1, c2;
        App app;
        Runnable action;
    }

    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            splashPending = true;
        }
    };

    // ======================= Ciclo de vida =======================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        int hPx = getResources().getDisplayMetrics().heightPixels;
        int wPx = getResources().getDisplayMetrics().widthPixels;
        scale = Math.min(hPx / 720f, wPx / 1280f);

        FrameLayout root = new FrameLayout(this);
        bg = new HeroBackground(this);
        root.addView(bg, match());
        stage = new FrameLayout(this);
        stage.setClipChildren(false);
        root.addView(stage, match());
        overlay = new FrameLayout(this);
        overlay.setVisibility(View.GONE);
        root.addView(overlay, match());
        splash = new FrameLayout(this);
        splash.setVisibility(View.GONE);
        root.addView(splash, match());
        setContentView(root);

        // ¿encendido nuevo (reinicio)? → bienvenida
        int boots = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        if (boots != prefs.getInt("boots", -2)) {
            prefs.edit().putInt("boots", boots).apply();
            splashPending = true;
        }
        registerReceiver(screenOn, new IntentFilter(Intent.ACTION_SCREEN_ON));
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(screenOn);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadApps();
        if (!overlayOpen) render();
        bg.start();
        if (splashPending) {
            splashPending = false;
            showSplash();
        }
    }

    @Override
    protected void onPause() {
        bg.stop();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (overlayOpen) closeOverlay();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            View f = getCurrentFocus();
            if (f != null && f.getTag() instanceof String && apps.containsKey((String) f.getTag())) {
                toggleFav((String) f.getTag());
            } else if (!overlayOpen) {
                showProjector();
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ======================= Bienvenida =======================

    private void showSplash() {
        splash.removeAllViews();
        splash.setBackgroundColor(0xFF050507);
        splash.setAlpha(1f);
        splash.setVisibility(View.VISIBLE);

        View glow = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setColors(new int[]{0x52F5963C, 0x2EC42840, 0x00000000});
        g.setGradientRadius(u(300));
        glow.setBackground(g);
        glow.setAlpha(0.55f);
        splash.addView(glow, new FrameLayout.LayoutParams(u(600), u(600), Gravity.CENTER));
        glow.animate().scaleX(1.12f).scaleY(1.12f).alpha(0.9f).setDuration(3000).start();

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        MaracaiboLogo logo = new MaracaiboLogo(this, 1.6f);
        logo.setProgress(0f);
        col.addView(logo, new LinearLayout.LayoutParams(u(200), u(125)));

        TextView word = text("MARACAIBO", 44, Color.WHITE, "sans-serif");
        word.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        word.setLetterSpacing(0.4f);
        word.setPadding(u(18), u(22), 0, 0);
        TextView tag = text("CINE EN CASA", 15, 0x8CFFFFFF, "sans-serif");
        tag.setLetterSpacing(0.4f);
        tag.setPadding(0, u(14), 0, 0);
        TextView hello = text(greeting() + ", " + NAME, 26, 0xE6FFFFFF, "sans-serif-light");
        hello.setPadding(0, u(40), 0, 0);
        for (TextView t : new TextView[]{word, tag, hello}) {
            t.setGravity(Gravity.CENTER);
            t.setAlpha(0f);
            t.setTranslationY(u(16));
            col.addView(t);
        }
        splash.addView(col, new FrameLayout.LayoutParams(-1, -1));

        final long start = System.currentTimeMillis();
        final DecelerateInterpolator ease = new DecelerateInterpolator();
        handler.post(new Runnable() {
            @Override
            public void run() {
                float p = (System.currentTimeMillis() - start) / 1900f;
                logo.setProgress(ease.getInterpolation(Math.min(1f, p)));
                if (p < 1f) handler.postDelayed(this, 16);
            }
        });
        word.animate().alpha(1f).translationY(0).setStartDelay(900).setDuration(900).start();
        tag.animate().alpha(1f).translationY(0).setStartDelay(1200).setDuration(900).start();
        hello.animate().alpha(1f).translationY(0).setStartDelay(1700).setDuration(900).start();
        handler.postDelayed(() -> splash.animate().alpha(0f).setDuration(700)
                .withEndAction(() -> {
                    splash.setVisibility(View.GONE);
                    splash.removeAllViews();
                }).start(), 4200);
    }

    // ======================= Inicio =======================

    private void render() {
        View f = getCurrentFocus();
        Object focusTag = f != null ? f.getTag() : null;
        stage.removeAllViews();

        // marca
        LinearLayout brand = new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.addView(new MaracaiboLogo(this, 2.4f), new LinearLayout.LayoutParams(u(44), u(28)));
        TextView word = text("MARACAIBO", 17, Color.WHITE, "sans-serif");
        word.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        word.setLetterSpacing(0.35f);
        word.setPadding(u(12), 0, 0, 0);
        brand.addView(word);
        stage.addView(brand, at(64, 34, -2, -2));

        // hora
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm a");
        clock.setFormat24Hour("h:mm a");
        styleText(clock, 17, 0xD9FFFFFF, "sans-serif-medium");
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        clp.topMargin = u(36);
        clp.rightMargin = u(64);
        stage.addView(clock, clp);

        // escenario
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setClipChildren(false);
        heroKicker = text("", 15, 0x99FFFFFF, "sans-serif-medium");
        heroTitle = text("", 54, Color.WHITE, "sans-serif");
        heroTitle.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        heroTitle.setLetterSpacing(-0.02f);
        heroTitle.setSingleLine(true);
        heroTitle.setEllipsize(TextUtils.TruncateAt.END);
        heroTitle.setPadding(0, u(10), 0, 0);
        heroSub = text("", 18, 0xB3FFFFFF, "sans-serif");
        hero.addView(heroKicker);
        hero.addView(heroTitle);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.topMargin = u(12);
        hero.addView(heroSub, sp);
        LinearLayout btns = new LinearLayout(this);
        btns.setClipChildren(false);
        primaryBtn = pill("▶  Reproducir", true);
        secondaryBtn = pill("Abrir app", false);
        primaryBtn.setTag("play");
        secondaryBtn.setTag("open");
        primaryBtn.setOnClickListener(v -> runItem(heroItem));
        secondaryBtn.setOnClickListener(v -> runItem(heroItem));
        btns.addView(primaryBtn);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(-2, -2);
        b2.leftMargin = u(12);
        btns.addView(secondaryBtn, b2);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.topMargin = u(22);
        hero.addView(btns, bp);
        stage.addView(hero, at(64, 150, 620, -2));

        // fila de apps
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipChildren(false);
        hs.setClipToPadding(false);
        hs.setPadding(u(14), u(14), u(14), 0);
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        List<Item> items = items();
        for (int i = 0; i < items.size(); i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(u(172), -2);
            if (i > 0) lp.leftMargin = u(24);
            row.addView(tile(items.get(i), i), lp);
        }
        hs.addView(row);
        stage.addView(hs, at(50, 434, 1180, 170));

        // cápsulas inferiores
        LinearLayout bottom = new LinearLayout(this);
        bottom.setClipChildren(false);
        TextView all = pill("⊞   Todas las apps", false);
        all.setTag("pill-apps");
        all.setOnClickListener(v -> showDrawer());
        TextView proj = pill("◎   Imagen y enfoque", false);
        proj.setTag("pill-proj");
        proj.setOnClickListener(v -> showProjector());
        TextView set = pill("⚙   Ajustes", false);
        set.setTag("pill-set");
        set.setOnClickListener(v -> showSettings());
        bottom.addView(all);
        for (TextView t : new TextView[]{proj, set}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = u(12);
            bottom.addView(t, lp);
        }
        stage.addView(bottom, at(64, 618, -2, -2));

        if (!items.isEmpty()) setHero(items.get(0));
        View again = focusTag != null ? stage.findViewWithTag(focusTag) : null;
        View target = again != null ? again : stage.findViewWithTag("tile0");
        if (target != null) handler.post(target::requestFocus);
    }

    private List<Item> items() {
        List<Item> list = new ArrayList<>();
        for (String pkg : favs()) {
            App a = apps.get(pkg);
            Item it = new Item();
            it.key = pkg;
            it.app = a;
            it.label = a.label;
            if (pkg.contains("netflix")) {
                it.kicker = "Seguir viendo";
                it.sub = "Tu próxima historia te espera.";
                it.c1 = 0xFFC42840;
                it.c2 = 0xFFF5963C;
            } else if (pkg.contains("youtube")) {
                it.kicker = "Ver ahora";
                it.sub = "Videos, música y en vivo.";
                it.c1 = 0xFFFF2D55;
                it.c2 = 0xFFB0306A;
            } else if (pkg.contains("claude")) {
                it.kicker = "Pregúntale a Claude";
                it.sub = "Tu asistente, en pantalla grande.";
                it.c1 = 0xFFD97757;
                it.c2 = 0xFFF5C26B;
            } else {
                it.kicker = "Abrir";
                it.sub = "Lista para usar.";
                it.c1 = 0xFF7B4BD6;
                it.c2 = 0xFFC42840;
            }
            list.add(it);
        }
        Intent hdmi = firstPkgIntent("com.softwinner.awsource", "com.softwinner.awlivetv");
        if (hdmi != null) {
            list.add(action("HDMI", "Entrada", "Consola, laptop o TV box.", 0xFF3A5BA0, 0xFF1E2A4A,
                    () -> safeStart(hdmi)));
        }
        Intent cel = firstPkgIntent("com.htc.samescreen", "com.mphotool.airplay");
        if (cel != null) {
            list.add(action("Celular", "Pantalla del celular", "Proyecta tu iPhone con AirPlay.",
                    0xFF7B4BD6, 0xFF3A2A80, () -> safeStart(cel)));
        }
        return list;
    }

    private Item action(String label, String kicker, String sub, int c1, int c2, Runnable r) {
        Item it = new Item();
        it.key = "act-" + label;
        it.label = label;
        it.kicker = kicker;
        it.sub = sub;
        it.c1 = c1;
        it.c2 = c2;
        it.action = r;
        return it;
    }

    private void setHero(Item it) {
        heroItem = it;
        heroKicker.setText(it.kicker);
        heroTitle.setText(it.label);
        heroSub.setText(it.sub);
        boolean isApp = it.app != null;
        primaryBtn.setText(isApp ? "▶  Reproducir" : "▶  Abrir");
        secondaryBtn.setVisibility(isApp ? View.VISIBLE : View.GONE);
        bg.setColors(it.c1, it.c2);
    }

    private View tile(Item it, int index) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setClipChildren(false);

        FrameLayout card = new FrameLayout(this);
        boolean hasBanner = it.app != null && it.app.banner != null;
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                hasBanner ? new int[]{0xFF1A1A1F, 0xFF101014} : new int[]{darken(it.c1), darken(it.c2)});
        shape.setCornerRadius(u(16));
        card.setBackground(shape);
        card.setClipToOutline(true);

        if (hasBanner) {
            ImageView img = new ImageView(this);
            img.setImageDrawable(it.app.banner);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(img, new FrameLayout.LayoutParams(-1, -1));
        } else if (it.app != null) {
            ImageView img = new ImageView(this);
            img.setImageDrawable(it.app.icon);
            card.addView(img, new FrameLayout.LayoutParams(u(56), u(56), Gravity.CENTER));
        } else {
            TextView g = text(it.label.equals("HDMI") ? "▭" : "▯", 30, Color.WHITE, "sans-serif-light");
            g.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
            gp.bottomMargin = u(14);
            card.addView(g, gp);
            TextView l = text(it.label, 14, Color.WHITE, "sans-serif-medium");
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            lp.bottomMargin = u(12);
            card.addView(l, lp);
        }
        col.addView(card, new LinearLayout.LayoutParams(u(172), u(103)));

        TextView name = text(it.label, 15, Color.WHITE, "sans-serif-medium");
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        name.setAlpha(0f);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = u(18);
        col.addView(name, np);

        card.setFocusable(true);
        String tag = index == 0 ? "tile0" : (it.app != null ? it.app.pkg : it.key);
        card.setTag(tag);
        card.setOnFocusChangeListener((v, has) -> {
            v.animate().scaleX(has ? 1.14f : 1f).scaleY(has ? 1.14f : 1f)
                    .translationZ(has ? u(24) : 0).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator()).start();
            shape.setStroke(has ? u(2) : 0, 0x55FFFFFF);
            name.animate().alpha(has ? 1f : 0f).setDuration(180).start();
            if (has) setHero(it);
        });
        card.setOnClickListener(v -> runItem(it));
        if (it.app != null) {
            final String pkg = it.app.pkg;
            card.setOnLongClickListener(v -> {
                toggleFav(pkg);
                return true;
            });
        }
        return col;
    }

    private void runItem(Item it) {
        if (it == null) return;
        if (it.action != null) it.action.run();
        else if (it.app != null) launch(it.app.pkg);
    }

    // ======================= Paneles =======================

    private void showProjector() {
        LinearLayout p = sidePanel("PROYECTOR", "Imagen y entrada");
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        grid.setClipChildren(false);
        int n = 0;
        n += gridTile(grid, "◎", "Enfoque automático", pkgIntent("com.hysd.vafocus"), null, n);
        n += gridTile(grid, "⬒", "Corregir forma", new Intent(Settings.ACTION_DISPLAY_SETTINGS), null, n);
        n += gridTile(grid, "▭", "HDMI",
                firstPkgIntent("com.softwinner.awsource", "com.softwinner.awlivetv"), null, n);
        n += gridTile(grid, "▯", "Pantalla del celular",
                firstPkgIntent("com.htc.samescreen", "com.mphotool.airplay"), null, n);
        p.addView(grid);

        p.addView(label("VOLUMEN  ·  ◀ ▶"));
        p.addView(volumeBar());

        p.addView(label("CONEXIÓN"));
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.addView(chip("Wi-Fi", new Intent(Settings.ACTION_WIFI_SETTINGS)));
        row.addView(chip("Bluetooth", new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        row.addView(chip("Sonido", new Intent(Settings.ACTION_SOUND_SETTINGS)));
        p.addView(row);
        openSide(p);
    }

    private void showSettings() {
        LinearLayout p = sidePanel("AJUSTES", "Sistema");
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        grid.setClipChildren(false);
        int n = 0;
        n += gridTile(grid, "⚡", "Turbo · liberar RAM", null, this::turbo, n);
        n += gridTile(grid, "⚙", "Ajustes", new Intent(Settings.ACTION_SETTINGS), null, n);
        n += gridTile(grid, "◷", "Fecha y hora", new Intent(Settings.ACTION_DATE_SETTINGS), null, n);
        n += gridTile(grid, "▤", "Almacenamiento", new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), null, n);
        n += gridTile(grid, "⌘", "Desarrollador", new Intent().setComponent(new ComponentName(
                "com.android.tv.settings",
                "com.android.tv.settings.system.development.DevelopmentActivity")), null, n);
        n += gridTile(grid, "⌂", "Pantalla de inicio", new Intent(Settings.ACTION_HOME_SETTINGS), null, n);
        p.addView(grid);
        TextView ram = text(availMb() + " MB de memoria libre", 14, 0x99FFFFFF, "sans-serif");
        ram.setPadding(0, u(16), 0, 0);
        p.addView(ram);
        openSide(p);
    }

    /** Agrega un botón al panel. Devuelve 1 si lo agregó (0 si la función no existe en el equipo). */
    private int gridTile(GridLayout grid, String glyph, String label, Intent intent, Runnable run, int pos) {
        if (run == null && !canStart(intent)) return 0;
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(u(18), u(14), u(18), u(14));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0x14FFFFFF);
        shape.setCornerRadius(u(16));
        t.setBackground(shape);
        TextView g = text(glyph, 22, Color.WHITE, "sans-serif");
        TextView l = text(label, 15, Color.WHITE, "sans-serif-medium");
        l.setPadding(0, u(14), 0, 0);
        t.addView(g);
        t.addView(l);
        t.setFocusable(true);
        t.setTag("pt-" + pos);
        t.setOnFocusChangeListener((v, has) -> {
            shape.setColor(has ? 0xFFF2F4F8 : 0x14FFFFFF);
            g.setTextColor(has ? 0xFF0B0D12 : Color.WHITE);
            l.setTextColor(has ? 0xFF0B0D12 : Color.WHITE);
        });
        t.setOnClickListener(v -> {
            if (run != null) run.run();
            else if (safeStart(intent)) closeOverlay();
        });
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = u(189);
        lp.height = u(92);
        lp.setMargins(0, 0, u(12), u(12));
        grid.addView(t, lp);
        return 1;
    }

    private View volumeBar() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int fullW = u(390);
        FrameLayout bar = new FrameLayout(this);
        GradientDrawable track = new GradientDrawable();
        track.setColor(0x1AFFFFFF);
        track.setCornerRadius(u(8));
        bar.setBackground(track);
        View fill = new View(this);
        GradientDrawable fd = new GradientDrawable();
        fd.setColor(GOLD);
        fd.setCornerRadius(u(8));
        fill.setBackground(fd);
        bar.addView(fill, new FrameLayout.LayoutParams(u(14), -1));
        TextView val = text("", 13, Color.WHITE, "sans-serif-medium");
        FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL);
        vp.rightMargin = u(12);
        bar.addView(val, vp);
        Runnable refresh = () -> {
            int v = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            ViewGroup.LayoutParams flp = fill.getLayoutParams();
            flp.width = Math.max(u(14), fullW * v / max);
            fill.setLayoutParams(flp);
            val.setText(Math.round(100f * v / max) + " %");
        };
        refresh.run();
        bar.setFocusable(true);
        bar.setTag("volume");
        bar.setOnFocusChangeListener((v, has) -> track.setStroke(has ? u(2) : 0, Color.WHITE));
        bar.setOnKeyListener((v, code, ev) -> {
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        code == KeyEvent.KEYCODE_DPAD_RIGHT ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
                refresh.run();
                return true;
            }
            return false;
        });
        bar.setLayoutParams(new LinearLayout.LayoutParams(fullW, u(34)));
        return bar;
    }

    private TextView chip(String s, Intent intent) {
        TextView t = pill(s, false);
        t.setTag("chip-" + s);
        t.setOnClickListener(v -> {
            if (safeStart(intent)) closeOverlay();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = u(8);
        t.setLayoutParams(lp);
        return t;
    }

    private LinearLayout sidePanel(String kicker, String title) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(u(40), u(44), u(28), u(40));
        p.setClipChildren(false);
        p.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xF50E0C0E, 0xF5080708}));
        TextView k = text(kicker, 13, GOLD, "sans-serif-medium");
        k.setLetterSpacing(0.25f);
        p.addView(k);
        TextView t = text(title, 32, Color.WHITE, "sans-serif-medium");
        t.setPadding(0, u(8), 0, u(24));
        p.addView(t);
        return p;
    }

    private TextView label(String s) {
        TextView t = text(s, 13, 0xFF8A93A2, "sans-serif-medium");
        t.setLetterSpacing(0.15f);
        t.setPadding(0, u(14), 0, u(10));
        return t;
    }

    private void openSide(LinearLayout panel) {
        openOverlay(panel, new FrameLayout.LayoutParams(u(470), -1, Gravity.END), true);
    }

    private void showDrawer() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(u(64), u(44), u(64), u(20));
        p.setBackgroundColor(0xF5050507);
        TextView k = text("TODAS LAS APPS", 13, GOLD, "sans-serif-medium");
        k.setLetterSpacing(0.25f);
        p.addView(k);
        TextView h = text("Mantén OK sobre una app para agregarla o quitarla de la fila principal",
                15, 0x99FFFFFF, "sans-serif");
        h.setPadding(0, u(8), 0, u(16));
        p.addView(h);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.setClipChildren(false);
        sv.setPadding(u(14), u(14), u(14), u(14));
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);
        grid.setClipChildren(false);
        List<String> favs = favs();
        for (App a : apps.values()) {
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setClipChildren(false);
            FrameLayout card = new FrameLayout(this);
            GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFF1C1C22, 0xFF121216});
            shape.setCornerRadius(u(16));
            card.setBackground(shape);
            card.setClipToOutline(true);
            ImageView img = new ImageView(this);
            if (a.banner != null) {
                img.setImageDrawable(a.banner);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                card.addView(img, new FrameLayout.LayoutParams(-1, -1));
            } else {
                img.setImageDrawable(a.icon);
                card.addView(img, new FrameLayout.LayoutParams(u(52), u(52), Gravity.CENTER));
            }
            cell.addView(card, new LinearLayout.LayoutParams(u(172), u(103)));
            boolean fav = favs.contains(a.pkg);
            TextView name = text((fav ? "★ " : "") + a.label, 14, fav ? GOLD : 0xCCFFFFFF, "sans-serif-medium");
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setGravity(Gravity.CENTER);
            name.setPadding(0, u(14), 0, 0);
            cell.addView(name, new LinearLayout.LayoutParams(-1, -2));
            card.setFocusable(true);
            card.setTag(a.pkg);
            card.setOnFocusChangeListener((v, has) -> {
                v.animate().scaleX(has ? 1.1f : 1f).scaleY(has ? 1.1f : 1f)
                        .translationZ(has ? u(20) : 0).setDuration(160).start();
                shape.setStroke(has ? u(2) : 0, 0x88FFFFFF);
            });
            card.setOnClickListener(v -> launch(a.pkg));
            card.setOnLongClickListener(v -> {
                toggleFav(a.pkg);
                return true;
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = u(196);
            lp.setMargins(0, 0, u(14), u(22));
            grid.addView(cell, lp);
        }
        sv.addView(grid);
        p.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        openOverlay(p, new FrameLayout.LayoutParams(-1, -1), false);
    }

    // ======================= Overlay =======================

    private void openOverlay(View panel, FrameLayout.LayoutParams lp, boolean slide) {
        focusBeforeOverlay = getCurrentFocus();
        overlay.removeAllViews();
        View dim = new View(this);
        dim.setBackgroundColor(0x99000000);
        dim.setClickable(true);
        overlay.addView(dim, match());
        overlay.addView(panel, lp);
        overlay.setVisibility(View.VISIBLE);
        overlayOpen = true;
        stage.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        if (slide) {
            panel.setTranslationX(u(470));
            panel.animate().translationX(0).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();
        } else {
            panel.setAlpha(0f);
            panel.animate().alpha(1f).setDuration(200).start();
        }
        handler.post(() -> {
            View first = firstFocusable(panel);
            if (first != null) first.requestFocus();
        });
    }

    private void closeOverlay() {
        overlay.removeAllViews();
        overlay.setVisibility(View.GONE);
        overlayOpen = false;
        stage.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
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

    // ======================= Apps =======================

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Map<String, App> found = new LinkedHashMap<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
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
        String saved = prefs.getString("favs3", null);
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
            toast("Quitada de la fila: " + label);
        } else if (f.size() >= MAX_FAVS) {
            toast("Máximo " + MAX_FAVS + ". Quita una primero.");
            return;
        } else {
            f.add(pkg);
            toast("★ Agregada: " + label);
        }
        prefs.edit().putString("favs3", TextUtils.join(",", f)).apply();
        boolean drawer = overlayOpen;
        if (drawer) closeOverlay();
        render();
        if (drawer) showDrawer();
    }

    private void launch(String pkg) {
        Intent i = pkgIntent(pkg);
        if (i == null || !safeStart(i)) toast("No se pudo abrir");
        else if (overlayOpen) closeOverlay();
    }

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
        handler.postDelayed(() -> toast("⚡ Turbo: +" + Math.max(0, availMb() - before)
                + " MB · " + availMb() + " MB libres"), 1500);
    }

    private long availMb() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.availMem / (1024 * 1024);
    }

    private Intent pkgIntent(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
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
            toast("No disponible en este proyector");
            return false;
        }
    }

    // ======================= Utilidades =======================

    private String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return (h < 5 || h >= 19) ? "Buenas noches" : (h < 12 ? "Buenos días" : "Buenas tardes");
    }

    private TextView pill(String s, boolean primary) {
        TextView t = text(s, 16, primary ? 0xFF050507 : 0xE6FFFFFF, "sans-serif-medium");
        GradientDrawable g = new GradientDrawable();
        g.setColor(primary ? Color.WHITE : 0x24FFFFFF);
        g.setCornerRadius(u(40));
        t.setBackground(g);
        t.setPadding(u(24), u(12), u(24), u(12));
        t.setFocusable(true);
        t.setOnFocusChangeListener((v, has) -> {
            if (!primary) {
                g.setColor(has ? Color.WHITE : 0x24FFFFFF);
                ((TextView) v).setTextColor(has ? 0xFF050507 : 0xE6FFFFFF);
            } else {
                g.setStroke(has ? u(3) : 0, GOLD);
            }
            v.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).setDuration(150).start();
        });
        return t;
    }

    private static int darken(int c) {
        float[] hsv = new float[3];
        Color.colorToHSV(c, hsv);
        hsv[2] *= 0.55f;
        return Color.HSVToColor(hsv);
    }

    private FrameLayout.LayoutParams at(int x, int y, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w < 0 ? w : u(w), h < 0 ? h : u(h));
        lp.leftMargin = u(x);
        lp.topMargin = u(y);
        return lp;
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
        t.setIncludeFontPadding(false);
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
