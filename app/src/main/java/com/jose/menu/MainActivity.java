package com.jose.menu;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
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
import android.view.animation.AccelerateDecelerateInterpolator;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {

    static final String PREFS = "menu";
    static final String KEY_FAVS = "favs";
    static final String KEY_BYPASS = "bypass";

    private static final String NAME = "José";
    private static final int COLUMNS = 5;

    private static final String[] DEFAULT_FAVS = {
            "com.netflix.ninja",
            "com.amazon.firetv.youtube",
            "com.google.android.youtube.tv",
            "com.peacocktv.peacockandroid",
            "com.disney.disneyplus",
            "com.wbd.stream",
            "com.hbo.hbonow",
            "com.hulu.plus",
            "com.spotify.tv.android",
            "com.amazon.cloud9",
    };

    private SharedPreferences prefs;
    private float dp;
    private final Map<String, AppEntry> apps = new LinkedHashMap<>();
    private final Map<String, Bitmap> blurCache = new HashMap<>();

    private ImageView backA, backB;
    private boolean showingA = true;
    private String backPkg = null;

    private TextView heroTitle, heroSub, greeting, subline, homePill;
    private AnimatedBackground animBg;
    private View heroLine;
    private final List<TextView> accentLabels = new ArrayList<>();
    private Theme theme;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final long IDLE_MS = 3 * 60_000;
    private final Runnable idleSaver = () -> startActivity(new Intent(this, CityActivity.class));

    private final Runnable themeTick = new Runnable() {
        @Override
        public void run() {
            applyTheme();
            handler.postDelayed(this, 60_000);
        }
    };
    private LinearLayout favRow;
    private GridLayout grid;
    private ScrollView scroll;

    static class AppEntry {
        String pkg;
        String label;
        Drawable banner;
        Drawable icon;
    }

    // ================= Ciclo de vida =================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        dp = getResources().getDisplayMetrics().density;
        theme = Theme.now(NAME);

        FrameLayout root = new FrameLayout(this);
        animBg = new AnimatedBackground(this);
        root.addView(animBg, match());

        // Fondo con los colores de la app seleccionada (doble capa para desvanecer)
        backA = backdropView();
        backB = backdropView();
        root.addView(backA, match());
        root.addView(backB, match());

        // Velo para que el texto siempre se lea
        View veil = new View(this);
        GradientDrawable veilBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x33000000, 0x88040405, 0xF2040405, 0xFF040405});
        veil.setBackground(veilBg);
        root.addView(veil, match());
        View side = new View(this);
        side.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xCC040405, 0x00040405, 0x00040405}));
        root.addView(side, match());

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.setClipChildren(false);
        scroll.setSmoothScrollingEnabled(true);
        root.addView(scroll, match());

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(64), px(34), px(64), px(48));
        col.setClipChildren(false);
        col.setClipToPadding(false);
        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        col.addView(buildTopBar());
        col.addView(buildHero());
        col.addView(buildDock());

        col.addView(sectionLabel("Biblioteca"));
        grid = new GridLayout(this);
        grid.setColumnCount(COLUMNS);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        grid.setPadding(0, px(8), 0, px(8));
        col.addView(grid);

        TextView hint = new TextView(this);
        hint.setText("☰  agregar o quitar de favoritos");
        hint.setTextColor(0x55FFFFFF);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hint.setLetterSpacing(0.08f);
        hint.setPadding(px(4), px(22), 0, 0);
        col.addView(hint);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        prefs.edit().putBoolean(KEY_BYPASS, false).apply();
        homePill.setText(isHomeServiceOn() ? "Amazon" : "Activar inicio");
        loadApps();
        render(null);
        handler.removeCallbacks(themeTick);
        handler.post(themeTick);
        resetIdle();
    }

    private void resetIdle() {
        handler.removeCallbacks(idleSaver);
        handler.postDelayed(idleSaver, IDLE_MS);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        resetIdle();
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(themeTick);
        handler.removeCallbacks(idleSaver);
        super.onPause();
    }

    /** Aplica los colores, partículas y saludo de este momento del día. */
    private void applyTheme() {
        theme = Theme.now(NAME);
        animBg.setTheme(theme);
        greeting.setText(theme.greeting);
        greeting.setTextColor(theme.accent);
        subline.setText(theme.subline);
        heroLine.setBackgroundColor(theme.accent);
        for (TextView t : accentLabels) t.setTextColor(Theme.withAlpha(theme.accent, 0x99));
    }

    @Override
    public void onBackPressed() {
        scroll.smoothScrollTo(0, 0);
        if (favRow.getChildCount() > 0) favRow.getChildAt(0).requestFocus();
    }

    // ================= Partes de la pantalla =================

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout greetBox = new LinearLayout(this);
        greetBox.setOrientation(LinearLayout.VERTICAL);
        greeting = new TextView(this);
        greeting.setTextColor(theme.accent);
        greeting.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        greeting.setLetterSpacing(0.32f);
        greeting.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        greetBox.addView(greeting);
        subline = new TextView(this);
        subline.setTextColor(0x77FFFFFF);
        subline.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subline.setLetterSpacing(0.06f);
        subline.setPadding(0, px(4), 0, 0);
        greetBox.addView(subline);
        bar.addView(greetBox);

        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView city = pill("Ciudad", v -> startActivity(new Intent(this, CityActivity.class)));
        bar.addView(city);
        homePill = pill("Amazon", v -> onHomePill());
        ((LinearLayout.LayoutParams) homePill.getLayoutParams()).leftMargin = px(10);
        bar.addView(homePill);
        TextView settings = pill("Ajustes", v -> safeStart(new Intent(Settings.ACTION_SETTINGS)));
        ((LinearLayout.LayoutParams) settings.getLayoutParams()).leftMargin = px(10);
        bar.addView(settings);

        View divider = new View(this);
        divider.setBackgroundColor(0x33FFFFFF);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(px(1), px(30));
        dlp.leftMargin = px(22);
        dlp.rightMargin = px(22);
        bar.addView(divider, dlp);

        LinearLayout timeBox = new LinearLayout(this);
        timeBox.setOrientation(LinearLayout.VERTICAL);
        timeBox.setGravity(Gravity.END);

        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextColor(0xFFFFFFFF);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        clock.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        clock.setIncludeFontPadding(false);
        timeBox.addView(clock);

        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEE d MMM");
        date.setFormat24Hour("EEE d MMM");
        date.setAllCaps(true);
        date.setTextColor(0x88FFFFFF);
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        date.setLetterSpacing(0.2f);
        timeBox.addView(date);

        bar.addView(timeBox);
        return bar;
    }

    private View buildHero() {
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.BOTTOM);
        int h = (int) (getResources().getDisplayMetrics().heightPixels * 0.30f);
        hero.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        hero.setPadding(px(2), 0, 0, px(22));

        heroLine = new View(this);
        heroLine.setBackgroundColor(theme.accent);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(px(44), px(2));
        llp.bottomMargin = px(14);
        hero.addView(heroLine, llp);

        heroTitle = new TextView(this);
        heroTitle.setTextColor(0xFFFFFFFF);
        heroTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 50);
        heroTitle.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        heroTitle.setLetterSpacing(-0.01f);
        heroTitle.setSingleLine(true);
        heroTitle.setEllipsize(TextUtils.TruncateAt.END);
        heroTitle.setIncludeFontPadding(false);
        hero.addView(heroTitle);

        heroSub = new TextView(this);
        heroSub.setTextColor(0x99FFFFFF);
        heroSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        heroSub.setLetterSpacing(0.06f);
        heroSub.setPadding(0, px(8), 0, 0);
        hero.addView(heroSub);
        return hero;
    }

    private View buildDock() {
        FrameLayout dock = new FrameLayout(this);
        dock.setClipChildren(false);
        dock.setClipToPadding(false);
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x26FFFFFF, 0x0FFFFFFF});
        glass.setCornerRadius(px(30));
        glass.setStroke(px(1), 0x2EFFFFFF);
        dock.setBackground(glass);
        dock.setPadding(px(14), px(18), px(14), px(18));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipChildren(false);
        hs.setClipToPadding(false);
        favRow = new LinearLayout(this);
        favRow.setOrientation(LinearLayout.HORIZONTAL);
        favRow.setClipChildren(false);
        favRow.setClipToPadding(false);
        favRow.setPadding(px(8), 0, px(30), 0);
        hs.addView(favRow);
        dock.addView(hs);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(18);
        dock.setLayoutParams(lp);
        return dock;
    }

    private TextView sectionLabel(String s) {
        TextView t = new TextView(this);
        t.setText(s.toUpperCase());
        t.setTextColor(Theme.withAlpha(theme.accent, 0x99));
        accentLabels.add(t);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setLetterSpacing(0.3f);
        t.setPadding(px(4), px(18), 0, px(4));
        return t;
    }

    private TextView pill(String text, View.OnClickListener click) {
        final TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xCCFFFFFF);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setLetterSpacing(0.05f);
        t.setPadding(px(18), px(8), px(18), px(8));
        t.setFocusable(true);
        t.setClickable(true);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(40));
        bg.setColor(0x14FFFFFF);
        bg.setStroke(px(1), 0x26FFFFFF);
        t.setBackground(bg);
        t.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? 0xFFF5F1E8 : 0x14FFFFFF);
            t.setTextColor(has ? 0xFF111111 : 0xCCFFFFFF);
            v.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(160).start();
            if (has) setHero(text, "Presiona OK", null);
        });
        t.setOnClickListener(click);
        t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    // ================= Fondo dinámico =================

    private ImageView backdropView() {
        ImageView v = new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setAlpha(0f);
        return v;
    }

    private void setHero(String title, String sub, AppEntry e) {
        heroTitle.setText(title);
        heroSub.setText(sub);
        heroTitle.setAlpha(0f);
        heroTitle.setTranslationY(px(8));
        heroTitle.animate().alpha(1f).translationY(0).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();
        if (e != null) setBackdrop(e);
    }

    private void setBackdrop(AppEntry e) {
        if (e.pkg.equals(backPkg)) return;
        backPkg = e.pkg;
        Bitmap b = blurCache.get(e.pkg);
        if (b == null) {
            b = softBitmap(e.banner != null ? e.banner : e.icon);
            if (b != null) blurCache.put(e.pkg, b);
        }
        ImageView in = showingA ? backB : backA;
        ImageView out = showingA ? backA : backB;
        showingA = !showingA;
        in.setImageBitmap(b);
        in.animate().alpha(b == null ? 0f : 0.55f).setDuration(600).start();
        out.animate().alpha(0f).setDuration(600).start();
    }

    /** Reduce la imagen a unos pocos píxeles: al agrandarla queda como un desenfoque suave. */
    private Bitmap softBitmap(Drawable d) {
        if (d == null) return null;
        try {
            Bitmap small = Bitmap.createBitmap(28, 16, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(small);
            d.setBounds(0, 0, 28, 16);
            d.draw(c);
            Bitmap mid = Bitmap.createScaledBitmap(small, 112, 64, true);
            Bitmap tiny = Bitmap.createScaledBitmap(mid, 14, 8, true);
            return Bitmap.createScaledBitmap(tiny, 56, 32, true);
        } catch (Exception ex) {
            return null;
        }
    }

    // ================= Apps =================

    private void loadApps() {
        PackageManager pm = getPackageManager();
        apps.clear();
        List<ResolveInfo> all = new ArrayList<>();
        all.addAll(pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0));
        all.addAll(pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0));

        List<AppEntry> list = new ArrayList<>();
        Map<String, Boolean> seen = new HashMap<>();
        for (ResolveInfo ri : all) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || seen.containsKey(pkg)) continue;
            seen.put(pkg, true);
            AppEntry e = new AppEntry();
            e.pkg = pkg;
            CharSequence label = ri.loadLabel(pm);
            e.label = label == null ? pkg : label.toString();
            try { e.banner = ri.activityInfo.loadBanner(pm); } catch (Exception ignored) { }
            try { e.icon = ri.loadIcon(pm); } catch (Exception ignored) { }
            list.add(e);
        }
        Collections.sort(list, (a, b) -> a.label.compareToIgnoreCase(b.label));
        for (AppEntry e : list) apps.put(e.pkg, e);
    }

    private List<String> getFavs() {
        String saved = prefs.getString(KEY_FAVS, null);
        List<String> favs = new ArrayList<>();
        if (saved == null) {
            for (String p : DEFAULT_FAVS) if (apps.containsKey(p)) favs.add(p);
            saveFavs(favs);
        } else if (!saved.isEmpty()) {
            for (String p : saved.split(",")) if (apps.containsKey(p)) favs.add(p);
        }
        return favs;
    }

    private void saveFavs(List<String> favs) {
        prefs.edit().putString(KEY_FAVS, TextUtils.join(",", favs)).apply();
    }

    private void toggleFav(String pkg, boolean fromDock) {
        String saved = prefs.getString(KEY_FAVS, "");
        List<String> favs = new ArrayList<>();
        if (saved != null && !saved.isEmpty()) Collections.addAll(favs, saved.split(","));
        String name = apps.containsKey(pkg) ? apps.get(pkg).label : pkg;
        if (favs.remove(pkg)) {
            Toast.makeText(this, name + " quitada de favoritos", Toast.LENGTH_SHORT).show();
        } else {
            favs.add(pkg);
            Toast.makeText(this, name + " agregada a favoritos", Toast.LENGTH_SHORT).show();
        }
        saveFavs(favs);
        render(fromDock ? null : pkg);
    }

    private void render(String focusPkgInGrid) {
        favRow.removeAllViews();
        List<String> favs = getFavs();
        for (String p : favs) favRow.addView(makeTile(apps.get(p), true));
        if (favs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Agrega tus apps favoritas desde la Biblioteca con ☰");
            empty.setTextColor(0x88FFFFFF);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            empty.setPadding(px(10), px(40), px(10), px(40));
            favRow.addView(empty);
        }

        grid.removeAllViews();
        for (AppEntry e : apps.values()) grid.addView(makeTile(e, false));

        View target = null;
        if (focusPkgInGrid != null) target = grid.findViewWithTag(focusPkgInGrid);
        if (target == null && favRow.getChildCount() > 0 && favRow.getChildAt(0).isFocusable()) target = favRow.getChildAt(0);
        if (target == null && grid.getChildCount() > 0) target = grid.getChildAt(0);
        if (target != null) {
            final View t = target;
            t.post(t::requestFocus);
        }
    }

    // ================= Cuadros de apps =================

    private View makeTile(final AppEntry e, final boolean big) {
        int w = px(big ? 250 : 206);
        int h = w * 9 / 16;
        int m = px(big ? 12 : 11);
        int radius = px(big ? 20 : 16);

        final FrameLayout tile = new FrameLayout(this);
        tile.setTag(e.pkg);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1E1E24, 0xFF0E0E12});
        bg.setCornerRadius(radius);
        tile.setBackground(bg);
        tile.setClipToOutline(true);
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setCameraDistance(px(1600) * 8f);

        if (e.banner != null) {
            ImageView img = new ImageView(this);
            img.setImageDrawable(e.banner);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            tile.addView(img, match());
        } else {
            LinearLayout inner = new LinearLayout(this);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setGravity(Gravity.CENTER);
            ImageView icon = new ImageView(this);
            if (e.icon != null) icon.setImageDrawable(e.icon);
            int is = px(big ? 58 : 48);
            inner.addView(icon, new LinearLayout.LayoutParams(is, is));
            TextView label = new TextView(this);
            label.setText(e.label);
            label.setTextColor(0xDDFFFFFF);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER);
            label.setPadding(px(10), px(8), px(10), 0);
            inner.addView(label);
            tile.addView(inner, match());
        }

        // Reflejo de cristal arriba (siempre)
        View gloss = new View(this);
        gloss.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x1FFFFFFF, 0x00FFFFFF, 0x00FFFFFF}));
        tile.addView(gloss, match());

        // Brillo que cruza el cuadro al seleccionarlo
        final View sheen = new View(this);
        sheen.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0x00FFFFFF, 0x38FFFFFF, 0x00FFFFFF}));
        sheen.setRotation(18f);
        sheen.setAlpha(0f);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(w / 3, h * 2);
        slp.topMargin = -h / 2;
        tile.addView(sheen, slp);

        // Borde fino champán
        final View ring = new View(this);
        final GradientDrawable ringBg = new GradientDrawable();
        ringBg.setCornerRadius(radius);
        ringBg.setColor(0x00000000);
        ringBg.setStroke(px(1), 0x1AFFFFFF);
        ring.setBackground(ringBg);
        tile.addView(ring, match());

        final ObjectAnimator[] anims = new ObjectAnimator[3];

        tile.setOnFocusChangeListener((v, has) -> {
            for (ObjectAnimator a : anims) if (a != null) a.cancel();
            if (has) {
                v.animate().scaleX(1.12f).scaleY(1.12f).translationZ(px(20))
                        .setDuration(220).setInterpolator(new DecelerateInterpolator(1.6f)).start();
                ringBg.setStroke(px(2), Theme.withAlpha(Theme.lerp(theme.accent, 0xFFFFFFFF, 0.35f), 0xDD));

                sheen.setAlpha(1f);
                anims[0] = ObjectAnimator.ofFloat(sheen, "translationX", -w / 2f, w * 1.2f);
                anims[0].setDuration(1100);
                anims[0].setStartDelay(120);
                anims[0].setRepeatCount(ValueAnimator.INFINITE);
                anims[0].setRepeatMode(ValueAnimator.RESTART);
                anims[0].setInterpolator(new AccelerateDecelerateInterpolator());
                anims[0].start();
                // pausa entre brillos: el brillo recorre y vuelve a empezar cada ~4 s
                anims[0].setDuration(1100);
                anims[0].addUpdateListener(a -> sheen.setAlpha(a.getAnimatedFraction() < 0.98f ? 1f : 0f));

                anims[1] = ObjectAnimator.ofFloat(v, "rotationY", -2.5f, 2.5f);
                anims[1].setDuration(2600);
                anims[1].setRepeatCount(ValueAnimator.INFINITE);
                anims[1].setRepeatMode(ValueAnimator.REVERSE);
                anims[1].setInterpolator(new AccelerateDecelerateInterpolator());
                anims[1].start();

                anims[2] = ObjectAnimator.ofFloat(v, "rotationX", 1.8f, -1.8f);
                anims[2].setDuration(3400);
                anims[2].setRepeatCount(ValueAnimator.INFINITE);
                anims[2].setRepeatMode(ValueAnimator.REVERSE);
                anims[2].setInterpolator(new AccelerateDecelerateInterpolator());
                anims[2].start();

                setHero(e.label, big ? "Favorito  ·  Presiona OK para abrir" : "Presiona OK para abrir", e);
                if (big) scroll.smoothScrollTo(0, 0);
            } else {
                v.animate().scaleX(1f).scaleY(1f).translationZ(0).rotationX(0).rotationY(0)
                        .setDuration(200).start();
                ringBg.setStroke(px(1), 0x1AFFFFFF);
                sheen.setAlpha(0f);
            }
        });
        tile.setOnClickListener(v -> launch(e.pkg));
        tile.setOnLongClickListener(v -> {
            toggleFav(e.pkg, big);
            return true;
        });
        tile.setOnKeyListener((v, keyCode, ev) -> {
            if (keyCode == KeyEvent.KEYCODE_MENU) {
                if (ev.getAction() == KeyEvent.ACTION_UP) toggleFav(e.pkg, big);
                return true;
            }
            return false;
        });

        if (big) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
            lp.setMargins(m, m, m, m);
            tile.setLayoutParams(lp);
        } else {
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = w;
            lp.height = h;
            lp.setMargins(m, m, m, m);
            tile.setLayoutParams(lp);
        }
        return tile;
    }

    // ================= Acciones =================

    private void launch(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i == null || !safeStart(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            Toast.makeText(this, "No se pudo abrir la app", Toast.LENGTH_SHORT).show();
        }
    }

    private void onHomePill() {
        if (!isHomeServiceOn()) {
            Toast.makeText(this, "Activa \"Menú José como inicio\" en Accesibilidad", Toast.LENGTH_LONG).show();
            if (!safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) safeStart(new Intent(Settings.ACTION_SETTINGS));
            return;
        }
        prefs.edit().putBoolean(KEY_BYPASS, true).commit();
        Intent i = getPackageManager().getLaunchIntentForPackage(HomeWatcherService.AMAZON_LAUNCHER);
        if (i == null) {
            i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            i.setPackage(HomeWatcherService.AMAZON_LAUNCHER);
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!safeStart(i)) prefs.edit().putBoolean(KEY_BYPASS, false).apply();
    }

    private boolean isHomeServiceOn() {
        String enabled = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        ComponentName cn = new ComponentName(this, HomeWatcherService.class);
        for (String s : enabled.split(":")) {
            if (s.equalsIgnoreCase(cn.flattenToString()) || s.equalsIgnoreCase(cn.flattenToShortString())) return true;
        }
        return false;
    }

    private boolean safeStart(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }


    private FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private int px(int v) {
        return Math.round(v * dp);
    }
}
