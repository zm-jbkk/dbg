package com.rtdbg;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final int REQ_OVERLAY = 1001;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView statusView;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(buildUi());
        refresh();
        if (!canOverlay()) askOverlay();
    }

    private int dp(int v) {
        return (int)(v * getResources().getDisplayMetrics().density);
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0D1117);
        root.setPadding(dp(24), dp(60), dp(24), dp(24));

        TextView title = new TextView(this);
        title.setText("RTDBG");
        title.setTextColor(0xFF58A6FF);
        title.setTextSize(30);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("\u5185\u5b58\u8c03\u8bd5\u5668 \u00b7 \u8d70\u5185\u6838\u9a71\u52a8 \u00b7 \u65e0\u75d5");
        sub.setTextColor(0xFF8B949E);
        sub.setTextSize(13);
        sub.setPadding(0, dp(6), 0, dp(28));
        root.addView(sub);

        statusView = new TextView(this);
        statusView.setText("\u6b63\u5728\u68c0\u6d4b\u9a71\u52a8...");
        statusView.setTextColor(0xFFD29922);
        statusView.setTextSize(13);
        statusView.setTypeface(Typeface.MONOSPACE);
        statusView.setPadding(0, 0, 0, dp(6));
        root.addView(statusView);

        Button recheck = mkBtn("\u91cd\u65b0\u68c0\u6d4b", 0xFF21262D, dp(40));
        recheck.setOnClickListener(v -> refresh());
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, dp(40));
        rp.topMargin = dp(4);
        root.addView(recheck, rp);

        Button start = mkBtn("\u542f\u52a8\u60ac\u6d6e\u7a97", 0xFF238636, dp(50));
        start.setOnClickListener(v -> {
            if (!canOverlay()) { askOverlay(); return; }
            startService(new Intent(this, FloatService.class));
            Toast.makeText(this, "\u60ac\u6d6e\u7a97\u5df2\u542f\u52a8", Toast.LENGTH_SHORT).show();
            finish();
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(50));
        sp.topMargin = dp(16);
        root.addView(start, sp);

        Button kill = mkBtn("\u5173\u95ed\u60ac\u6d6e\u7a97", 0xFF8B1C1C, dp(48));
        kill.setOnClickListener(v -> {
            FloatService.halt(this);
            Toast.makeText(this, "\u5df2\u5173\u95ed", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(-1, dp(48));
        kp.topMargin = dp(10);
        root.addView(kill, kp);

        TextView help = new TextView(this);
        help.setText("\n\u7528\u6cd5\uff1a\n"
                + "1. \u5148\u6253\u5f00\u6e38\u620f\n"
                + "2. \u70b9\u300c\u542f\u52a8\u60ac\u6d6e\u7a97\u300d\n"
                + "3. \u9996\u6b21\u4f1a\u5f39 su \u6388\u6743\uff0c\u9009\u300c\u6c38\u4e45\u5141\u8bb8\u300d\n"
                + "4. \u56de\u5230\u6e38\u620f\uff0c\u8f93\u5165\u5730\u5740\n"
                + "   \u2192 \u8bfb / \u5199 / \u65ad\u70b9 / \u5f15\u7528\n\n"
                + "\u60ac\u6d6e\u7a97\u53ef\u62d6\u52a8\u6807\u9898\u680f\u79fb\u52a8\n"
                + "\u70b9 \u00d7 \u5173\u95ed");
        help.setTextColor(0xFF8B949E);
        help.setTextSize(12);
        help.setTypeface(Typeface.MONOSPACE);
        help.setPadding(0, dp(26), 0, 0);
        root.addView(help);

        return root;
    }

    private Button mkBtn(String t, int color, int h) {
        Button btn = new Button(this);
        btn.setText(t);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(15);
        btn.setBackgroundColor(color);
        btn.setAllCaps(false);
        btn.setLayoutParams(new LinearLayout.LayoutParams(-1, h));
        return btn;
    }

    /** \u5f02\u6b65\u5237\u65b0\u72b6\u6001\uff0c\u4e0d\u5835\u4e3b\u7ebf\u7a0b */
    private void refresh() {
        statusView.setText("\u6b63\u5728\u68c0\u6d4b\u9a71\u52a8...");
        statusView.setTextColor(0xFFD29922);
        new Thread(() -> {
            final String st = Drv.status();
            ui.post(() -> {
                boolean ok = st != null && st.startsWith("/dev/qos");
                statusView.setText("\u9a71\u52a8: " + st);
                statusView.setTextColor(ok ? 0xFF3FB950 : 0xFFF85149);
            });
        }).start();
    }

    private boolean canOverlay() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        return Settings.canDrawOverlays(this);
    }

    private void askOverlay() {
        Toast.makeText(this, "\u8bf7\u5f00\u542f\u60ac\u6d6e\u7a97\u6743\u9650", Toast.LENGTH_LONG).show();
        try {
            startActivityForResult(new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())), REQ_OVERLAY);
        } catch (Exception e) {}
    }
}
