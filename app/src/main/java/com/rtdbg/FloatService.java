package com.rtdbg;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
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
    private View ball;
    private WindowManager.LayoutParams ballLp;
    private Handler ui = new Handler(Looper.getMainLooper());

    private TextView out, stat;
    private EditText pkgIn, addrIn, lenIn, waddrIn, wdataIn, bpAddrIn;
    private int targetPid = -1;

    private static final String DEF_PKG = "com.tencent.tmgp.dfm";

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

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        ui.postDelayed(this::rebuild, 400);
    }

    private void rebuild() {
        // \u4fdd\u5b58\u5f53\u524d\u8f93\u5165\u4e0e\u72b6\u6001
        String sPkg  = pkgIn   != null ? pkgIn.getText().toString()   : DEF_PKG;
        String sAddr = addrIn  != null ? addrIn.getText().toString()  : "";
        String sLen  = lenIn   != null ? lenIn.getText().toString()   : "128";
        String sWa   = waddrIn != null ? waddrIn.getText().toString() : "";
        String sWd   = wdataIn != null ? wdataIn.getText().toString() : "";
        String sBp   = bpAddrIn!= null ? bpAddrIn.getText().toString(): "";
        boolean wasBall = false;
        if (ball != null) {
            try { wasBall = ball.isAttachedToWindow(); } catch (Exception e) {}
        }
        if (panel != null && wm != null) {
            try { wm.removeView(panel); } catch (Exception e) {}
        }
        build();
        // \u6062\u590d\u8f93\u5165
        if (pkgIn   != null) pkgIn.setText(sPkg);
        if (addrIn  != null) addrIn.setText(sAddr);
        if (lenIn   != null) lenIn.setText(sLen);
        if (waddrIn != null) waddrIn.setText(sWa);
        if (wdataIn != null) wdataIn.setText(sWd);
        if (bpAddrIn!= null) bpAddrIn.setText(sBp);
        if (wasBall) toBall();
    }

    private int dp(int v) { return (int)(v * getResources().getDisplayMetrics().density); }

    private boolean landscape() {
        return getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
    }

    // ===== 部件 =====
    private TextView lbl(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(0xFF8B949E);
        v.setTextSize(11);
        v.setTypeface(Typeface.MONOSPACE);
        v.setPadding(dp(2), dp(7), 0, dp(2));
        return v;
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
        b.setTextSize(12);
        b.setBackgroundColor(bg);
        b.setAllCaps(false);
        b.setPadding(0, 0, 0, 0);
        b.setMinHeight(0);
        b.setMinWidth(0);
        b.setMinimumHeight(0);
        b.setMinimumWidth(0);
        b.setOnClickListener(v -> { wantFocus(false); l.onClick(v); });
        return b;
    }

    private EditText et(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(0xFFC9D1D9);
        e.setHintTextColor(0xFF5B636E);
        e.setTextSize(12);
        e.setTypeface(Typeface.MONOSPACE);
        e.setBackgroundColor(0xFF161B22);
        e.setPadding(dp(8), 0, dp(8), 0);
        e.setMinHeight(0);
        e.setMinimumHeight(0);
        e.setSingleLine(true);
        e.setOnClickListener(v -> wantFocus(true));
        return e;
    }

    private LinearLayout vbox() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        return r;
    }

    private LinearLayout hrow() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(38));
        p.topMargin = dp(2);
        r.setLayoutParams(p);
        return r;
    }

    private void add(LinearLayout row, View v, float w) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, w);
        p.rightMargin = dp(4);
        row.addView(v, p);
    }

    // ===== 输入块 =====
    private LinearLayout blockTarget() {
        LinearLayout b = vbox();
        b.addView(lbl("\u76ee\u6807\u8fdb\u7a0b\uff08\u5305\u540d \u6216 PID\uff09"));
        LinearLayout r = hrow();
        pkgIn = et(DEF_PKG);
        add(r, pkgIn, 1f);
        add(r, btn("\u67e5\u627e", 0xFF1F6FEB, v -> doFind()), 0.34f);
        b.addView(r);
        return b;
    }

    private LinearLayout blockRead() {
        LinearLayout b = vbox();
        b.addView(lbl("\u5185\u5b58\u5730\u5740\uff08\u5341\u516d\u8fdb\u5236\uff09+ \u8bfb\u53d6\u957f\u5ea6"));
        LinearLayout r = hrow();
        addrIn = et("0x7a3f001234");
        add(r, addrIn, 1f);
        lenIn = et("128");
        add(r, lenIn, 0.26f);
        add(r, btn("\u8bfb\u53d6", 0xFF238636, v -> doRead()), 0.34f);
        add(r, btn("\u5185\u5b58\u6620\u5c04", 0xFF21262D, v -> doMaps()), 0.44f);
        b.addView(r);
        return b;
    }

    private LinearLayout blockWrite() {
        LinearLayout b = vbox();
        b.addView(lbl("\u5199\u5165\uff1a\u5730\u5740 + \u6570\u636e\uff08\u5341\u516d\u8fdb\u5236\u5b57\u8282\uff0c\u5982 44332211\uff09"));
        LinearLayout r = hrow();
        waddrIn = et("0x7a3f001234");
        add(r, waddrIn, 1f);
        wdataIn = et("44332211");
        add(r, wdataIn, 0.8f);
        add(r, btn("\u5199\u5165", 0xFF8B1C1C, v -> doWrite()), 0.34f);
        b.addView(r);
        return b;
    }

    private LinearLayout blockBreak() {
        LinearLayout b = vbox();
        b.addView(lbl("\u65ad\u70b9\u5730\u5740\uff08\u5341\u516d\u8fdb\u5236\uff09\u2192 \u8bbe\u5b9a / \u53d6\u547d\u4e2d / \u5378\u9664"));
        LinearLayout r = hrow();
        bpAddrIn = et("0x7a3f001234");
        add(r, bpAddrIn, 1f);
        add(r, btn("\u5199\u65ad", 0xFF1F6FEB, v -> doBp("w")), 0.36f);
        add(r, btn("\u8bfb\u65ad", 0xFF1F6FEB, v -> doBp("r")), 0.36f);
        add(r, btn("\u547d\u4e2d", 0xFF21262D, v -> doBpGet()), 0.36f);
        add(r, btn("\u5378", 0xFF21262D, v -> doBpClear()), 0.28f);
        b.addView(r);
        return b;
    }

    private LinearLayout blockRef() {
        LinearLayout b = vbox();
        b.addView(lbl("\u627e\u5f15\u7528\uff08\u8c01\u5728\u8bfb\u5199\u4e0a\u9762\u8fd9\u4e2a\u5730\u5740\uff0c\u626b\u6574\u4e2a\u6a21\u5757\uff0c\u8f83\u6162\uff09"));
        LinearLayout r = hrow();
        add(r, btn("\u5f15\u7528", 0xFF1F6FEB, v -> doRef()), 1f);
        add(r, btn("\u6808\u56de\u6eaf", 0xFF21262D, v -> doBt()), 1f);
        b.addView(r);
        return b;
    }

    // ===== 主构建 =====
    private void build() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int SW = dm.widthPixels;
        int SH = dm.heightPixels;
        // \u5e95\u90e8\u7559\u51fa\u624b\u52bf/\u5bfc\u822a\u533a\uff0c\u4e0d\u80fd\u76d6\u4f4f\u8fd4\u56de\u952e
        int navSafe = dp(90);
        int winW = Math.min((int)(SW * 0.92f), SW - dp(24));
        int winH = Math.min((int)(SH * 0.85f), SH - navSafe - dp(48));
        boolean land = landscape();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xF50D1117);
        root.setPadding(dp(10), dp(8), dp(10), dp(10));

        // 标题栏
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(tv("RTDBG", 0xFF58A6FF, 16, true));
        stat = tv("\u68c0\u6d4b\u4e2d...", 0xFF8B949E, 10, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, -2, 1);
        sp.leftMargin = dp(8);
        bar.addView(stat, sp);
        Button close = btn("\u00d7", 0xFF8B1C1C, v -> toBall());
        close.setTextSize(18);
        bar.addView(close, new LinearLayout.LayoutParams(dp(36), dp(30)));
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
                        clampXY();
                        wm.updateViewLayout(panel, lp); return true;
                }
                return false;
            }
        });

        // 横屏左右分栏 / 竖屏上下
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, 0, 1f);
        mp.topMargin = dp(6);
        root.addView(main, mp);

        // 输入栏
        LinearLayout left = vbox();
        left.addView(blockTarget());
        left.addView(blockRead());
        left.addView(blockWrite());
        left.addView(blockBreak());
        left.addView(blockRef());

        // 输出栏
        out = tv(
                "────── 怎么用（第一次看这个）──────\n"
              + "\n"
              + "① 最上面先填包名，点「查找」\n"
              + "   例: com.tencent.tmgp.dfm\n"
              + "   或在 AGG 里看进程号，直接填数字\n"
              + "\n"
              + "② 地址从 AGG 复制过来\n"
              + "   填进「内存地址」框，点「读取」\n"
              + "   能看到 16 进制内容就说明对了\n"
              + "\n"
              + "③ 想知道这个地址谁在改\n"
              + "   把地址填进「断点地址」框\n"
              + "   点「引用」（扫模块，5~20秒）\n"
              + "   输出会列出: STR=谁在写 LDR=谁在读\n"
              + "   格式是 函数名+偏移，直接看得懂\n"
              + "\n"
              + "④ 想抓调用链\n"
              + "   点「读断」→ 回游戏触发一下\n"
              + "   → 点「命中」看 pc/sp/寄存器\n"
              + "   把 sp 值填进断点框，点「栈回溯」\n"
              + "\n"
              + "⑤ 改值\n"
              + "   地址 + 十六进制数据（如 44332211）\n"
              + "   点「写入」\n"
              + "\n"
              + "点右上角 × 会缩成小球，点小球重新打开\n"
              + "长按小球 = 真正退出",
                0xFF7EE787, 11, false);
        out.setTextIsSelectable(true);
        out.setPadding(dp(8), dp(6), dp(8), dp(6));
        out.setBackgroundColor(0xFF010409);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF010409);
        sv.addView(out);
        if (land) {
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, -1, 1.15f);
            lp1.rightMargin = dp(10);
            main.addView(left, lp1);
            main.addView(sv, new LinearLayout.LayoutParams(0, -1, 1f));
        } else {
            main.addView(left, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, 0, 1f);
            lp2.topMargin = dp(8);
            main.addView(sv, lp2);
        }

        panel = root;
        lp = new WindowManager.LayoutParams(
                winW, winH,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = (SW - winW) / 2;
        lp.y = dp(36);
        wm.addView(panel, lp);
    }

    // ===== 焦点控制 =====
    // 默认不可聚焦（返回键/手势能穿透到系统）
    // 点输入框时临时可聚焦（能弹键盘），点按钮时收回
    private void wantFocus(final boolean yes) {
        if (panel == null || wm == null || lp == null) return;
        final int F = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        final boolean hasFlag = (lp.flags & F) != 0;
        final boolean wantFlag = !yes;
        if (hasFlag == wantFlag) return;
        if (wantFlag) lp.flags |= F;
        else lp.flags &= ~F;
        ui.post(() -> {
            try {
                wm.removeView(panel);
                wm.addView(panel, lp);
            } catch (Exception e) {}
        });
    }

    /** 拖动时把窗口夹在屏幕内，且底部留出手势区 */
    private void clampXY() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int navSafe = dp(90);
        int maxX = dm.widthPixels - lp.width;
        int maxY = dm.heightPixels - lp.height - navSafe;
        if (lp.x < 0) lp.x = 0;
        if (lp.y < 0) lp.y = 0;
        if (lp.x > maxX) lp.x = maxX;
        if (lp.y > maxY) lp.y = maxY;
    }


    /** 小球拖动边界 */
    private void clampBall() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int maxX = dm.widthPixels - ballLp.width;
        int maxY = dm.heightPixels - ballLp.height - dp(90);
        if (ballLp.x < 0) ballLp.x = 0;
        if (ballLp.y < 0) ballLp.y = 0;
        if (ballLp.x > maxX) ballLp.x = maxX;
        if (ballLp.y > maxY) ballLp.y = maxY;
    }
    // ===== 小球模式 =====
    /** 面板 → 小球 */
    private void toBall() {
        if (panel != null) {
            try { wm.removeView(panel); } catch (Exception e) {}
        }
        if (ball == null) ball = makeBall();
        if (ballLp == null) ballLp = makeBallLp();
        try { wm.addView(ball, ballLp); } catch (Exception e) {}
    }

    /** 小球 → 面板 */
    private void toPanel() {
        if (ball != null) {
            try { wm.removeView(ball); } catch (Exception e) {}
        }
        if (panel != null) {
            try { wm.addView(panel, lp); } catch (Exception e) {}
        }
    }

    private WindowManager.LayoutParams makeBallLp() {
        int sz = dp(54);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                sz, sz,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                // \u5c0f\u7403\u4e5f\u4e0d\u80fd\u62a2\u7126\u70b9\uff0c\u5426\u5219\u8fd4\u56de\u952e\u88ab\u5403
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = dp(16);
        p.y = dp(220);
        return p;
    }

    private View makeBall() {
        TextView t = new TextView(this);
        t.setText("R");
        t.setTextColor(Color.WHITE);
        t.setTextSize(17);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xFF1F6FEB);
        g.setStroke(dp(2), 0xFF58A6FF);
        t.setBackground(g);

        t.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy; int sx, sy; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX(); dy = e.getRawY();
                        sx = ballLp.x; sy = ballLp.y; moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getRawX() - dx) > dp(8)
                                || Math.abs(e.getRawY() - dy) > dp(8)) moved = true;
                        ballLp.x = (int)(sx + e.getRawX() - dx);
                        ballLp.y = (int)(sy + e.getRawY() - dy);
                        clampBall();
                        try { wm.updateViewLayout(ball, ballLp); } catch (Exception ex) {}
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) toPanel();
                        return true;
                }
                return false;
            }
        });

        t.setOnLongClickListener(v -> {
            stopSelf();
            return true;
        });
        return t;
    }

    private void refreshStatus() {
        new Thread(() -> {
            final String st = Drv.status();
            final String q = pkgIn != null ? pkgIn.getText().toString() : DEF_PKG;
            final int pid = Drv.pidOf(q);
            ui.post(() -> {
                targetPid = pid;
                stat.setText(pid > 0 ? (q + "  PID=" + pid) : st);
            });
        }).start();
    }

    private long parseAddr(EditText e) {
        String s = e.getText().toString().trim();
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
        try { return Long.parseLong(s, 16); } catch (Exception ex) { return -1; }
    }

    private void needTarget() {
        out.setText("\u672a\u627e\u5230\u76ee\u6807\u8fdb\u7a0b\uff0c\u5148\u5728\u4e0a\u9762\u586b\u5305\u540d\u70b9\u300c\u67e5\u627e\u300d");
        out.setTextColor(0xFFF85149);
    }

    private void doFind() {
        final String q = pkgIn.getText().toString().trim();
        out.setText("\u67e5\u627e " + q + " ...");
        out.setTextColor(0xFFD29922);
        new Thread(() -> {
            final int pid = Drv.pidOf(q);
            final String st = Drv.status();
            ui.post(() -> {
                targetPid = pid;
                if (pid > 0) {
                    stat.setText(q + "  PID=" + pid);
                    out.setTextColor(0xFF3FB950);
                    out.setText("\u5df2\u627e\u5230: " + q + "  PID=" + pid + "\n\u9a71\u52a8: " + st);
                } else {
                    stat.setText(st);
                    out.setTextColor(0xFFF85149);
                    out.setText("\u672a\u627e\u5230\u8fdb\u7a0b: " + q + "\n\u9a71\u52a8: " + st);
                }
            });
        }).start();
    }

    private void doRead() {
        final long a = parseAddr(addrIn);
        int len;
        try { len = Integer.parseInt(lenIn.getText().toString().trim()); }
        catch (Exception e) { len = 128; }
        if (a < 0) { out.setTextColor(0xFFF85149); out.setText("\u5730\u5740\u683c\u5f0f\u9519\uff0c\u5e94\u5982 0x7a3f001234"); return; }
        if (targetPid < 0) { needTarget(); return; }
        out.setTextColor(0xFFD29922);
        out.setText("\u8bfb\u53d6\u4e2d...");
        final int L = len;
        new Thread(() -> {
            String hex = Drv.read(targetPid, a, L);
            ui.post(() -> {
                if (hex == null) {
                    out.setTextColor(0xFFF85149);
                    out.setText("\u8bfb\u5931\u8d25\uff1a\u9875\u672a\u843d\u6216\u5730\u5740\u672a\u6620\u5c04");
                } else {
                    out.setTextColor(0xFF7EE787);
                    out.setText(fmt(hex));
                }
            });
        }).start();
    }

    private String fmt(String hex) {
        StringBuilder sb = new StringBuilder();
        String[] bs = hex.trim().split("\\s+");
        for (int i = 0; i < bs.length; i += 8) {
            sb.append(String.format("+%03x  ", i));
            StringBuilder asc = new StringBuilder();
            for (int j = i; j < Math.min(i + 8, bs.length); j++) {
                sb.append(bs[j]).append(' ');
                try {
                    int c = Integer.parseInt(bs[j], 16);
                    asc.append(c >= 32 && c < 127 ? (char) c : '.');
                } catch (Exception e) { asc.append('?'); }
            }
            sb.append(" |").append(asc).append("|\n");
        }
        return sb.toString().trim();
    }

    private void doWrite() {
        final long a = parseAddr(waddrIn);
        final String d = wdataIn.getText().toString().replaceAll("\\s", "");
        if (a < 0) { out.setTextColor(0xFFF85149); out.setText("\u5730\u5740\u683c\u5f0f\u9519"); return; }
        if (d.isEmpty() || d.length() % 2 != 0) {
            out.setTextColor(0xFFF85149); out.setText("\u6570\u636e\u5e94\u4e3a\u5076\u6570\u4f4d\u5341\u516d\u8fdb\u5236\uff0c\u5982 44332211"); return;
        }
        if (targetPid < 0) { needTarget(); return; }
        new Thread(() -> {
            String r = Drv.write(targetPid, a, d);
            ui.post(() -> {
                out.setTextColor(r.contains("\u4e00\u81f4") ? 0xFF3FB950 : 0xFFD29922);
                out.setText(r);
            });
        }).start();
    }

    private void doRef() {
        final long a = parseAddr(bpAddrIn);
        if (a < 0) { out.setTextColor(0xFFF85149); out.setText("\u5730\u5740\u683c\u5f0f\u9519"); return; }
        if (targetPid < 0) { needTarget(); return; }
        out.setTextColor(0xFFD29922);
        out.setText("\u626b\u63cf\u6a21\u5757\u4e2d\uff0c\u53ef\u80fd\u8981 5~20 \u79d2...");
        new Thread(() -> {
            String r = Drv.ref(targetPid, a);
            ui.post(() -> {
                out.setTextColor(0xFF7EE787);
                out.setText(r == null || r.trim().isEmpty() ? "\u65e0\u5f15\u7528" : r);
            });
        }).start();
    }

    private void doBt() {
        final long a = parseAddr(bpAddrIn);
        if (a < 0) { out.setTextColor(0xFFF85149); out.setText("\u5730\u5740\u683c\u5f0f\u9519"); return; }
        if (targetPid < 0) { needTarget(); return; }
        out.setTextColor(0xFFD29922);
        out.setText("\u6808\u56de\u6eaf\u4e2d...");
        new Thread(() -> {
            String r = Drv.bt(targetPid, a);
            ui.post(() -> {
                out.setTextColor(0xFF7EE787);
                out.setText(r == null || r.trim().isEmpty() ? "\u65e0\u7ed3\u679c" : r);
            });
        }).start();
    }

    private void doBp(final String type) {
        final long a = parseAddr(bpAddrIn);
        if (a < 0) { out.setTextColor(0xFFF85149); out.setText("\u5730\u5740\u683c\u5f0f\u9519"); return; }
        if (targetPid < 0) { needTarget(); return; }
        new Thread(() -> {
            String r = Drv.bpSet(targetPid, a, type);
            ui.post(() -> {
                out.setTextColor(0xFF3FB950);
                out.setText(r);
            });
        }).start();
    }

    private void doBpGet() {
        if (targetPid < 0) { needTarget(); return; }
        new Thread(() -> {
            String r = Drv.bpGet(targetPid, 20);
            ui.post(() -> {
                out.setTextColor(0xFF7EE787);
                out.setText(r == null || r.trim().isEmpty() ? "\u65e0\u547d\u4e2d" : r);
            });
        }).start();
    }

    private void doBpClear() {
        new Thread(() -> {
            String r = Drv.bpClear();
            ui.post(() -> {
                out.setTextColor(0xFFD29922);
                out.setText(r);
            });
        }).start();
    }

    private void doMaps() {
        if (targetPid < 0) { needTarget(); return; }
        new Thread(() -> {
            String r = Drv.maps(targetPid);
            ui.post(() -> {
                out.setTextColor(0xFF8B949E);
                out.setText(r);
            });
        }).start();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        INST = null;
        if (panel != null && wm != null) {
            try { wm.removeView(panel); } catch (Exception e) {}
            panel = null;
        }
        if (ball != null && wm != null) {
            try { wm.removeView(ball); } catch (Exception e) {}
            ball = null;
        }
    }
}
