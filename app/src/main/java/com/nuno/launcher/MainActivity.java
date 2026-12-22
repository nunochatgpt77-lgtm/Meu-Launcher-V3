package com.nuno.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private TextView clockView;
    private TextView dateView;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    @Override
    public void onBackPressed() {
        // Launcher: não sai da página inicial.
    }

    private void updateClock() {
        Date now = new Date();
        clockView.setText(new SimpleDateFormat("HH:mm", new Locale("pt", "PT")).format(now));
        dateView.setText(new SimpleDateFormat("EEEE, d 'de' MMMM", new Locale("pt", "PT")).format(now));
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    private GradientDrawable glass(int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.argb(40, 255, 255, 255));
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), Color.argb(140, 255, 255, 255));
        return d;
    }

    private View buildUi() {
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF22336A, 0xFF5C5FA0, 0xFFD98E88, 0xFFF2B585, 0xFF2C5C78, 0xFF16324A});

        FrameLayout root = new FrameLayout(this);
        root.setBackground(background);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(32), dp(32), dp(32), dp(24));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.END);

        dateView = new TextView(this);
        dateView.setTextColor(Color.WHITE);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);

        clockView = new TextView(this);
        clockView.setTextColor(Color.WHITE);
        clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 44);
        clockView.setTypeface(null, Typeface.BOLD);

        header.addView(dateView);
        header.addView(clockView);
        column.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(grid);

        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollParams.topMargin = dp(24);
        column.addView(scroll, scrollParams);

        for (ResolveInfo info : loadApps()) {
            grid.addView(buildTile(info));
        }

        root.addView(column, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        updateClock();
        return root;
    }

    private View buildTile(final ResolveInfo info) {
        PackageManager pm = getPackageManager();

        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(glass(24));
        tile.setPadding(dp(8), dp(16), dp(8), dp(16));

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(info.loadIcon(pm));
        tile.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));

        TextView label = new TextView(this);
        label.setText(info.loadLabel(pm));
        label.setTextColor(Color.WHITE);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                dp(96), LinearLayout.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(6);
        tile.addView(label, labelParams);

        tile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent launch = getPackageManager()
                        .getLaunchIntentForPackage(info.activityInfo.packageName);
                if (launch != null) {
                    startActivity(launch);
                }
            }
        });

        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = dp(110);
        params.height = dp(120);
        params.setMargins(dp(6), dp(6), dp(6), dp(6));
        tile.setLayoutParams(params);
        return tile;
    }

    private List<ResolveInfo> loadApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = new ArrayList<>(pm.queryIntentActivities(main, 0));
        Collections.sort(apps, (a, b) -> a.loadLabel(pm).toString()
                .compareToIgnoreCase(b.loadLabel(pm).toString()));
        return apps;
    }
}
