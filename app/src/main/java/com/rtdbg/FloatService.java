package com.rtdbg;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class FloatService extends Service {

    private static FloatService INST;

    private WindowManager wm;
    private View panel;
    private WindowManager.LayoutParams lp;
    private Handler ui = new Handler(Looper.getMainLooper());

    private TextView out, bpOut, stat;
    private EditText addrIn, lenIn, wdataIn;
    private int targetPid = -1;

    public static void halt(Context c) {
        try { c.stopService(new Intent(c, FloatService.class)); } catch (Exception e) {}
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        INST = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        build();
        refreshStatus();
    }

    private int dp(int v) {
        return (int)(v * getResources().getDisplayMetrics().density);
    }

    private TextView tv(String t, int color, int size, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(color);
        v.setTextSize(size);
        v.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        return v;
    }

    private Button btn(String t, int bg, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t);
        b.setTextColor(Color.WHITE);
        b.setTextSize(10);
        b.setBackgroundColor(bg);
        b.setAllCaps(false);
        b.setPadding(0, 0, 0, 0);
        b.setMinHeight(0);
        b.setMinWidth(0);
        b.setMinimumHeight(0);
        b.setMinimumWidth(0);
        b.setOnClickListener(l);
        return b;
    }

    private EditText et(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(0xFFC9D1D9);
        e.setHintTextColor(0xFF6E7681);
        e.setTextSize(10);
        e.setTypeface(Typeface.MONOSPACE);
        e.setBackgroundColor(0xFF161B22);
        e.setPadding(dp(6), 0, dp(6), 0);
        e.setMinHeight(0);
        e.setMinimumHeight(0);
        return e;
    }

    /** \u6bcf\u884c\u6309\u6743\u91cd\u5206\u914d\u7684\u5bb9\u5668 */
    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams p =
                new LinearLayout.LayoutParams(-1, dp(36));
        p.topMargin = dp(4);
        r.setLayoutParams(p);
        return r;
    }

    private void addW(LinearLayout row, View v, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, weight);
        p.rightMargin = dp(3);
        row.addView(v, p);
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xF20D1117);
        root.setPadding(dp(8), dp(6), dp(8), dp(8));

        // \u6807\u9898\u680f
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = tv("RTDBG", 0xFF58A6FF, 14, true);
        bar.addView(title);

        stat = tv("\u68c0\u6d4b\u4e2d...", 0xFF8B949E, 9, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, -2, 1);
        sp.leftMargin = dp(6);
        bar.addView(stat, sp);

        Button close = btn("\u00d7", 0xFF8B1C1C, v -> stopSelf());
        close.setTextSize(16);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(32), dp(28));
        bar.addView(close, cp);
        root.addView(bar);

        // \u62d6\u52a8
        bar.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy; int sx, sy;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX(); dy = e.getRawY();
                        sx = lp.x; sy = lp.y; return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = (int)(sx + e.getRawX() - dx);
                        lp.y = (int)(sy + e.getRawY() - dy);
                        wm.updateViewLayout(panel, lp); return true;
                }
                return false;
            }
        });

        // \u7b2c1\u884c\uff1a\u5730\u5740 + \u957f\u5ea6 + \u8bfb + \u6620\u5c04
        LinearLayout r1 = row();
        addrIn = et("0x7a3f0010");
        addW(r1, addrIn, 2.6f);
        lenIn = et("128");
        addW(r1, lenIn, 0.9f);
        addW(r1, btn("\u8bfb", 0xFF238636, v -> doRead()), 0.8f);
        addW(r1, btn("\u6620\u5c04", 0xFF21262D, v -> doMaps()), 0.9f);
        root.addView(r1);

        // \u7b2c2\u884c\uff1a\u5199\u5165\u6570\u636e + \u5199 + \u5f15\u7528
        LinearLayout r2 = row();
        wdataIn = et("44332211");
        addW(r2, wdataIn, 2.6f);
        addW(r2, btn("\u5199\u5165", 0xFF8B1C1C, v -> doWrite()), 1.0f);
        addW(r2, btn("\u5f15\u7528", 0xFF1F6FEB, v -> doRef()), 1.0f);
        root.addView(r2);

        // \u7b2c3\u884c\uff1a\u65ad\u70b9
        LinearLayout r3 = row();
        addW(r3, btn("\u65adw", 0xFF1F6FEB, v -> doBp("w")), 1f);
        addW(r3, btn("\u65adr", 0xFF1F6FEB, v -> doBp("r")), 1f);
        addW(r3, btn("\u547d\u4e2d", 0xFF21262D, v -> doBpGet()), 1f);
        addW(r3, btn("\u5378", 0xFF21262D, v -> doBpClear()), 1f);
        root.addView(r3);

        // \u8f93\u51fa\u533a
        out = tv("\u5c31\u7eea", 0xFF7EE787, 9, false);
        out.setPadding(dp(5), dp(4), dp(5), dp(4));
        out.setBackgroundColor(0xFF0D1117);
        ScrollView sv = new ScrollView(this);
        sv.addView(out);
        LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(-1, dp(130));
        svp.topMargin = dp(5);
        root.addView(sv, svp);

        bpOut = tv("", 0xFFF0883E, 9, false);
        bpOut.setPadding(dp(5), dp(2), dp(5), dp(2));
        root.addView(bpOut);

        panel = root;
        lp = new WindowManager.LayoutParams(
                dp(330), WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(8);
        lp.y = dp(80);

        wm.addView(panel, lp);
    }

    /** \u5f02\u6b65\u5237\u65b0\u72b6\u6001\uff08\u9996\u6b21\u4f1a\u5f39 su \u6388\u6743\uff09 */
    private void refreshStatus() {
        new Thread(() -> {
            final String st = Drv.status();
            final int pid = Drv.pidOf("com.tencent.tmgp.dfm");
            ui.post(() -> {
                stat.setText(pid > 0 ? ("dfm:" + pid) : st);
                targetPid = pid;
            });
        }).start();
    }

    private long addr() {
        String s = addrIn.getText().toString().trim();
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
        try { return Long.parseLong(s, 16); } catch (Exception e) { return -1; }
    }

    private void doRead() {
        final long a = addr();
        int len;
        try { len = Integer.parseInt(lenIn.getText().toString().trim()); }
        catch (Exception e) { len = 128; }
        if (a < 0) { out.setText("\u5730\u5740\u65e0\u6548"); return; }
        if (targetPid < 0) { out.setText("\u672a\u627e\u5230\u76ee\u6807\u8fdb\u7a0b\uff0c\u5148\u6253\u5f00\u6e38\u620f"); return; }
        out.setText("\u8bfb\u53d6\u4e2d...");
        final int L = len;
        new Thread(() -> {
            String hex = Drv.read(targetPid, a, L);
            ui.post(() -> out.setText(hex == null ? "\u8bfb\u5931\u8d25\uff08\u9875\u672a\u843d / \u5730\u5740\u9519\uff09" : fmt(hex)));
        }).start();
    }

    private String fmt(String hex) {
        StringBuilder sb = new StringBuilder();
        String[] bs = hex.trim().split("\\s+");
        for (int i = 0; i < bs.length; i += 8) {
            sb.append(String.format("+%03x ", i));
            for (int j = i; j < Math.min(i + 8, bs.length); j++) sb.append(bs[j]).append(' ');
            sb.append('\n');
        }
        return sb.toString().trim();
    }

    private void doWrite() {
        final long a = addr();
        final String d = wdataIn.getText().toString().replaceAll("\\s", "");
        if (a < 0 || d.isEmpty()) { out.setText("\u5730\u5740/\u6570\u636e\u65e0\u6548"); return; }
        if (targetPid < 0) { out.setText("\u672a\u627e\u5230\u76ee\u6807\u8fdb\u7a0b"); return; }
        new Thread(() -> {
            String r = Drv.write(targetPid, a, d);
            ui.post(() -> out.setText(r));
        }).start();
    }

    private void doRef() {
        final long a = addr();
        if (a < 0) { out.setText("\u5730\u5740\u65e0\u6548"); return; }
        if (targetPid < 0) { out.setText("\u672a\u627e\u5230\u76ee\u6807\u8fdb\u7a0b"); return; }
        out.setText("\u626b\u63cf\u4e2d\uff08\u53ef\u80fd\u8981\u5341\u51e0\u79d2\uff09...");
        new Thread(() -> {
            String r = Drv.ref(targetPid, a);
            ui.post(() -> out.setText(r == null || r.isEmpty() ? "\u65e0\u5f15\u7528" : r));
        }).start();
    }

    private void doBp(final String type) {
        final long a = addr();
        if (a < 0) { out.setText("\u5730\u5740\u65e0\u6548"); return; }
        if (targetPid < 0) { out.setText("\u672a\u627e\u5230\u76ee\u6807\u8fdb\u7a0b"); return; }
        new Thread(() -> {
            String r = Drv.bpSet(targetPid, a, type);
            ui.post(() -> bpOut.setText(r.trim()));
        }).start();
    }

    private void doBpGet() {
        if (targetPid < 0) { out.setText("\u672a\u627e\u5230\u76ee\u6807\u8fdb\u7a0b"); return; }
        new Thread(() -> {
            String r = Drv.bpGet(targetPid, 10);
            ui.post(() -> bpOut.setText(r.trim()));
        }).start();
    }

    private void doBpClear() {
        new Thread(() -> {
            String r = Drv.bpClear();
            ui.post(() -> bpOut.setText(r.trim()));
        }).start();
    }

    private void doMaps() {
        if (targetPid < 0) { out.setText("\u672a\u627e\u5230\u76ee\u6807\u8fdb\u7a0b"); return; }
        new Thread(() -> {
            String r = Drv.maps(targetPid);
            ui.post(() -> out.setText(r));
        }).start();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        INST = null;
        if (panel != null && wm != null) {
            try { wm.removeView(panel); } catch (Exception e) {}
        }
    }
}
