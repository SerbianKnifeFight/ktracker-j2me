package ktracker.lib;

import java.util.Vector;

public final class Str {
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private Str() {}

    public static String hex(int v, int digits) {
        char[] c = new char[digits];
        for (int i = digits - 1; i >= 0; i--) {
            c[i] = HEX[v & 15];
            v >>>= 4;
        }
        return new String(c);
    }

    public static char hexc(int v) { return HEX[v & 15]; }

    public static String pad(int v, int digits) {
        String s = String.valueOf(v);
        while (s.length() < digits) s = "0" + s;
        return s;
    }

    public static String time(int sec) {
        if (sec < 0) sec = 0;
        int h = sec / 3600, m = sec / 60 % 60;
        return (h > 0 ? h + ":" + pad(m, 2) : String.valueOf(m)) + ":" + pad(sec % 60, 2);
    }

    public static String size(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return (b >> 10) + " KB";
        return (b >> 20) + "." + ((b >> 10 & 1023) * 10 >> 10) + " MB";
    }

    public static String ext(String p) {
        int i = p.lastIndexOf('.'), s = p.lastIndexOf('/');
        return i > s && i >= 0 ? p.substring(i + 1).toLowerCase() : "";
    }

    public static String name(String p) {
        int e = p.endsWith("/") ? p.length() - 1 : p.length();
        return p.substring(p.lastIndexOf('/', e - 1) + 1, e);
    }

    public static String dir(String p) {
        int e = p.endsWith("/") ? p.length() - 1 : p.length();
        return p.substring(0, p.lastIndexOf('/', e - 1) + 1);
    }

    public static String stem(String p) {
        int i = p.lastIndexOf('.'), s = p.lastIndexOf('/');
        return i > s ? p.substring(0, i) : p;
    }

    public static Vector split(String s, char sep) {
        Vector v = new Vector();
        int a = 0, i;
        while ((i = s.indexOf(sep, a)) >= 0) {
            v.addElement(s.substring(a, i));
            a = i + 1;
        }
        v.addElement(s.substring(a));
        return v;
    }

    public static String ascii(byte[] b, int off, int len) {
        StringBuffer sb = new StringBuffer(len);
        for (int i = 0; i < len && off + i < b.length; i++) {
            int c = b[off + i] & 255;
            if (c == 0) break;
            sb.append(c < 32 ? ' ' : (char) c);
        }
        String s = sb.toString();
        int e = s.length();
        while (e > 0 && s.charAt(e - 1) == ' ') e--;
        return s.substring(0, e);
    }

    public static void put(byte[] d, int off, String s, int len) {
        for (int i = 0; i < len; i++) d[off + i] = i < s.length() ? (byte) s.charAt(i) : 0;
    }

    public static int num(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }
}
