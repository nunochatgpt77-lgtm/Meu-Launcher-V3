package com.nuno.launcher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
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
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int FILTER_ALL = 0;
    private static final int FILTER_VIDEO = 1;
    private static final int FILTER_GAMES = 2;
    private static final int FILTER_APPS = 3;

    private static final String[] NAV_LABELS = {"Início", "Filmes e Séries", "Jogos", "Aplicações"};
    private static final String[] GAME_WORDS = {"game", "jogo", "celestial", "angel", "league", "chaos", "clash", "puzzle"};
    private static final String[] VIDEO_WORDS = {"netflix", "disneyplus", "disney+", "primevideo", "prime video", "avod", "skyshow", "youtube", "plex", "kodi", "globoplay", "crunchyroll", "mubi", "rakuten", "tubi", "hbomax", "hbo max"};

    private static final class AppEntry {
        final String pkg;
        final String label;
        final Drawable icon;
        final int kind;

        AppEntry(String pkg, String label, Drawable icon, int kind) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
            this.kind = kind;
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<AppEntry> apps = new ArrayList<>();
    private final List<TextView> navViews = new ArrayList<>();
    private int filter = FILTER_ALL;
    private float density;

    private TextView clockView;
    private TextView dateView;
    private TextView weatherView;
    private LinearLayout content;
    private SharedPreferences prefs;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateClock();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getDisplayMetrics().density;
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        loadApps();
        setContentView(buildUi());
        setFilter(FILTER_ALL);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(ticker);
        rebuildContent();
        fetchWeather();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    @Override
    public void onBackPressed() {
        // Launcher: não sai para trás.
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    // ---------- Apps ----------

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(main, 0);
        Set<String> seen = new HashSet<>();
        for (ResolveInfo ri : found) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || !seen.add(pkg)) {
                continue;
            }
            String label = ri.loadLabel(pm).toString();
            Drawable icon = ri.loadIcon(pm);
            int kind = kindOf(ri.activityInfo.applicationInfo.category, pkg, label);
            apps.add(new AppEntry(pkg, label, icon, kind));
        }
        Collections.sort(apps, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
    }

    private int kindOf(int category, String pkg, String label) {
        String s = (pkg + " " + label).toLowerCase(Locale.ROOT);
        if (category == ApplicationInfo.CATEGORY_GAME || containsAny(s, GAME_WORDS)) {
            return FILTER_GAMES;
        }
        if (containsAny(s, VIDEO_WORDS)) {
            return FILTER_VIDEO;
        }
        return FILTER_APPS;
    }

    private boolean containsAny(String s, String[] words) {
        for (String w : words) {
            if (s.contains(w)) {
                return true;
            }
        }
        return false;
    }

    private AppEntry findApp(String pkg) {
        for (AppEntry a : apps) {
            if (a.pkg.equals(pkg)) {
                return a;
            }
        }
        return null;
    }

    private List<AppEntry> appsOf(int kind) {
        List<AppEntry> out = new ArrayList<>();
        for (AppEntry a : apps) {
            if (a.kind == kind) {
                out.add(a);
            }
        }
        return out;
    }

    private List<AppEntry> recentApps() {
        List<AppEntry> out = new ArrayList<>();
        for (String pkg : prefs.getString("recent", "").split(",")) {
            if (pkg.isEmpty() || out.size() == 8) {
                continue;
            }
            AppEntry a = findApp(pkg);
            if (a != null) {
                out.add(a);
            }
        }
        return out;
    }

    private void openApp(AppEntry a) {
        saveRecent(a.pkg);
        Intent i = getPackageManager().getLaunchIntentForPackage(a.pkg);
        if (i == null) {
            Toast.makeText(this, "Não consigo abrir " + a.label, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Não consigo abrir " + a.label, Toast.LENGTH_SHORT).show();
        }
    }

    private void saveRecent(String pkg) {
        StringBuilder sb = new StringBuilder(pkg);
        int count = 1;
        for (String p : prefs.getString("recent", "").split(",")) {
            if (p.isEmpty() || p.equals(pkg) || count >= 8) {
                continue;
            }
            sb.append(',').append(p);
            count++;
        }
        prefs.edit().putString("recent", sb.toString()).apply();
    }

    private void openHomeSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Não encontrei o menu de launchers.", Toast.LENGTH_SHORT).show();
        }
    }

    // ---------- Interface ----------

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackground(new SkyDrawable());
        root.setPadding(dp(16), dp(16), dp(16), dp(16));

        root.addView(buildSidebar(), new LinearLayout.LayoutParams(dp(220), LinearLayout.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams mainLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        mainLp.leftMargin = dp(16);
        root.addView(buildMain(), mainLp);
        return root;
    }

    private View buildSidebar() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(new GlassDrawable(dp(28), dp(1.2f), false));
        scroll.setPadding(dp(14), dp(20), dp(14), dp(20));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col);

        TextView logo = text("ML", 22, true, 0xFFFFFFFF);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(new GlassDrawable(dp(18), dp(1.2f), true));
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(64), dp(64));
        logoLp.bottomMargin = dp(22);
        col.addView(logo, logoLp);

        for (int i = 0; i < NAV_LABELS.length; i++) {
            final int f = i;
            TextView item = navItem(NAV_LABELS[i]);
            item.setOnClickListener(v -> setFilter(f));
            navViews.add(item);
            col.addView(item, blockParams(dp(10)));
        }

        View spacer = new View(this);
        col.addView(spacer, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(18)));

        addAction(col, "Launcher", v -> openHomeSettings());
        addAction(col, "Definições", v -> startActivity(new Intent(Settings.ACTION_SETTINGS)));
        addAction(col, "Desligar", v -> Toast.makeText(this, "Desligar não está disponível neste launcher.", Toast.LENGTH_SHORT).show());

        return scroll;
    }

    private void addAction(LinearLayout col, String label, View.OnClickListener action) {
        TextView t = navItem(label);
        t.setOnClickListener(action);
        col.addView(t, blockParams(dp(10)));
    }

    private TextView navItem(String label) {
        TextView t = text(label, 16, false, 0xDDFFFFFF);
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        t.setBackground(new GlassDrawable(dp(18), dp(1.0f), false));
        return t;
    }

    private void setFilter(int f) {
        filter = f;
        for (int i = 0; i < navViews.size(); i++) {
            TextView t = navViews.get(i);
            boolean on = i == f;
            t.setBackground(new GlassDrawable(dp(18), dp(1.0f), on));
            t.setTextColor(on ? 0xFFFFFFFF : 0xDDFFFFFF);
            t.setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
        }
        rebuildContent();
    }

    private View buildMain() {
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);

        // Cabeçalho
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackground(new GlassDrawable(dp(28), dp(1.2f), false));
        header.setPadding(dp(24), dp(18), dp(24), dp(18));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(text("Meu Launcher", 28, true, 0xFFFFFFFF));
        left.addView(text("Bem-vindo de volta, Nuno", 15, false, 0xBBEAF2FF));
        header.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        clockView = text("--:--", 38, true, 0xFFFFFFFF);
        dateView = text("", 14, false, 0xBBEAF2FF);
        weatherView = text("Castro Marim · a carregar…", 14, false, 0xBBEAF2FF);
        right.addView(clockView);
        right.addView(dateView);
        right.addView(weatherView);
        header.addView(right, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        main.addView(header, blockParams(dp(18)));

        // Conteúdo (muda com o separador)
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        main.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // Rodapé
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setBackground(new GlassDrawable(dp(30), dp(1.0f), false));
        footer.setPadding(dp(18), dp(12), dp(18), dp(12));

        View dot = new View(this);
        GradientDrawable dotShape = new GradientDrawable();
        dotShape.setShape(GradientDrawable.OVAL);
        dotShape.setColor(0xFF34D399);
        dot.setBackground(dotShape);
        footer.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));

        TextView ready = text("Sistema pronto", 13, true, 0xFFFFFFFF);
        ready.setPadding(dp(10), 0, 0, 0);
        footer.addView(ready);

        TextView tagline = text("O teu mundo, à tua maneira", 13, false, 0xAAEAF2FF);
        tagline.setPadding(dp(14), 0, 0, 0);
        footer.addView(tagline);

        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(12);
        main.addView(footer, footerLp);

        return main;
    }

    private void rebuildContent() {
        if (content == null) {
            return;
        }
        content.removeAllViews();
        if (filter == FILTER_ALL) {
            addRow("Continuar a ver", recentApps(), "Abre uma app e ela aparece aqui.");
            addRow(NAV_LABELS[FILTER_VIDEO], appsOf(FILTER_VIDEO), "Sem apps de streaming instaladas.");
            addRow(NAV_LABELS[FILTER_GAMES], appsOf(FILTER_GAMES), "Sem jogos instalados.");
            addRow(NAV_LABELS[FILTER_APPS], appsOf(FILTER_APPS), "Sem outras apps.");
            return;
        }

        content.addView(sectionTitle(NAV_LABELS[filter]), blockParams(dp(12)));
        List<AppEntry> list = appsOf(filter);
        if (list.isEmpty()) {
            content.addView(text("Sem apps nesta categoria.", 15, false, 0xBBEAF2FF), blockParams(0));
            return;
        }
        for (int i = 0; i < list.size(); i += 4) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = 0; j < 4; j++) {
                int idx = i + j;
                if (idx < list.size()) {
                    row.addView(card(list.get(idx)), gridParams());
                } else {
                    row.addView(new View(this), gridParams());
                }
            }
            content.addView(row, blockParams(0));
        }
    }

    private void addRow(String title, List<AppEntry> list, String emptyMessage) {
        content.addView(sectionTitle(title), blockParams(dp(8)));
        if (list.isEmpty()) {
            content.addView(text(emptyMessage, 14, false, 0xBBEAF2FF), blockParams(dp(22)));
            return;
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (AppEntry a : list) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(170), dp(130));
            lp.setMargins(0, 0, dp(12), dp(4));
            row.addView(card(a), lp);
        }
        hs.addView(row);
        content.addView(hs, blockParams(dp(22)));
    }

    private TextView sectionTitle(String title) {
        return text(title, 18, true, 0xFFFFFFFF);
    }

    private View card(AppEntry a) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(10), dp(10), dp(10));
        t.setBackground(new GlassDrawable(dp(24), dp(1.2f), false));

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(a.icon);
        t.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));

        TextView label = text(a.label, 14, false, 0xFFEAF2FF);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(1);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        t.addView(label, lp);

        t.setOnClickListener(v -> openApp(a));
        return t;
    }

    private LinearLayout.LayoutParams gridParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(130), 1f);
        lp.setMargins(dp(6), dp(6), dp(6), dp(6));
        return lp;
    }

    private LinearLayout.LayoutParams blockParams(int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = bottomMargin;
        return lp;
    }

    private TextView text(String value, float sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    // ---------- Relógio e meteorologia ----------

    private void updateClock() {
        if (clockView == null) {
            return;
        }
        Locale pt = new Locale("pt", "PT");
        Date now = new Date();
        clockView.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(now));
        String d = new SimpleDateFormat("EEEE, d 'de' MMMM", pt).format(now);
        dateView.setText(d.substring(0, 1).toUpperCase(pt) + d.substring(1));
    }

    private void fetchWeather() {
        new Thread(() -> {
            String msg;
            try {
                URL url = new URL("https://api.open-meteo.com/v1/forecast?latitude=37.2167&longitude=-7.45"
                        + "&current=temperature_2m&daily=temperature_2m_max,temperature_2m_min&timezone=Europe%2FLisbon");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line);
                    }
                } finally {
                    c.disconnect();
                }
                JSONObject j = new JSONObject(sb.toString());
                double cur = j.getJSONObject("current").getDouble("temperature_2m");
                JSONObject daily = j.getJSONObject("daily");
                double max = daily.getJSONArray("temperature_2m_max").getDouble(0);
                double min = daily.getJSONArray("temperature_2m_min").getDouble(0);
                msg = String.format(Locale.ROOT, "Castro Marim · %.0f°C · mín %.0f° / máx %.0f°", cur, min, max);
            } catch (Exception e) {
                msg = "Castro Marim · sem ligação";
            }
            final String result = msg;
            runOnUiThread(() -> {
                if (weatherView != null) {
                    weatherView.setText(result);
                }
            });
        }).start();
    }

    // ---------- Desenho ----------

    private static final class SkyDrawable extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            float w = b.width();
            float h = b.height();
            if (w <= 0 || h <= 0) {
                return;
            }
            float big = Math.max(w, h);
            p.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{0xFF07111F, 0xFF0D2340, 0xFF1A3B5C}, null, Shader.TileMode.CLAMP));
            c.drawRect(b, p);
            p.setShader(new RadialGradient(w * 0.8f, h * 0.15f, big * 0.45f,
                    new int[]{0x6638BDF8, 0x0038BDF8}, null, Shader.TileMode.CLAMP));
            c.drawRect(b, p);
            p.setShader(new RadialGradient(w * 0.1f, h * 0.9f, big * 0.5f,
                    new int[]{0x552DD4BF, 0x002DD4BF}, null, Shader.TileMode.CLAMP));
            c.drawRect(b, p);
            p.setShader(null);
        }

        @Override
        public void setAlpha(int alpha) {
            p.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            p.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static final class GlassDrawable extends Drawable {
        private final float radius;
        private final float stroke;
        private final boolean selected;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        GlassDrawable(float radius, float stroke, boolean selected) {
            this.radius = radius;
            this.stroke = stroke;
            this.selected = selected;
        }

        @Override
        public void draw(Canvas c) {
            RectF r = new RectF(getBounds());
            if (r.width() <= 0 || r.height() <= 0) {
                return;
            }
            r.inset(stroke / 2f, stroke / 2f);
            float rad = Math.min(radius, Math.min(r.width(), r.height()) / 2f);

            // Preenchimento 100% transparente (sem fundo)

            // Reflexos nos cantos
            Path clip = new Path();
            clip.addRoundRect(r, rad, rad, Path.Direction.CW);
            int save = c.save();
            c.clipPath(clip);
            p.setStyle(Paint.Style.FILL);
            float g = Math.min(r.width(), r.height()) * 0.7f;
            drawGlint(c, r.left, r.top, g);
            drawGlint(c, r.right, r.top, g);
            drawGlint(c, r.left, r.bottom, g);
            drawGlint(c, r.right, r.bottom, g);
            c.restoreToCount(save);

            // Contorno brilhante
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(stroke);
            p.setColor(selected ? 0xCCFFFFFF : 0x66FFFFFF);
            c.drawRoundRect(r, rad, rad, p);
        }

        private void drawGlint(Canvas c, float x, float y, float g) {
            p.setShader(new RadialGradient(x, y, g, new int[]{0xFFFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, g, p);
            p.setShader(null);
        }

        @Override
        public void setAlpha(int alpha) {
            p.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            p.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
