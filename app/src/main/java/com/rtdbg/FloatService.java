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

    /** \u4ece\u5916\u90e8\u505c\u6b62\u60ac\u6d6e\u7a97 */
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
        b.setTextSize(11);
        b.setBackgroundColor(bg);
        b.setAllCaps(false);
        b.setPadding(dp(8), 0, dp(8), 0);
        b.setOnClickListener(l);
        return b;
    }

    private EditText et(String hint, int w) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(0xFFC9D1D9);
        e.setHintTextColor(0xFF6E7681);
        e.setTextSize(11);
        e.setTypeface(Typeface.MONOSPACE);
        e.setBackgroundColor(0xFF161B22);
        e.setPadding(dp(8), dp(4), dp(8), dp(4));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(w), dp(34));
        p.rightMargin = dp(4);
        e.setLayoutParams(p);
        return e;
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xE60D1117);
        root.setPadding(dp(10), dp(8), dp(10), dp(10));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        bar.addView(tv("RTDBG", 0xFF58A6FF, 15, true));

        stat = tv("", 0xFF8B949E, 10, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, -2, 1);
        sp.leftMargin = dp(8);
        bar.addView(stat, sp);

        Button close = btn("\u00d7", 0xFF8B1C1C, v -> stopSelf());
        close.setTextSize(16);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(34), dp(30));
        bar.addView(close, cp);
        root.addView(bar);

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

        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        r1.setPadding(0, dp(8), 0, 0);
        addrIn = et("0x7a3f0010", 116);
        r1.addView(addrIn);
        lenIn = et("128", 44);
        r1.addView(lenIn);
        r1.addView(btn("\u8bfb", 0xFF238636, v -> doRead()));
        r1.addView(btn("\u6620\u5c04", 0xFF21262D, v -> doMaps()));
        root.addView(r1);

        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        r2.setPadding(0, dp(6), 0, 0);
        wdataIn = et("44332211", 150);
        r2.addView(wdataIn);
        r2.addView(btn("\u5199\u5165", 0xFF8B1C1C, v -> doWrite()));
        root.addView(r2);

        LinearLayout r3 = new LinearLayout(this);
        r3.setOrientation(LinearLayout.HORIZONTAL);
        r3.setPadding(0, dp(6), 0, 0);
        r3.addView(btn("\u65adw", 0xFF1F6FEB, v -> doBp("w")));
        r3.addView(btn("\u65adr", 0xFF1F6FEB, v -> doBp("r")));
        r3.addView(btn("\u547d\u4e2d", 0xFF21262D, v -> doBpGet()));
        r3.addView(btn("\u5378", 0xFF21262D, v -> doBpClear()));
        root.addView(r3);

        out = tv("\u5c31\u7eea", 0xFF7EE787, 10, false);
        out.setPadding(dp(6), dp(6), dp(6), dp(6));
        out.setBackgroundColor(0xFF0D1117);
        ScrollView sv = new ScrollView(this);
        sv.addView(out);
        LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(-1, dp(150));
        svp.topMargin = dp(8);
        root.addView(sv, svp);

        bpOut = tv("", 0xFFF0883E, 10, false);
        bpOut.setPadding(dp(6), dp(4), dp(6), dp(4));
        root.addView(bpOut);

        panel = root;
        lp = new WindowManager.LayoutParams(
                dp(310), WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(16);
        lp.y = dp(120);

        wm.addView(panel, lp);

        new Thread(() -> {
            targetPid = Drv.pidOf("com.tencent.tmgp.dfm");
            ui.post(() -> stat.setText(targetPid > 0
                    ? "dfm:" + targetPid : Drv.status()));
        }).start();
    }

    private long addr() {
        String s = addrIn.getText().toString().trim();
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
        try { return Long.parseLong(s, 16); } catch (Exception e) { return -1; }
    }

    private void doRead() {
        long a = addr();
        int len;
        try { len = Integer.parseInt(lenIn.getText().toString().trim()); }
        catch (Exception e) { len = 128; }
        if (a < 0) { out.setText("\u5730\u5740\u65e0\u6548"); return; }
        if (targetPid < 0) { out.setText("\u672a\u627e\u5230\u76ee\u6807\u8fdb\u7a0b"); return; }
        out.setText("\u8bfb\u53d6\u4e2d...");
        final int L = len;
        new Thread(() -> {
            String hex = Drv.read(targetPid, a, L);
            ui.post(() -> out.setText(hex == null ? "\u8bfb\u5931\u8d25" : fmt(hex)));
        }).start();
    }

    private String fmt(String hex) {
        StringBuilder sb = new StringBuilder();
        String[] bs = hex.trim().split("\\s+");
        for (int i = 0; i < bs.length; i += 16) {
            sb.append(String.format("+%04x  ", i));
            StringBuilder asc = new StringBuilder();
            for (int j = i; j < Math.min(i + 16, bs.length); j++) {
                sb.append(bs[j]).append(' ');
                try {
                    int c = Integer.parseInt(bs[j], 16);
                    asc.append(c >= 32 && c < 127 ? (char) c : '.');
                } catch (Exception e) { asc.append('?'); }
            }
            sb.append(" |").append(asc).append("|\n");
        }
        return sb.toString();
    }

    private void doWrite() {
        long a = addr();
        String d = wdataIn.getText().toString().replaceAll("\\s", "");
        if (a < 0 || d.isEmpty()) { out.setText("\u5730\u5740/\u6570\u636e\u65e0\u6548"); return; }
        if (targetPid < 0) { out.setText("\u672a\u627e\u5230\u76ee\u6807\u8fdb\u7a0b"); return; }
        final String D = d;
        new Thread(() -> {
            String r = Drv.write(targetPid, a, D);
            ui.post(() -> out.setText(r));
        }).start();
    }

    private void doBp(final String type) {
        long a = addr();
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
