package com.rtdbg;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.util.Arrays;

/**
 * 驱动封装：调用 xxtool 现有命令行工具
 * 走 su -c，不需要 JNI，不需要自己开 /dev 节点
 */
public class Drv {

    private static String sNode;

    /** 找驱动节点 */
    public static String node() {
        if (sNode != null && new File(sNode).exists()) return sNode;
        File dev = new File("/dev");
        String[] names = dev.list();
        if (names == null) return null;
        Arrays.sort(names);
        for (String n : names) {
            if (n.startsWith("qos") && n.length() == 9) {
                sNode = "/dev/" + n;
                return sNode;
            }
        }
        return null;
    }

    public static String status() {
        String n = node();
        return n == null ? "驱动未加载" : n;
    }

    public static boolean ready() { return node() != null; }

    /** 执行 su 命令，返回输出 */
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

    /** 读内存，返回 hex 字符串 */
    public static String read(int pid, long addr, int len) {
        String n = node();
        if (n == null) return null;
        String out = sh("/data/adb/xxtool/工具/rtread " + n + " " + pid
                + " " + Long.toHexString(addr) + " " + len);
        // 解析 "hex: 44 33 22 11 ..."
        int i = out.indexOf("hex:");
        if (i < 0) return null;
        String s = out.substring(i + 4).trim();
        int nl = s.indexOf('\n');
        if (nl > 0) s = s.substring(0, nl);
        return s.trim();
    }

    /** 写内存，data 是 hex 字符串 */
    public static String write(int pid, long addr, String hex) {
        String n = node();
        if (n == null) return "[err] 驱动未加载";
        return sh("/data/adb/xxtool/工具/rtwrite " + n + " " + pid
                + " " + Long.toHexString(addr) + " " + hex);
    }

    /** 设断点 type: r/w/rw */
    public static String bpSet(int pid, long addr, String type) {
        String n = node();
        if (n == null) return "[err] 驱动未加载";
        String len = "4";
        return sh("/data/adb/xxtool/工具/rtbp set " + pid
                + " 0x" + Long.toHexString(addr) + " " + len + " " + type);
    }

    /** 取断点命中 */
    public static String bpGet(int pid, int max) {
        return sh("/data/adb/xxtool/工具/rtbp get " + pid + " " + max);
    }

    /** 卸断点 */
    public static String bpClear() {
        return sh("/data/adb/xxtool/工具/rtbp clear");
    }

    /** 找进程 pid */
    public static int pidOf(String pkg) {
        String out = sh("pidof " + pkg);
        out = out.trim();
        if (out.isEmpty()) return -1;
        try { return Integer.parseInt(out.split("\\s+")[0]); }
        catch (Exception e) { return -1; }
    }

    /** 列内存映射 */
    public static String maps(int pid) {
        return sh("cat /proc/" + pid + "/maps | head -40");
    }

    /** 列模块基址 */
    public static String mods(int pid) {
        return sh("cat /proc/" + pid + "/maps | grep r-xp | grep '\\.so$' "
                + "| awk '{split($1,a,\"-\"); printf \"%-14s %s\\n\", a[1], $6}' | sort -u -k2 | head -30");
    }
}
