package com.rtdbg;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStreamReader;

/**
 * \u9a71\u52a8\u5c01\u88c5\uff1a\u8c03\u7528 xxtool \u73b0\u6709\u547d\u4ee4\u884c\u5de5\u5177
 * \u8d70 su -c\uff0c\u4e0d\u9700\u8981 JNI\uff0c\u4e0d\u9700\u8981\u81ea\u5df1\u5f00 /dev \u8282\u70b9
 *
 * \u6ce8\u610f\uff1a\u666e\u901a app \u8fdb\u7a0b\u8bfb\u4e0d\u5230 /dev \u76ee\u5f55\uff08SELinux\uff09\uff0c
 * \u6240\u4ee5\u8282\u70b9\u63a2\u6d4b\u5fc5\u987b\u8d70 su\u3002
 */
public class Drv {

    private static final String TOOL = "/data/adb/xxtool/工具";
    private static String sNode = null;
    private static long sCheckedAt = 0;

    /** \u6267\u884c su \u547d\u4ee4\uff0c\u8fd4\u56de\u8f93\u51fa */
    private static String sh(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec("su");
            DataOutputStream os = new DataOutputStream(p.getOutputStream());
            os.writeBytes(cmd + "\nexit\n");
            os.flush();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            p.waitFor();
            return sb.toString();
        } catch (Exception e) {
            return "[err] " + e.getMessage();
        }
    }

    /** \u63a2\u6d4b\u9a71\u52a8\u8282\u70b9\uff08\u8d70 su\uff0c\u7f13\u5b58 3 \u79d2\uff09 */
    public static String node() {
        long now = System.currentTimeMillis();
        if (sNode != null && sNode.length() > 0 && now - sCheckedAt < 3000) return sNode;
        sCheckedAt = now;

        String out = sh("ls /dev/qos* 2>/dev/null | head -1");
        out = out == null ? "" : out.trim();
        if (out.startsWith("/dev/qos")) {
            sNode = out;
            return sNode;
        }
        sNode = null;
        return null;
    }

    /** \u9a71\u52a8\u72b6\u6001\u63cf\u8ff0 */
    public static String status() {
        String n = node();
        if (n != null) return n;
        // \u533a\u5206\u201c\u6ca1\u6388\u6743\u201d\u548c\u201c\u771f\u6ca1\u52a0\u8f7d\u201d
        String chk = sh("id -u 2>/dev/null");
        if (chk == null || !chk.trim().equals("0")) return "\u672a\u6388\u4e88 root";
        return "\u9a71\u52a8\u672a\u52a0\u8f7d";
    }

    public static boolean ready() { return node() != null; }

    /** \u8bfb\u5185\u5b58\uff0c\u8fd4\u56de hex \u5b57\u7b26\u4e32 */
    public static String read(int pid, long addr, int len) {
        String n = node();
        if (n == null) return null;
        String out = sh(TOOL + "/rtread " + n + " " + pid + " "
                + Long.toHexString(addr) + " " + len);
        int i = out.indexOf("hex:");
        if (i < 0) return null;
        String s = out.substring(i + 4).trim();
        int nl = s.indexOf('\n');
        if (nl > 0) s = s.substring(0, nl);
        return s.trim();
    }

    /** \u5199\u5185\u5b58\uff0cdata \u662f hex \u5b57\u7b26\u4e32 */
    public static String write(int pid, long addr, String hex) {
        String n = node();
        if (n == null) return "[err] \u9a71\u52a8\u672a\u52a0\u8f7d";
        return sh(TOOL + "/rtwrite " + n + " " + pid + " "
                + Long.toHexString(addr) + " " + hex);
    }

    /** \u8bbe\u65ad\u70b9 type: r/w/rw */
    public static String bpSet(int pid, long addr, String type) {
        String n = node();
        if (n == null) return "[err] \u9a71\u52a8\u672a\u52a0\u8f7d";
        return sh(TOOL + "/rtbp set " + pid + " 0x"
                + Long.toHexString(addr) + " 4 " + type);
    }

    /** \u53d6\u65ad\u70b9\u547d\u4e2d */
    public static String bpGet(int pid, int max) {
        return sh(TOOL + "/rtbp get " + pid + " " + max);
    }

    /** \u5378\u65ad\u70b9 */
    public static String bpClear() {
        return sh(TOOL + "/rtbp clear");
    }

    /** \u627e\u8fdb\u7a0b pid */
    public static int pidOf(String pkg) {
        if (pkg == null) return -1;
        String q = pkg.trim();
        if (q.isEmpty()) return -1;
        // \u7eaf\u6570\u5b57\u5f53 PID\u7528
        if (q.matches("\\d+")) {
            try { return Integer.parseInt(q); } catch (Exception e) { return -1; }
        }
        String out = sh("pidof " + q);
        out = out == null ? "" : out.trim();
        if (out.isEmpty()) return -1;
        try { return Integer.parseInt(out.split("\\s+")[0]); }
        catch (Exception e) { return -1; }
    }

    /** \u5217\u5185\u5b58\u6620\u5c04 */
    public static String maps(int pid) {
        return sh("cat /proc/" + pid + "/maps | head -40");
    }

    /** \u627e\u5f15\u7528 */
    public static String ref(int pid, long addr) {
        String n = sh("/data/adb/xxtool/rtref2 " + pid + " "
                + Long.toHexString(addr));
        return n;
    }

    /** 栈回溯（传 sp 地址） */
    public static String bt(int pid, long sp) {
        return sh("/data/adb/xxtool/rtbt " + pid + " " + Long.toHexString(sp));
    }

    /**
     * 反汇编：读内存 → 写临时二进制 → llvm-objdump → 解析
     * 返回 List，每项 {绝对地址hex, 指令文本}
     */
    public static java.util.List<String[]> disasm(android.content.Context ctx,
                                                  int pid, long addr, int count) {
        String hex = read(pid, addr, count * 4);
        if (hex == null) return null;
        String[] bs = hex.trim().split("\\s+");
        byte[] buf = new byte[bs.length];
        for (int i = 0; i < bs.length; i++) {
            try { buf[i] = (byte) Integer.parseInt(bs[i], 16); }
            catch (Exception e) { buf[i] = 0; }
        }
        java.io.File dir = ctx.getCacheDir();
        java.io.File f = new java.io.File(dir, "dis.bin");
        try {
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            fos.write(buf);
            fos.close();
        } catch (Exception e) { return null; }

        String out = sh("export PATH=/data/data/com.termux/files/usr/bin:$PATH; "
                + "export LD_LIBRARY_PATH=/data/data/com.termux/files/usr/lib; "
                + "llvm-objdump -D -b binary -m aarch64 " + f.getAbsolutePath());

        java.util.List<String[]> list = new java.util.ArrayList<>();
        java.util.regex.Pattern p =
                java.util.regex.Pattern.compile("^\\s*([0-9a-f]+):\\s+[0-9a-f]+\\s+(.+)$");
        for (String line : out.split("\n")) {
            java.util.regex.Matcher m = p.matcher(line);
            if (!m.find()) continue;
            long off;
            try { off = Long.parseLong(m.group(1), 16); }
            catch (Exception e) { continue; }
            String txt = m.group(2).replaceAll("\\s+", " ").trim();
            list.add(new String[]{ Long.toHexString(addr + off), txt });
        }
        return list;
    }


    /** 列出正在运行的第三方应用：返回 "包名|pid" 每行一个 */
    public static String listApps() {
        String cmd = "pm list packages -3 2>/dev/null | sed 's/^package://' > /tmp/.rtdbg_wl.txt; "
                + "ps -A -o pid,user,args 2>/dev/null | "
                + "awk 'NR==FNR{wl[$1]=1;next} $2 ~ /^u0_a/ {n=$3; sub(/:.*/,\"\",n); "
                + "if ((n in wl) && !(n in seen)) {seen[n]=1; printf \"%s|%s\\n\", n, $1}}' "
                + "/tmp/.rtdbg_wl.txt -";
        return sh(cmd);
    }
}
