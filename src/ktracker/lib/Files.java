package ktracker.lib;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Vector;

import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;

public final class Files {
    private static Disk disk;

    private Files() {}

    private static synchronized Disk disk() {
        if (disk != null) return disk;
        try {
            Class.forName("javax.microedition.io.file.FileConnection");
            Disk d = (Disk) Class.forName("ktracker.lib.CardDisk").newInstance();
            Vector v = d.roots();
            if (v.size() > 0) {
                roots = v;
                return disk = d;
            }
        } catch (Throwable e) {}
        return disk = new AppDisk();
    }

    public static boolean card() { return !(disk() instanceof AppDisk); }

    static InputStream in(String path) throws IOException { return disk().in(path); }

    static OutputStream out(String path) throws IOException { return disk().out(path); }

    public static String escape(String p) {
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            if (c <= ' ' || c == '%' || c == '#' || c == '?' || c > 126) sb.append('%').append(Str.hex(c, 2));
            else sb.append(c);
        }
        return sb.toString();
    }

    private static Vector roots;

    public static Vector roots() {
        disk();
        return roots != null ? roots : (roots = disk.roots());
    }

    public static Vector list(String dir, String exts) throws IOException {
        Vector d = new Vector(), f = new Vector(), all = disk().names(dir);
        for (int i = 0; i < all.size(); i++) {
            String s = (String) all.elementAt(i);
            if (s.endsWith("/")) insert(d, s);
            else if (exts == null || exts.indexOf("|" + Str.ext(s) + "|") >= 0) insert(f, s);
        }
        for (int i = 0; i < f.size(); i++) d.addElement(f.elementAt(i));
        return d;
    }

    private static void insert(Vector v, String s) {
        String l = s.toLowerCase();
        int a = 0, b = v.size();
        while (a < b) {
            int m = (a + b) >> 1;
            if (((String) v.elementAt(m)).toLowerCase().compareTo(l) < 0) a = m + 1;
            else b = m;
        }
        v.insertElementAt(s, a);
    }

    public static boolean exists(String path) {
        try {
            return disk().exists(path);
        } catch (Exception e) {
            return false;
        }
    }

    public static long size(String path) {
        try {
            return disk().size(path);
        } catch (Exception e) {
            return -1;
        }
    }

    public static void delete(String path) {
        try {
            disk().delete(path);
        } catch (Exception e) {}
    }

    public static void rename(String path, String name) throws IOException { disk().rename(path, name); }

    public static void mkdir(String path) {
        try {
            disk().mkdir(path.endsWith("/") ? path : path + "/");
        } catch (Exception e) {}
    }

    public static int download(String url, String path, Task t) throws IOException {
        if (url.indexOf("://") < 0) url = "http://" + url;
        for (int hop = 0; hop < 5; hop++) {
            HttpConnection c = (HttpConnection) Connector.open(url);
            InputStream in = null;
            OutputStream o = null;
            boolean done = false;
            try {
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) {
                    url = c.getHeaderField("Location");
                    if (url == null) throw new IOException("Bad redirect");
                    continue;
                }
                if (code != 200) throw new IOException("The server answered " + code);
                long len = c.getLength();
                in = c.openInputStream();
                o = out(path);
                byte[] b = new byte[2048];
                int n = 0, k;
                while ((k = in.read(b)) > 0) {
                    o.write(b, 0, k);
                    n += k;
                    if (t.cancel) return 0;
                    t.note = Str.size(n);
                    if (len > 0) {
                        t.max = (int) len;
                        t.pos = n;
                    }
                    UI.dirty();
                }
                done = true;
                return n;
            } finally {
                try {
                    if (in != null) in.close();
                } catch (Exception e) {}
                try {
                    if (o != null) o.close();
                } finally {
                    c.close();
                }
                if (o != null && !done) delete(path);
            }
        }
        throw new IOException("Too many redirects");
    }

    public static String home() {
        if (!card()) return AppDisk.ROOT;
        String h = Store.get("home", null);
        if (h != null && exists(h)) return h;
        Vector v = new Vector(), r = roots();
        // Sony Ericsson only lets Java write in "other"
        String card = prop("fileconn.dir.memorycard");
        if (card != null) {
            v.addElement(card + "other/");
            v.addElement(card);
        }
        for (int i = r.size() - 1; i >= 0; i--) v.addElement(r.elementAt(i) + "other/");
        for (int i = r.size() - 1; i >= 0; i--) v.addElement(r.elementAt(i));
        String[] p = {"fileconn.dir.music", "fileconn.dir.photos", "fileconn.dir.private"};
        for (int i = 0; i < p.length; i++)
            if (prop(p[i]) != null) v.addElement(prop(p[i]));
        for (int i = 0; i < v.size(); i++) {
            if (!exists((String) v.elementAt(i))) continue;
            h = v.elementAt(i) + "KTracker/";
            mkdir(h);
            if (exists(h)) {
                Store.put("home", h);
                return h;
            }
        }
        return r.size() > 0 ? (String) r.elementAt(0) : "file:///";
    }

    private static String prop(String k) {
        try {
            String s = System.getProperty(k);
            return s == null || s.endsWith("/") ? s : s + "/";
        } catch (Exception e) {
            return null;
        }
    }

    public static String fresh(String base, String ext) {
        String p = base + "." + ext;
        for (int i = 2; exists(p); i++) p = base + i + "." + ext;
        return p;
    }
}
