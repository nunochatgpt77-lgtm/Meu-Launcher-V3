package com.nuno.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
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
import android.widget.FrameLayout;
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
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int TEXT = Color.parseColor("#F7F9FF");
    private static final int SUB = Color.parseColor("#E4E8F2");
    private static final int ACCENT = Color.parseColor("#F5B84B");
    private static final String PREFS = "launcher";
    private static final String KEY_RECENT = "recent";
    private static final String WEATHER_URL =
            "https://api.open-meteo.com/v1/forecast?latitude=37.2167&longitude=-7.45"
            + "&current=temperature_2m&daily=temperature_2m_max,temperature_2m_min"
            + "&timezone=Europe%2FLisbon";

    private static final int FILTER_ALL = 0;
    private static final int FILTER_VIDEO = 1;
    private static final int FILTER_GAMES = 2;
    private static final int FILTER_APPS = 3;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<AppEntry> allApps = new ArrayList<>();
    private final List<TextView> navItems = new ArrayList<>();
    private int filter = FILTER_ALL;
    private float density;
    private TextView clockView, dateView, tempView, minMaxView;
    private LinearLayout appList, recentRow;

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            handler.postDelayed(this, 1000);
        }
    };

    private static class AppEntry {
        final String pkg;
        final String label;
        final Drawable icon;
        final int category;

        AppEntry(String pkg, String label, Drawable icon, int category) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
            this.category = category;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getDisplayMetrics().density;
        setContentView(buildUi());
        loadApps();
        loadWeather();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(clockTick);
        loadRecent();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(clockTick);
    }

    @Override
    public void onBackPressed() {
        // Ecrã inicial: não sai para trás.
    }

    // ---------- Interface ----------

    private View buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new SkyDrawable());

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(px(24), px(24), px(24), px(24));
        row.addView(buildSidebar(),
                new LinearLayout.LayoutParams(px(112), LinearLayout.LayoutParams.MATCH_PARENT));
        row.addView(buildMain(),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        root.addView(row, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return root;
    }

    private View buildSidebar() {
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setGravity(Gravity.CENTER_HORIZONTAL);
        side.setPadding(0, px(24), 0, px(24));
        side.setBackground(new GlassDrawable(24, 70, 60, 40, 0.06f));

        TextView logo = text("ML", 18, true, Color.parseColor("#0B0D12"));
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(solid(ACCENT, 14));
        side.addView(logo, new LinearLayout.LayoutParams(px(48), px(48)));

        side.addView(space(20));

        side.addView(navFilter("Início", FILTER_ALL));
        side.addView(navFilter("Filmes e Séries", FILTER_VIDEO));
        side.addView(navFilter("Jogos", FILTER_GAMES));
        side.addView(navFilter("Aplicações", FILTER_APPS));
        side.addView(navItem("Launcher", false, v -> openLauncherPicker()));
        side.addView(navItem("Definições", false,
                v -> startActivity(new Intent(Settings.ACTION_SETTINGS))));

        side.addView(space(16));

        side.addView(navItem("Desligar", false,
                v -> toast("Usa o botão de energia do tablet")));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(side);
        return scroll;
    }

    private TextView navFilter(String label, int f) {
        TextView t = navItem(label, f == filter, v -> setFilter(f));
        t.setTag(f);
        navItems.add(t);
        return t;
    }

    private void setFilter(int f) {
        filter = f;
        for (TextView t : navItems) {
            boolean on = ((Integer) t.getTag()) == f;
            t.setTextColor(on ? ACCENT : SUB);
            t.setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
            t.setBackground(on ? new GlassDrawable(14, 34, 30, 20, 0.10f) : null);
        }
        showApps();
    }

    private TextView navItem(String label, boolean active, View.OnClickListener listener) {
        TextView t = text(label, 12, active, active ? ACCENT : SUB);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(listener);
        if (active) {
            t.setBackground(new GlassDrawable(14, 34, 30, 20, 0.10f));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(88), px(56));
        lp.bottomMargin = px(8);
        t.setLayoutParams(lp);
        return t;
    }

    private void openLauncherPicker() {
        try {
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (Exception e) {
            toast("Não consigo abrir a escolha de launcher");
        }
    }

    private View buildMain() {
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(px(32), px(8), px(8), px(8));

        main.addView(buildHeader(), fullWidth());

        ScrollView scroll = new ScrollView(this);
        appList = new LinearLayout(this);
        appList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(appList, fullWidth());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        sp.topMargin = px(24);
        main.addView(scroll, sp);

        LinearLayout.LayoutParams rp = fullWidth();
        rp.topMargin = px(16);
        main.addView(buildRecent(), rp);

        LinearLayout.LayoutParams fp = fullWidth();
        fp.topMargin = px(16);
        main.addView(buildFooter(), fp);
        return main;
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(text("Meu Launcher", 30, true, TEXT));
        titles.addView(text("Tudo num só lugar", 14, false, SUB));
        header.addView(titles, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout clockBox = new LinearLayout(this);
        clockBox.setOrientation(LinearLayout.VERTICAL);
        clockBox.setGravity(Gravity.END);
        dateView = text("", 14, false, SUB);
        clockView = text("--:--", 40, true, TEXT);
        clockBox.addView(dateView);
        clockBox.addView(clockView);
        header.addView(clockBox);

        View divider = new View(this);
        divider.setBackgroundColor(Color.parseColor("#38FFFFFF"));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(px(1), px(56));
        dl.setMargins(px(20), 0, px(20), 0);
        header.addView(divider, dl);

        LinearLayout weather = new LinearLayout(this);
        weather.setOrientation(LinearLayout.VERTICAL);
        weather.setGravity(Gravity.END);
        tempView = text("--°C", 30, true, TEXT);
        minMaxView = text("Castro Marim", 13, false, SUB);
        weather.addView(tempView);
        weather.addView(minMaxView);
        header.addView(weather);
        return header;
    }

    private View buildRecent() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(text("Continuar a ver", 18, true, TEXT));

        recentRow = new LinearLayout(this);
        recentRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rp = fullWidth();
        rp.topMargin = px(10);
        box.addView(recentRow, rp);
        return box;
    }

    private View buildFooter() {
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(px(16), px(10), px(16), px(10));
        pill.setBackground(new GlassDrawable(20, 30, 26, 16, 0.06f));

        View dot = new View(this);
        dot.setBackground(solid(0xFF3DDC84, 4));
        pill.addView(dot, new LinearLayout.LayoutParams(px(8), px(8)));

        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rl.setMarginStart(px(10));
        pill.addView(text("Sistema pronto", 13, false, SUB), rl);
        footer.addView(pill);

        View gap = new View(this);
        footer.addView(gap, new LinearLayout.LayoutParams(0, 0, 1f));

        footer.addView(text("O teu mundo, à tua maneira", 14, false, SUB));
        return footer;
    }

    // ---------- Apps ----------

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Intent launcherIntent = new Intent(Intent.ACTION_MAIN);
        launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(launcherIntent, 0);

        allApps.clear();
        for (ResolveInfo ri : found) {
            String pkg = ri.activityInfo.packageName;
            if (getPackageName().equals(pkg)) {
                continue;
            }
            allApps.add(new AppEntry(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm),
                    ri.activityInfo.applicationInfo.category));
        }
        Collections.sort(allApps, (a, b) -> a.label.compareToIgnoreCase(b.label));
        showApps();
    }

    private void showApps() {
        appList.removeAllViews();

        List<AppEntry> shown = new ArrayList<>();
        for (AppEntry a : allApps) {
            if (matches(a)) {
                shown.add(a);
            }
        }

        if (shown.isEmpty()) {
            appList.addView(text("Nenhuma app nesta categoria.", 15, false, SUB));
            return;
        }

        LinearLayout row = null;
        for (int i = 0; i < shown.size(); i++) {
            if (i % 5 == 0) {
                row = newRow();
                appList.addView(row, fullWidth());
            }
            AppEntry a = shown.get(i);
            row.addView(appTile(a.icon, a.label, a.pkg), tileParams());
        }
        if (row != null) {
            while (row.getChildCount() < 5) {
                row.addView(new View(this), tileParams());
            }
        }
    }

    private boolean matches(AppEntry a) {
        switch (filter) {
            case FILTER_VIDEO:
                return a.category == ApplicationInfo.CATEGORY_VIDEO;
            case FILTER_GAMES:
                return a.category == ApplicationInfo.CATEGORY_GAME;
            case FILTER_APPS:
                return a.category != ApplicationInfo.CATEGORY_GAME;
            default:
                return true;
        }
    }

    private void loadRecent() {
        recentRow.removeAllViews();
        PackageManager pm = getPackageManager();
        for (String pkg : readRecent()) {
            try {
                ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                String label = pm.getApplicationLabel(info).toString();
                recentRow.addView(appTile(pm.getApplicationIcon(info), label, pkg), tileParams());
            } catch (PackageManager.NameNotFoundException e) {
                // A app já não está instalada: ignora.
            }
        }
        if (recentRow.getChildCount() == 0) {
            recentRow.addView(text("Ainda não abriste nenhuma app.", 13, false, SUB));
        }
    }

    private View appTile(Drawable icon, String label, String pkg) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(px(14), 0, px(14), 0);
        tile.setBackground(new GlassDrawable(16, 40, 36, 20, 0.08f));

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(icon);
        tile.addView(iv, new LinearLayout.LayoutParams(px(44), px(44)));

        TextView tv = text(label, 15, true, TEXT);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginStart(px(12));
        tile.addView(tv, lp);

        tile.setOnClickListener(v -> openApp(pkg));
        return tile;
    }

    private void openApp(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            toast("Não consigo abrir esta app");
            return;
        }
        saveRecent(pkg);
        startActivity(i);
    }

    private List<String> readRecent() {
        String s = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_RECENT, "");
        List<String> out = new ArrayList<>();
        for (String p : s.split(",")) {
            if (!p.isEmpty()) out.add(p);
        }
        return out;
    }

    private void saveRecent(String pkg) {
        List<String> list = readRecent();
        list.remove(pkg);
        list.add(0, pkg);
        while (list.size() > 4) {
            list.remove(list.size() - 1);
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_RECENT, String.join(",", list)).apply();
    }

    // ---------- Relógio e meteorologia ----------

    private void updateClock() {
        Date now = new Date();
        Locale pt = Locale.forLanguageTag("pt-PT");
        clockView.setText(new SimpleDateFormat("HH:mm", pt).format(now));
        String date = new SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", pt).format(now);
        dateView.setText(Character.toUpperCase(date.charAt(0)) + date.substring(1));
    }

    private void loadWeather() {
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(WEATHER_URL).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                BufferedReader r = new BufferedReader(
                        new InputStreamReader(c.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = r.readLine()) != null) {
                    sb.append(line);
                }
                r.close();
                c.disconnect();

                JSONObject root = new JSONObject(sb.toString());
                final double current = root.getJSONObject("current").getDouble("temperature_2m");
                JSONObject daily = root.getJSONObject("daily");
                final double max = daily.getJSONArray("temperature_2m_max").getDouble(0);
                final double min = daily.getJSONArray("temperature_2m_min").getDouble(0);

                handler.post(() -> {
                    tempView.setText(Math.round(current) + "°C");
                    minMaxView.setText("Castro Marim · mín " + Math.round(min)
                            + "° · máx " + Math.round(max) + "°");
                });
            } catch (Exception e) {
                handler.post(() -> minMaxView.setText("Castro Marim · sem ligação"));
            }
        }).start();
    }

    // ---------- Helpers ----------

    private LinearLayout newRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private LinearLayout.LayoutParams fullWidth() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams tileParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(92), 1f);
        lp.setMargins(px(6), px(6), px(6), px(6));
        return lp;
    }

    private View space(int heightDp) {
        View v = new View(this);
        v.setMinimumHeight(px(heightDp));
        return v;
    }

    private TextView text(String value, float sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    private GradientDrawable solid(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(fpx(radiusDp));
        return g;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int px(float dpValue) {
        return Math.round(dpValue * density);
    }

    private float fpx(float dpValue) {
        return dpValue * density;
    }

    private static int white(float alpha) {
        return Color.argb(Math.round(255 * Math.min(1f, Math.max(0f, alpha))), 255, 255, 255);
    }

    // Fundo: céu e mar em gradiente, com dois brilhos.
    private static class SkyDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            float w = b.width();
            float h = b.height();
            paint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{0xFF22336A, 0xFF5C5FA0, 0xFFD98E88, 0xFFF2B585, 0xFF2C5C78, 0xFF16324A},
                    new float[]{0f, 0.34f, 0.58f, 0.63f, 0.64f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(b, paint);
            paint.setShader(new RadialGradient(w * 0.12f, h * 0.18f, w * 0.4f,
                    0x73788CDC, 0x00788CDC, Shader.TileMode.CLAMP));
            c.drawRect(b, paint);
            paint.setShader(new RadialGradient(w * 0.8f, h * 0.58f, w * 0.24f,
                    0xE6FFCE8C, 0x00FFCE8C, Shader.TileMode.CLAMP));
            c.drawRect(b, paint);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    // Vidro: película branca translúcida, brilhos nos cantos e borda clara.
    private class GlassDrawable extends Drawable {
        private final float radius, tl, br, tr, fill;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private final RectF stroke = new RectF();

        GlassDrawable(float radiusDp, float tlDp, float brDp, float trDp, float fillAlpha) {
            this.radius = radiusDp;
            this.tl = tlDp;
            this.br = brDp;
            this.tr = trDp;
            this.fill = fillAlpha;
        }

        @Override
        public void draw(Canvas c) {
            rect.set(getBounds());
            float r = fpx(radius);
            path.reset();
            path.addRoundRect(rect, r, r, Path.Direction.CW);

            c.save();
            c.clipPath(path);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                    new int[]{white(fill + 0.06f), white(0f), white(fill * 0.5f)},
                    new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(rect, paint);

            paint.setShader(new RadialGradient(rect.left, rect.top, fpx(tl),
                    white(0.9f), white(0f), Shader.TileMode.CLAMP));
            c.drawRect(rect, paint);
            paint.setShader(new RadialGradient(rect.right, rect.bottom, fpx(br),
                    white(0.7f), white(0f), Shader.TileMode.CLAMP));
            c.drawRect(rect, paint);
            paint.setShader(new RadialGradient(rect.right, rect.top, fpx(tr),
                    white(0.4f), white(0f), Shader.TileMode.CLAMP));
            c.drawRect(rect, paint);

            c.restore();

            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(fpx(1));
            paint.setColor(white(0.6f));
            stroke.set(rect);
            stroke.inset(fpx(0.5f), fpx(0.5f));
            c.drawRoundRect(stroke, r, r, paint);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
