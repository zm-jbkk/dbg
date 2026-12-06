package com.rtdbg;

import android.app.AlertDialog;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FloatService extends Service {

    private static FloatService INST;
    private static final int P_CODE = 0, P_MEM = 1, P_BP = 2, P_BT = 3, P_LOG = 4;
    private int page = P_CODE;

    private WindowManager wm;
    private View panel, ball;
    private WindowManager.LayoutParams lp, ballLp;
    private Handler ui = new Handler(Looper.getMainLooper());

    private TextView stat;
    private EditText pkgIn;
    private int targetPid = -1;
    private String curPkg = "com.tencent.tmgp.dfm";

    private EditText codeAddrIn;
    private LinearLayout codeRows;
    private JumpLineView jumpView;
    private long codeBase = 0;
    private int codeCount = 44;
    private final List<String[]> codeData = new ArrayList<>();
    private int selRow = -1;

    private LinearLayout memList;
    private EditText memAddrIn;
    private long memBase = 0;
    private int memRows = 64;
    private final Map<Long, Boolean> expanded = new HashMap<>();

    private TextView outBp, outBt, outLog;
    private final StringBuilder logBuf = new StringBuilder();

    private long bpAddr = 0;
    private static final String DEF_PKG = "com.tencent.tmgp.dfm";
    private static final int ROW_H = 26;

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

    private int dp(int v) { return (int)(v * getResources().getDisplayMetrics().density); }

    private TextView lbl(String t) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextColor(0xFF8B949E); v.setTextSize(10);
        v.setTypeface(Typeface.MONOSPACE);
        v.setPadding(dp(2), dp(6), 0, dp(2));
        return v;
    }

    private TextView tv(String t, int color, int size, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextColor(color); v.setTextSize(size);
        v.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        return v;
    }

    private Button btn(String t, int bg, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t); b.setTextColor(Color.WHITE); b.setTextSize(11);
        b.setBackgroundColor(bg); b.setAllCaps(false);
        b.setPadding(0, 0, 0, 0);
        b.setMinHeight(0); b.setMinWidth(0); b.setMinimumHeight(0); b.setMinimumWidth(0);
        b.setOnClickListener(v -> { wantFocus(false); l.onClick(v); });
        return b;
    }

    private EditText et(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setTextColor(0xFFC9D1D9); e.setHintTextColor(0xFF5B636E);
        e.setTextSize(11); e.setTypeface(Typeface.MONOSPACE);
        e.setBackgroundColor(0xFF161B22);
        e.setPadding(dp(6), 0, dp(6), 0);
        e.setMinHeight(0); e.setMinimumHeight(0); e.setSingleLine(true);
        e.setOnClickListener(v -> wantFocus(true));
        return e;
    }

    private void wantFocus(final boolean yes) {
        if (panel == null || wm == null || lp == null) return;
        final int F = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        final boolean hasFlag = (lp.flags & F) != 0;
        final boolean wantFlag = !yes;
        if (hasFlag == wantFlag) return;
        if (wantFlag) lp.flags |= F; else lp.flags &= ~F;
        ui.post(() -> { try { wm.removeView(panel); wm.addView(panel, lp); } catch (Exception e) {} });
    }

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

    class JumpLineView extends View {
        final List<int[]> jumps = new ArrayList<>();
        JumpLineView(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFF8839EF); p.setStrokeWidth(dp(2)); p.setStyle(Paint.Style.STROKE);
            float w = getWidth();
            for (int[] j : jumps) {
                float y1 = j[0] * dp(ROW_H) + dp(ROW_H) / 2f;
                float y2 = j[1] * dp(ROW_H) + dp(ROW_H) / 2f;
                float x = w - dp(3);
                Path path = new Path();
                path.moveTo(x, y1);
                float cx = x - dp(13);
                path.cubicTo(cx, y1, cx, y2, x, y2);
                canvas.drawPath(path, p);
                canvas.drawCircle(x, y1, dp(3), p);
                canvas.drawCircle(x, y2, dp(3), p);
            }
        }
    }

    private void build() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int SW = dm.widthPixels, SH = dm.heightPixels;
        int navSafe = dp(90);
        int winW = Math.min((int)(SW * 0.95f), SW - dp(12));
        int winH = Math.min((int)(SH * 0.85f), SH - navSafe - dp(44));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xF70D1117);
        root.setPadding(dp(8), dp(6), dp(8), dp(8));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(tv("RTDBG", 0xFF58A6FF, 16, true));
        stat = tv("检测中...", 0xFF8B949E, 10, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, -2, 1);
        sp.leftMargin = dp(8);
        bar.addView(stat, sp);
        stat.setOnClickListener(v -> { wantFocus(false); showProcPicker(); });
        Button close = btn("\u00d7", 0xFF8B1C1C, v -> toBall());
        close.setTextSize(18);
        bar.addView(close, new LinearLayout.LayoutParams(dp(36), dp(30)));
        root.addView(bar);

        bar.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy; int sx, sy;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX(); dy = e.getRawY(); sx = lp.x; sy = lp.y; return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = (int)(sx + e.getRawX() - dx);
                        lp.y = (int)(sy + e.getRawY() - dy);
                        clampXY();
                        try { wm.updateViewLayout(panel, lp); } catch (Exception ex) {}
                        return true;
                }
                return false;
            }
        });

        String[] names = {"\u4ee3\u7801", "\u5185\u5b58", "\u65ad\u70b9", "\u6808\u56de\u6eaf", "\u65e5\u5fd7"};
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, dp(32));
        tp.topMargin = dp(6);
        root.addView(tabs, tp);
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            Button tb = btn(names[i], page == i ? 0xFF1F6FEB : 0xFF21262D, v -> { page = idx; rebuild(); });
            LinearLayout.LayoutParams bpp = new LinearLayout.LayoutParams(0, -1, 1f);
            bpp.rightMargin = dp(2);
            tabs.addView(tb, bpp);
        }

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(-1, 0, 1f);
        bp2.topMargin = dp(5);
        root.addView(body, bp2);

        switch (page) {
            case P_CODE: buildCode(body); break;
            case P_MEM: buildMem(body); break;
            case P_BP: buildBp(body); break;
            case P_BT: buildBt(body); break;
            default: buildLog(body); break;
        }

        buildToolbar(root);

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
        lp.y = dp(30);
        wm.addView(panel, lp);
    }

    // ===== 页：代码 =====
    private void buildCode(LinearLayout body) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(36)));
        codeAddrIn = et("0x7f3a128c");
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, -1, 1f);
        p1.rightMargin = dp(4);
        r.addView(codeAddrIn, p1);
        r.addView(btn("\u8df3\u8f6c", 0xFF238636, v -> doCodeJump()), new LinearLayout.LayoutParams(0, -1, 0.4f));
        r.addView(btn("\u65ad\u70b9\u5904", 0xFF6E40C9, v -> doCodeToBp()), new LinearLayout.LayoutParams(0, -1, 0.66f));
        body.addView(r);

        codeRows = new LinearLayout(this);
        codeRows.setOrientation(LinearLayout.VERTICAL);
        jumpView = new JumpLineView(this);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.addView(jumpView, new LinearLayout.LayoutParams(dp(26), 0));
        inner.addView(codeRows, new LinearLayout.LayoutParams(0, -2, 1f));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF010409);
        sv.addView(inner);
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-1, 0, 1f);
        sp2.topMargin = dp(5);
        body.addView(sv, sp2);

        if (codeBase == 0) hintIn(codeRows, "\u8f93\u5165\u5730\u5740\u70b9\u300c\u8df3\u8f6c\u300d\uff0c\u6216\u70b9\u300c\u65ad\u70b9\u5904\u300d\u81ea\u52a8\u5b9a\u4f4d");
        else renderCode();
    }

    private void hintIn(LinearLayout parent, String s) {
        TextView t = tv(s, 0xFF8B949E, 11, false);
        t.setPadding(dp(8), dp(10), dp(8), dp(10));
        parent.addView(t);
    }

    private void doCodeJump() {
        long a = parseHex(codeAddrIn);
        if (a <= 0) { codeRows.removeAllViews(); hintIn(codeRows, "\u5730\u5740\u683c\u5f0f\u9519\uff0c\u5e94\u5982 0x7f3a128c"); return; }
        if (targetPid < 0) { codeRows.removeAllViews(); hintIn(codeRows, "\u672a\u9009\u8fdb\u7a0b"); return; }
        codeBase = a & ~3L;
        renderCode();
    }

    private void doCodeToBp() {
        if (bpAddr <= 0) { codeRows.removeAllViews(); hintIn(codeRows, "\u8fd8\u6ca1\u9009\u5730\u5740\uff08\u4ee3\u7801\u9875\u70b9\u4e00\u884c\uff0c\u6216\u65ad\u70b9\u9875\u8bbe\u8fc7\uff09"); return; }
        codeBase = bpAddr & ~3L;
        if (codeAddrIn != null) codeAddrIn.setText("0x" + Long.toHexString(codeBase));
        renderCode();
    }

    private void renderCode() {
        if (codeRows == null) return;
        codeRows.removeAllViews();
        if (jumpView != null) { jumpView.jumps.clear(); jumpView.invalidate(); }
        if (targetPid < 0) { hintIn(codeRows, "\u672a\u9009\u8fdb\u7a0b"); return; }
        final long base = codeBase;
        new Thread(() -> {
            List<String[]> list = Drv.disasm(FloatService.this, targetPid, base, codeCount);
            ui.post(() -> {
                codeRows.removeAllViews();
                codeData.clear();
                if (list == null || list.isEmpty()) { hintIn(codeRows, "\u53cd\u6c47\u7f16\u5931\u8d25\uff08\u9875\u672a\u843d / \u5730\u5740\u4e0d\u53ef\u6267\u884c\uff09"); return; }
                codeData.addAll(list);
                if (jumpView != null) jumpView.jumps.clear();
                for (int i = 0; i < codeData.size(); i++) {
                    codeRows.addView(makeCodeRow(i, codeData.get(i)[0], codeData.get(i)[1]));
                }
                for (int i = 0; i < codeData.size(); i++) analyzeJump(i, codeData.get(i)[1]);
                if (jumpView != null) {
                    jumpView.setLayoutParams(new LinearLayout.LayoutParams(dp(26), dp(ROW_H) * codeData.size()));
                    jumpView.invalidate();
                }
            });
        }).start();
    }

    private void analyzeJump(int row, String ins) {
        String t = ins.toLowerCase();
        boolean isBranch = t.startsWith("bl ") || t.startsWith("b ")
                || t.startsWith("b.") || t.startsWith("cbz")
                || t.startsWith("cbnz") || t.startsWith("tbz") || t.startsWith("tbnz");
        if (!isBranch) return;
        int idx = ins.lastIndexOf("0x");
        if (idx < 0) return;
        String hs = ins.substring(idx + 2).replaceAll("[^0-9a-fA-F].*$", "");
        long target;
        try { target = Long.parseLong(hs, 16); } catch (Exception e) { return; }
        for (int j = 0; j < codeData.size(); j++) {
            if (codeData.get(j)[0].equalsIgnoreCase(Long.toHexString(target))) {
                if (jumpView != null) jumpView.jumps.add(new int[]{row, j});
                return;
            }
        }
    }

    private View makeCodeRow(final int idx, String addrHex, String ins) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(ROW_H)));
        row.setBackgroundColor(idx == selRow ? 0x33FFC107 : 0x00000000);

        TextView ta = tv("0x" + addrHex, 0xFFD29922, 10, false);
        ta.setMinWidth(dp(98));
        ta.setPadding(dp(4), 0, 0, 0);
        row.addView(ta);

        String mnem = ins, rest = "";
        int sp = ins.indexOf(' ');
        if (sp > 0) { mnem = ins.substring(0, sp); rest = ins.substring(sp + 1); }
        TextView tm = tv(mnem, 0xFF58A6FF, 10, true);
        tm.setMinWidth(dp(54));
        row.addView(tm);
        TextView tr = tv(rest, 0xFFC9C9C9, 10, false);
        row.addView(tr);

        row.setOnClickListener(v -> {
            selRow = idx;
            bpAddr = parseHexHex(addrHex);
            for (int k = 0; k < codeRows.getChildCount(); k++) {
                codeRows.getChildAt(k).setBackgroundColor(k == selRow ? 0x33FFC107 : 0x00000000);
            }
            log("选中 0x" + addrHex);
        });
        return row;
    }

    private long parseHexHex(String h) {
        try { return Long.parseLong(h, 16); } catch (Exception e) { return 0; }
    }

    // ===== 页：内存 =====
    private void buildMem(LinearLayout body) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(36)));
        memAddrIn = et("0x7a3f001234");
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, -1, 1f);
        p1.rightMargin = dp(4);
        r.addView(memAddrIn, p1);
        r.addView(btn("\u8df3\u8f6c", 0xFF238636, v -> doMemJump()), new LinearLayout.LayoutParams(0, -1, 0.4f));
        r.addView(btn("\u81ea\u52a8\u9009\u5740", 0xFF6E40C9, v -> doMemFromPid()), new LinearLayout.LayoutParams(0, -1, 0.7f));
        body.addView(r);

        memList = new LinearLayout(this);
        memList.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF010409);
        sv.addView(memList);
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-1, 0, 1f);
        sp2.topMargin = dp(5);
        body.addView(sv, sp2);

        if (memBase == 0) hintIn(memList, "\u8f93\u5165\u5730\u5740\u70b9\u300c\u8df3\u8f6c\u300d\uff0c\u6216\u70b9\u300c\u81ea\u52a8\u9009\u5740\u300d\u3002\u70b9\u4e00\u884c = \u5c55\u5f00\u5b83\u6307\u5411\u7684\u5730\u5740\uff08\u6307\u9488\u94fe\uff09");
        else refreshMem();
    }

    private void doMemJump() {
        long a = parseHex(memAddrIn);
        if (a < 0) { hintIn(memList, "\u5730\u5740\u683c\u5f0f\u9519"); return; }
        if (targetPid < 0) { hintIn(memList, "\u5148\u9009\u8fdb\u7a0b"); return; }
        memBase = a & ~0xFL;
        expanded.clear();
        refreshMem();
    }

    private void doMemFromPid() {
        if (targetPid < 0) { hintIn(memList, "\u5148\u9009\u8fdb\u7a0b"); return; }
        new Thread(() -> {
            String maps = Drv.maps(targetPid);
            long best = 0;
            if (maps != null) {
                for (String line : maps.split("\n")) {
                    String[] p = line.trim().split("\\s+");
                    if (p.length < 2 || !p[1].startsWith("rw")) continue;
                    int d = p[0].indexOf('-');
                    if (d < 0) continue;
                    try { best = Long.parseLong(p[0].substring(0, d), 16); break; } catch (Exception e) {}
                }
            }
            final long a = best;
            ui.post(() -> {
                if (a <= 0) { hintIn(memList, "\u6ca1\u627e\u5230\u53ef\u8bfb\u533a\u57df"); return; }
                memBase = a & ~0xFL;
                if (memAddrIn != null) memAddrIn.setText("0x" + Long.toHexString(memBase));
                expanded.clear();
                refreshMem();
            });
        }).start();
    }

    private void refreshMem() {
        if (memList == null) return;
        memList.removeAllViews();
        if (targetPid < 0) { hintIn(memList, "\u672a\u9009\u8fdb\u7a0b"); return; }
        final long base = memBase;
        new Thread(() -> {
            String hex = Drv.read(targetPid, base, memRows * 16);
            Map<Long, String> childData = new HashMap<>();
            for (Long a : expanded.keySet()) {
                String ch = Drv.read(targetPid, a, 16);
                if (ch != null) childData.put(a, ch);
            }
            ui.post(() -> {
                memList.removeAllViews();
                if (hex == null) { hintIn(memList, "\u8bfb\u5931\u8d25\uff08\u9875\u672a\u843d\uff09"); return; }
                String[] bs = hex.trim().split("\\s+");
                int rows = bs.length / 16;
                for (int i = 0; i < rows; i++) {
                    long a = base + i * 16;
                    String[] s16 = new String[16];
                    for (int j = 0; j < 16; j++) {
                        int idx = i * 16 + j;
                        s16[j] = idx < bs.length ? bs[idx] : "00";
                    }
                    addMemRowEx(memList, a, s16, 0);
                    if (expanded.containsKey(a) && childData.containsKey(a)) {
                        String ch = childData.get(a);
                        long ptr = parsePtr(ch);
                        if (ptr > 0) {
                            String[] cbs = ch.trim().split("\\s+");
                            String[] cs16 = new String[16];
                            for (int j = 0; j < 16; j++) cs16[j] = j < cbs.length ? cbs[j] : "00";
                            addMemRowEx(memList, ptr, cs16, 1);
                        }
                    }
                }
            });
        }).start();
    }

    private long parsePtr(String hex) {
        if (hex == null) return -1;
        String[] bs = hex.trim().split("\\s+");
        if (bs.length < 8) return -1;
        long v = 0;
        for (int i = 7; i >= 0; i--) {
            try { v = (v << 8) | (Long.parseLong(bs[i], 16) & 0xFF); }
            catch (Exception e) { return -1; }
        }
        if (v < 0x10000L || v > 0x7FFFFFFFF000L) return -1;
        return v;
    }

    private void addMemRowEx(LinearLayout parent, long addr, String[] bs16, int depth) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(1), 0, dp(1));
        for (int d = 0; d < depth; d++) {
            View line = new View(this);
            line.setBackgroundColor(0xFF58A6FF);
            LinearLayout.LayoutParams lpl = new LinearLayout.LayoutParams(dp(2), LinearLayout.LayoutParams.MATCH_PARENT);
            lpl.leftMargin = dp(6); lpl.rightMargin = dp(6);
            row.addView(line, lpl);
        }
        TextView ta = tv(String.format("%08x", addr), 0xFF7EE787, 10, true);
        ta.setMinWidth(dp(76));
        row.addView(ta);
        StringBuilder hx = new StringBuilder(), asc = new StringBuilder();
        for (int j = 0; j < 16 && j < bs16.length; j++) {
            hx.append(bs16[j]).append(' ');
            try {
                int c = Integer.parseInt(bs16[j], 16);
                asc.append(c >= 32 && c < 127 ? (char) c : '.');
            } catch (Exception e) { asc.append('?'); }
        }
        TextView th = tv(hx.toString().trim(), 0xFFC9D1D9, 9, false);
        th.setPadding(dp(4), 0, dp(4), 0);
        row.addView(th);
        row.addView(tv(asc.toString(), 0xFF8B949E, 9, false));
        parent.addView(row);
        if (depth == 0) row.setOnClickListener(v -> toggleRow(addr));
    }

    private void toggleRow(long addr) {
        if (expanded.containsKey(addr)) expanded.remove(addr);
        else expanded.put(addr, true);
        refreshMem();
    }

    // ===== 页：断点 =====
    private void buildBp(LinearLayout body) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(36)));
        final EditText a = et("0x7f3a1298");
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, -1, 1f);
        p1.rightMargin = dp(4);
        r.addView(a, p1);
        r.addView(btn("\u8bbe\u5199\u65ad", 0xFF1F6FEB, v -> doBp(parseHex(a), "w")), new LinearLayout.LayoutParams(0, -1, 0.62f));
        r.addView(btn("\u8bbe\u8bfb\u65ad", 0xFF1F6FEB, v -> doBp(parseHex(a), "r")), new LinearLayout.LayoutParams(0, -1, 0.62f));
        body.addView(r);

        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, dp(36));
        lp2.topMargin = dp(4);
        r2.setLayoutParams(lp2);
        r2.addView(btn("\u53d6\u547d\u4e2d", 0xFF238636, v -> doBpGet()), new LinearLayout.LayoutParams(0, -1, 1f));
        r2.addView(btn("\u5378\u65ad\u70b9", 0xFF8B1C1C, v -> doBpClear()), new LinearLayout.LayoutParams(0, -1, 1f));
        r2.addView(btn("\u627e\u5f15\u7528", 0xFF6E40C9, v -> doRefByAddr(parseHex(a))), new LinearLayout.LayoutParams(0, -1, 1f));
        body.addView(r2);

        outBp = tv("\u65ad\u70b9\u9875\uff1a\u586b\u5730\u5740\u8bbe\u65ad\u70b9\uff0c\u6e38\u620f\u91cc\u89e6\u53d1\u540e\u70b9\u300c\u53d6\u547d\u4e2d\u300d\n\u300c\u627e\u5f15\u7528\u300d= \u8c01\u5728\u8bfb\u5199\u8fd9\u4e2a\u5730\u5740\uff08\u626b\u6a21\u5757\uff0c5~20\u79d2\uff09", 0xFF7EE787, 11, false);
        outBp.setTextIsSelectable(true);
        outBp.setPadding(dp(8), dp(6), dp(8), dp(6));
        outBp.setBackgroundColor(0xFF010409);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF010409);
        sv.addView(outBp);
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-1, 0, 1f);
        sp2.topMargin = dp(5);
        body.addView(sv, sp2);
    }

    // ===== 页：栈回溯 =====
    private void buildBt(LinearLayout body) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(36)));
        final EditText a = et("sp 0x7fe0cc0cb0");
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, -1, 1f);
        p1.rightMargin = dp(4);
        r.addView(a, p1);
        r.addView(btn("\u56de\u6eaf", 0xFF238636, v -> doBt(parseHex(a))), new LinearLayout.LayoutParams(0, -1, 0.5f));
        body.addView(r);

        outBt = tv("\u6808\u56de\u6eaf\u9875\uff1a\u628a\u65ad\u70b9\u547d\u4e2d\u91cc\u7684 sp \u503c\u586b\u8fdb\u6765\uff0c\u70b9\u300c\u56de\u6eaf\u300d", 0xFF7EE787, 11, false);
        outBt.setTextIsSelectable(true);
        outBt.setPadding(dp(8), dp(6), dp(8), dp(6));
        outBt.setBackgroundColor(0xFF010409);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF010409);
        sv.addView(outBt);
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-1, 0, 1f);
        sp2.topMargin = dp(5);
        body.addView(sv, sp2);
    }

    // ===== 页：日志 =====
    private void buildLog(LinearLayout body) {
        outLog = tv(logBuf.length() == 0 ? "\u65e5\u5fd7\u9875\uff1a\u6240\u6709\u64cd\u4f5c\u8bb0\u5f55" : logBuf.toString(), 0xFF8B949E, 10, false);
        outLog.setTextIsSelectable(true);
        outLog.setPadding(dp(8), dp(6), dp(8), dp(6));
        outLog.setBackgroundColor(0xFF010409);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF010409);
        sv.addView(outLog);
        body.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    private void log(String s) {
        logBuf.append(String.format("[%tT] %s\n", System.currentTimeMillis(), s));
        if (logBuf.length() > 20000) logBuf.delete(0, logBuf.length() - 20000);
        if (outLog != null) outLog.setText(logBuf.toString());
    }

    // ===== 底部工具栏 =====
    private void buildToolbar(LinearLayout root) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(38));
        bp.topMargin = dp(6);
        root.addView(bar, bp);
        bar.addView(btn("\u8bfb", 0xFF238636, v -> { if (bpAddr > 0) { memBase = bpAddr & ~0xFL; page = P_MEM; rebuild(); } else log("\u5148\u9009\u5730\u5740"); }), new LinearLayout.LayoutParams(0, -1, 1f));
        bar.addView(btn("\u5199", 0xFF8B1C1C, v -> { page = P_BP; rebuild(); log("\u5199\uff1a\u5230\u65ad\u70b9\u9875\u7528\u5de5\u5177\u5199\u5165"); }), new LinearLayout.LayoutParams(0, -1, 1f));
        bar.addView(btn("\u547d\u4e2d", 0xFF1F6FEB, v -> doBpGet()), new LinearLayout.LayoutParams(0, -1, 1f));
        bar.addView(btn("\u5f15\u7528", 0xFF6E40C9, v -> { if (bpAddr > 0) { page = P_BP; rebuild(); doRefByAddr(bpAddr); } else log("\u5148\u9009\u5730\u5740"); }), new LinearLayout.LayoutParams(0, -1, 1f));
        bar.addView(btn("\u56de\u6eaf", 0xFF21262D, v -> { page = P_BT; rebuild(); }), new LinearLayout.LayoutParams(0, -1, 1f));
    }

    // ===== 动作 =====
    // ===== 选进程 =====
    private void showProcPicker() {
        log("读取进程列表...");
        new Thread(() -> {
            String out = Drv.listApps();
            String[] lines = (out == null || out.trim().isEmpty())
                    ? new String[0] : out.trim().split("\n");
            final String[] display = new String[lines.length];
            final String[] pkgs = new String[lines.length];
            for (int i = 0; i < lines.length; i++) {
                String[] kv = lines[i].trim().split("\\|");
                pkgs[i] = kv[0];
                display[i] = kv[0] + (kv.length > 1 ? ("   pid=" + kv[1]) : "");
            }
            ui.post(() -> {
                AlertDialog.Builder b = new AlertDialog.Builder(this);
                b.setTitle("选进程（当前: " + curPkg + "）");
                if (display.length > 0) {
                    b.setItems(display, (d, which) -> findPkg(pkgs[which]));
                } else {
                    b.setMessage("没读到第三方应用，点「手动输入」填包名/PID");
                }
                b.setPositiveButton("手动输入", (d, w) -> showPkgInput());
                b.setNegativeButton("取消", null);
                AlertDialog dlg = b.create();
                if (dlg.getWindow() != null)
                    dlg.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
                try { dlg.show(); } catch (Exception e) { log("弹窗失败: " + e); }
            });
        }).start();
    }

    private void showPkgInput() {
        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle("输入包名 或 PID");
        final EditText e = new EditText(this);
        e.setText(curPkg);
        e.setSingleLine(true);
        b.setView(e);
        b.setPositiveButton("\u786e\u5b9a", (d, w) -> findPkg(e.getText().toString().trim()));
        b.setNegativeButton("\u53d6\u6d88", null);
        AlertDialog dlg = b.create();
        if (dlg.getWindow() != null)
            dlg.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        try { dlg.show(); } catch (Exception ex) { log("弹窗失败: " + ex); }
    }

    private void findPkg(final String q) {
        log("查找 " + q);
        new Thread(() -> {
            final int pid = Drv.pidOf(q);
            ui.post(() -> {
                if (pid > 0) {
                    targetPid = pid;
                    curPkg = q;
                    if (stat != null) stat.setText(q + " PID=" + pid);
                    log("已选: " + q + " PID=" + pid);
                } else {
                    log("未找到 " + q + "（应用没运行？或包名写错）");
                    if (stat != null) stat.setText("未找到 " + q);
                }
            });
        }).start();
    }

    private void refreshStatus() {
        new Thread(() -> {
            final String st = Drv.status();
            final int pid = Drv.pidOf(curPkg);
            ui.post(() -> {
                targetPid = pid;
                if (stat != null) {
                    if (pid > 0) stat.setText(curPkg + "  PID=" + pid);
                    else stat.setText(st + "  \u2190 \u70b9\u8fd9\u9009\u8fdb\u7a0b");
                }
            });
        }).start();
    }

    private long parseHex(EditText e) {
        if (e == null) return -1;
        String s = e.getText().toString().trim();
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
        if (s.isEmpty()) return -1;
        try { return Long.parseLong(s, 16); } catch (Exception ex) { return -1; }
    }

    private void doBp(final long a, final String type) {
        if (a <= 0) { log("\u5730\u5740\u65e0\u6548"); return; }
        if (targetPid < 0) { log("\u672a\u9009\u8fdb\u7a0b"); return; }
        new Thread(() -> {
            String r = Drv.bpSet(targetPid, a, type);
            ui.post(() -> { log(r); if (outBp != null) { outBp.setTextColor(0xFF3FB950); outBp.setText(r); } });
        }).start();
    }

    private void doBpGet() {
        if (targetPid < 0) { log("\u672a\u9009\u8fdb\u7a0b"); return; }
        new Thread(() -> {
            String r = Drv.bpGet(targetPid, 20);
            ui.post(() -> {
                log("\u53d6\u547d\u4e2d");
                if (outBp != null) { outBp.setTextColor(0xFF7EE787); outBp.setText(r == null || r.trim().isEmpty() ? "\u65e0\u547d\u4e2d" : r); }
            });
        }).start();
    }

    private void doBpClear() {
        new Thread(() -> {
            String r = Drv.bpClear();
            ui.post(() -> { log(r); if (outBp != null) outBp.setText(r); });
        }).start();
    }

    private void doBt(final long sp) {
        if (sp <= 0) { log("sp \u5730\u5740\u65e0\u6548"); return; }
        if (targetPid < 0) { log("\u672a\u9009\u8fdb\u7a0b"); return; }
        new Thread(() -> {
            String r = Drv.bt(targetPid, sp);
            ui.post(() -> {
                log("\u6808\u56de\u6eaf");
                if (outBt != null) { outBt.setTextColor(0xFF7EE787); outBt.setText(r == null ? "\u65e0\u7ed3\u679c" : r); }
            });
        }).start();
    }

    private void doRefByAddr(final long a) {
        if (a <= 0) { log("\u5730\u5740\u65e0\u6548"); return; }
        if (targetPid < 0) { log("\u672a\u9009\u8fdb\u7a0b"); return; }
        if (outBp != null) { outBp.setTextColor(0xFFD29922); outBp.setText("\u626b\u63cf\u4e2d\uff085~20 \u79d2\uff09..."); }
        new Thread(() -> {
            String r = Drv.ref(targetPid, a);
            ui.post(() -> {
                log("\u627e\u5f15\u7528 0x" + Long.toHexString(a));
                if (outBp != null) {
                    boolean hit = r != null && (r.contains("[STR]") || r.contains("[LDR]") || r.contains("[ADD]"));
                    outBp.setTextColor(hit ? 0xFF7EE787 : 0xFFD29922);
                    outBp.setText(r == null || r.trim().isEmpty() ? "\u65e0\u5f15\u7528" : r);
                }
            });
        }).start();
    }

    // ===== 重建 =====
    private void rebuild() {
        String sCode = codeAddrIn != null ? codeAddrIn.getText().toString() : "";
        String sMem = memAddrIn != null ? memAddrIn.getText().toString() : "";
        boolean wasBall = false;
        if (ball != null) { try { wasBall = ball.isAttachedToWindow(); } catch (Exception e) {} }
        if (panel != null && wm != null) { try { wm.removeView(panel); } catch (Exception e) {} }
        build();
        if (codeAddrIn != null && sCode != null) codeAddrIn.setText(sCode);
        if (memAddrIn != null && sMem != null) memAddrIn.setText(sMem);
        if (wasBall) toBall();
    }

    // ===== 小球 =====
    private void clampBall() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int maxX = dm.widthPixels - ballLp.width;
        int maxY = dm.heightPixels - ballLp.height - dp(90);
        if (ballLp.x < 0) ballLp.x = 0;
        if (ballLp.y < 0) ballLp.y = 0;
        if (ballLp.x > maxX) ballLp.x = maxX;
        if (ballLp.y > maxY) ballLp.y = maxY;
    }

    private void toBall() {
        if (panel != null) { try { wm.removeView(panel); } catch (Exception e) {} }
        if (ball == null) ball = makeBall();
        if (ballLp == null) ballLp = makeBallLp();
        try { wm.addView(ball, ballLp); } catch (Exception e) {}
    }

    private void toPanel() {
        if (ball != null) { try { wm.removeView(ball); } catch (Exception e) {} }
        if (panel != null) { try { wm.addView(panel, lp); } catch (Exception e) {} }
    }

    private WindowManager.LayoutParams makeBallLp() {
        int sz = dp(54);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                sz, sz,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = dp(16); p.y = dp(220);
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
                        dx = e.getRawX(); dy = e.getRawY(); sx = ballLp.x; sy = ballLp.y; moved = false; return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getRawX() - dx) > dp(8) || Math.abs(e.getRawY() - dy) > dp(8)) moved = true;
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
        t.setOnLongClickListener(v -> { stopSelf(); return true; });
        return t;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        INST = null;
        if (panel != null && wm != null) { try { wm.removeView(panel); } catch (Exception e) {} panel = null; }
        if (ball != null && wm != null) { try { wm.removeView(ball); } catch (Exception e) {} ball = null; }
    }
}
