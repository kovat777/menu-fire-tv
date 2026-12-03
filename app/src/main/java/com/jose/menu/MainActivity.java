package com.jose.menu;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {

    static final String PREFS = "menu";
    static final String KEY_FAVS = "favs";
    static final String KEY_BYPASS = "bypass";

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

    private static final int COLUMNS = 6;

    private SharedPreferences prefs;
    private float dp;
    private final Map<String, AppEntry> apps = new LinkedHashMap<>();
    private LinearLayout favRow;
    private GridLayout grid;
    private TextView homePill;

    static class AppEntry {
        String pkg;
        String label;
        Drawable banner;
        Drawable icon;
    }

    // ---------- Ciclo de vida ----------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        dp = getResources().getDisplayMetrics().density;

        FrameLayout root = new FrameLayout(this);
        root.addView(new AnimatedBackground(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.setClipChildren(false);
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(56), px(36), px(56), px(40));
        col.setClipChildren(false);
        col.setClipToPadding(false);
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        col.addView(buildHeader());

        col.addView(sectionLabel("Favoritos"));
        HorizontalScrollView favScroll = new HorizontalScrollView(this);
        favScroll.setHorizontalScrollBarEnabled(false);
        favScroll.setClipChildren(false);
        favScroll.setClipToPadding(false);
        favScroll.setPadding(0, px(12), 0, px(12));
        favRow = new LinearLayout(this);
        favRow.setOrientation(LinearLayout.HORIZONTAL);
        favRow.setClipChildren(false);
        favRow.setClipToPadding(false);
        favRow.setPadding(px(6), 0, px(40), 0);
        favScroll.addView(favRow);
        col.addView(favScroll);

        col.addView(sectionLabel("Todas las apps"));
        grid = new GridLayout(this);
        grid.setColumnCount(COLUMNS);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        grid.setPadding(px(6), px(10), px(6), px(10));
        col.addView(grid);

        TextView hint = new TextView(this);
        hint.setText("Presiona ☰ (o mantén presionado OK) en una app para agregarla o quitarla de Favoritos");
        hint.setTextColor(0x66FFFFFF);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setPadding(px(6), px(18), 0, 0);
        col.addView(hint);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        prefs.edit().putBoolean(KEY_BYPASS, false).apply();
        homePill.setText(isHomeServiceOn() ? "Inicio de Amazon" : "Activar como inicio");
        loadApps();
        render(null);
    }

    @Override
    public void onBackPressed() {
        // Es la pantalla de inicio: Atrás no hace nada.
    }

    // ---------- Encabezado ----------

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(px(6), 0, px(6), px(18));

        LinearLayout timeBox = new LinearLayout(this);
        timeBox.setOrientation(LinearLayout.VERTICAL);

        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextColor(0xFFFFFFFF);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 60);
        clock.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        clock.setIncludeFontPadding(false);
        timeBox.addView(clock);

        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE d 'de' MMMM");
        date.setFormat24Hour("EEEE d 'de' MMMM");
        date.setTextColor(0x88FFFFFF);
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        date.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        date.setAllCaps(true);
        date.setLetterSpacing(0.12f);
        timeBox.addView(date);

        header.addView(timeBox);

        View spacer = new View(this);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        homePill = pill("Inicio de Amazon", v -> onHomePill());
        header.addView(homePill);
        TextView settings = pill("Ajustes", v -> safeStart(new Intent(Settings.ACTION_SETTINGS)));
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) settings.getLayoutParams();
        lp.leftMargin = px(14);
        header.addView(settings);
        return header;
    }

    private void onHomePill() {
        if (!isHomeServiceOn()) {
            Toast.makeText(this, "Activa \"Menú José como inicio\" en Accesibilidad", Toast.LENGTH_LONG).show();
            if (!safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) {
                safeStart(new Intent(Settings.ACTION_SETTINGS));
            }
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
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        String me = new ComponentName(this, HomeWatcherService.class).flattenToString();
        String meShort = new ComponentName(this, HomeWatcherService.class).flattenToShortString();
        for (String s : enabled.split(":")) {
            if (s.equalsIgnoreCase(me) || s.equalsIgnoreCase(meShort)) return true;
        }
        return false;
    }

    private TextView pill(String text, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xCCFFFFFF);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setPadding(px(20), px(10), px(20), px(10));
        t.setFocusable(true);
        t.setClickable(true);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(40));
        bg.setColor(0x1AFFFFFF);
        t.setBackground(bg);
        t.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? 0xFFFFFFFF : 0x1AFFFFFF);
            t.setTextColor(has ? 0xFF000000 : 0xCCFFFFFF);
        });
        t.setOnClickListener(click);
        t.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    private TextView sectionLabel(String s) {
        TextView t = new TextView(this);
        t.setText(s.toUpperCase());
        t.setTextColor(0x88FFFFFF);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setLetterSpacing(0.18f);
        t.setPadding(px(6), px(14), 0, 0);
        return t;
    }

    // ---------- Apps ----------

    private void loadApps() {
        PackageManager pm = getPackageManager();
        apps.clear();
        List<ResolveInfo> all = new ArrayList<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        Intent phone = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        all.addAll(pm.queryIntentActivities(tv, 0));
        all.addAll(pm.queryIntentActivities(phone, 0));

        List<AppEntry> list = new ArrayList<>();
        for (ResolveInfo ri : all) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean seen = false;
            for (AppEntry e : list) if (e.pkg.equals(pkg)) { seen = true; break; }
            if (seen) continue;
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

    private void toggleFav(String pkg, boolean fromFavRow) {
        String saved = prefs.getString(KEY_FAVS, "");
        List<String> favs = new ArrayList<>();
        if (saved != null && !saved.isEmpty()) Collections.addAll(favs, saved.split(","));
        String name = apps.containsKey(pkg) ? apps.get(pkg).label : pkg;
        if (favs.contains(pkg)) {
            favs.remove(pkg);
            Toast.makeText(this, name + " quitada de Favoritos", Toast.LENGTH_SHORT).show();
        } else {
            favs.add(pkg);
            Toast.makeText(this, name + " agregada a Favoritos", Toast.LENGTH_SHORT).show();
        }
        saveFavs(favs);
        render(fromFavRow ? null : pkg);
    }

    private void render(String focusPkgInGrid) {
        favRow.removeAllViews();
        List<String> favs = getFavs();
        for (String p : favs) favRow.addView(makeTile(apps.get(p), true));
        if (favs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Aún no tienes favoritos");
            empty.setTextColor(0x66FFFFFF);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            empty.setPadding(0, px(30), 0, px(30));
            favRow.addView(empty);
        }

        grid.removeAllViews();
        for (AppEntry e : apps.values()) grid.addView(makeTile(e, false));

        View target = null;
        if (focusPkgInGrid != null) target = grid.findViewWithTag(focusPkgInGrid);
        if (target == null && favRow.getChildCount() > 0 && favRow.getChildAt(0).isFocusable())
            target = favRow.getChildAt(0);
        if (target == null && grid.getChildCount() > 0) target = grid.getChildAt(0);
        if (target != null) {
            final View t = target;
            t.post(t::requestFocus);
        }
    }

    private View makeTile(final AppEntry e, final boolean big) {
        int w = px(big ? 264 : 196);
        int h = w * 9 / 16;
        int m = px(big ? 10 : 8);

        final FrameLayout tile = new FrameLayout(this);
        tile.setTag(e.pkg);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(14));
        bg.setColor(0xFF14141B);
        tile.setBackground(bg);
        tile.setClipToOutline(true);
        tile.setFocusable(true);
        tile.setClickable(true);

        if (e.banner != null) {
            ImageView img = new ImageView(this);
            img.setImageDrawable(e.banner);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            tile.addView(img, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            LinearLayout inner = new LinearLayout(this);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setGravity(Gravity.CENTER);
            ImageView icon = new ImageView(this);
            if (e.icon != null) icon.setImageDrawable(e.icon);
            int is = px(big ? 60 : 46);
            inner.addView(icon, new LinearLayout.LayoutParams(is, is));
            TextView label = new TextView(this);
            label.setText(e.label);
            label.setTextColor(0xDDFFFFFF);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, big ? 15 : 13);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER);
            label.setPadding(px(8), px(8), px(8), 0);
            inner.addView(label);
            tile.addView(inner, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // Borde de foco encima del contenido
        final View ring = new View(this);
        final GradientDrawable ringBg = new GradientDrawable();
        ringBg.setCornerRadius(px(14));
        ringBg.setColor(0x00000000);
        ring.setBackground(ringBg);
        tile.addView(ring, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        tile.setOnFocusChangeListener((v, has) -> {
            float s = has ? 1.08f : 1f;
            v.animate().scaleX(s).scaleY(s).translationZ(has ? px(12) : 0).setDuration(140).start();
            ringBg.setStroke(has ? px(3) : 0, 0xFFFFFFFF);
            v.setAlpha(1f);
        });
        tile.setOnClickListener(v -> launch(e.pkg));
        tile.setOnLongClickListener(v -> {
            toggleFav(e.pkg, big);
            return true;
        });
        tile.setOnKeyListener((v, keyCode, ev) -> {
            if (keyCode == KeyEvent.KEYCODE_MENU && ev.getAction() == KeyEvent.ACTION_UP) {
                toggleFav(e.pkg, big);
                return true;
            }
            return keyCode == KeyEvent.KEYCODE_MENU;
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

    private void launch(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i == null || !safeStart(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            Toast.makeText(this, "No se pudo abrir la app", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean safeStart(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private int px(int v) {
        return Math.round(v * dp);
    }
}
