package ktracker.lib;

import java.util.Vector;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import javax.microedition.midlet.MIDlet;

public final class UI extends Canvas implements Runnable, CommandListener {
    public static final int K_UP = -1, K_DOWN = -2, K_LEFT = -3, K_RIGHT = -4, K_FIRE = -5, K_SL = -6,
                            K_SR = -7, K_CLEAR = -8, K_BACK = -11, K_VUP = -36, K_VDN = -37;
    public static final int BG = 0x12161D, BG2 = 0x1B212B, LINE = 0x343D4B, FG = 0xE8ECF2, DIM = 0x8592A6;

    public static UI me;
    public static MIDlet app;
    public static int W = 240, H = 320, BAR = 18;
    public static int accent = 0xF2A33A;
    public static Font font, bold;
    private static final Vector stack = new Vector();
    private static Display disp;
    private static volatile boolean dirty = true, running;
    private static String toast;
    private static long toastEnd;
    public static boolean touch;
    private static boolean pad;
    private static final int[] PAD = {K_CLEAR, '1', '2', '3', K_VUP, K_LEFT, '4', '5', '6', K_RIGHT, K_UP,
            '7', '8', '9', K_DOWN, K_FIRE, '*', '0', '#', K_VDN};
    private static final String[] PADT = {"C", "1", "2", "3", "Vol+", "<", "4", "5", "6", ">", "Up", "7", "8",
            "9", "Dn", "OK", "*", "0", "#", "Vol-"};
    private int px, py, sx, sy, padKey;
    private boolean moved;

    private TextBox tb;
    private Act tbAct;
    private int tbId;

    private UI() {}

    public static void start(MIDlet m, int accentColor, View first) {
        app = m;
        if (me != null) {
            disp.setCurrent(me);
            return;
        }
        accent = accentColor;
        font = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_SMALL);
        bold = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_SMALL);
        me = new UI();
        me.setFullScreenMode(true);
        try {
            touch = me.hasPointerEvents() && !hasPad();
        } catch (Exception e) {}
        W = me.getWidth();
        H = me.getHeight();
        BAR = Math.max(touch ? 26 : 16, font.getHeight() + 2);
        disp = Display.getDisplay(m);
        disp.setCurrent(me);
        push(first);
        running = true;
        new Thread(me).start();
    }

    public static View top() {
        synchronized (stack) { return stack.size() == 0 ? null : (View) stack.lastElement(); }
    }

    public static void push(View v) {
        stack.addElement(v);
        v.shown();
        dirty();
    }

    public static void pop() {
        if (stack.size() == 0) return;
        View v = top();
        remove(v);
    }

    public static void remove(View v) {
        if (!stack.removeElement(v)) return;
        v.closed();
        View t = top();
        if (t == null) quit();
        else t.shown();
        dirty();
    }

    public static void home() {
        while (stack.size() > 1) pop();
    }

    public static void quit() {
        running = false;
        app.notifyDestroyed();
    }

    public static void minimize() { disp.setCurrent(null); }

    public static void later(Runnable r) { disp.callSerially(r); }

    public static void dirty() { dirty = true; }

    private static volatile boolean live, part;

    public static void live() { live = true; }

    public static void alert(String title, String text) { push(new Msg(title, text, null, 0)); }

    public static void error(Throwable e) {
        String m = e.getMessage();
        if (e instanceof OutOfMemoryError) m = "Out of memory";
        else if (e instanceof SecurityException)
            m = "No permission. Allow file access for KTracker in the phone's settings.";
        else if (e instanceof Error || e instanceof RuntimeException) m = e.toString();
        if (m == null || m.length() == 0) m = e.getClass().getName();
        alert("Problem", m);
    }

    private static int crashes;

    static void crash(Throwable e) {
        if (e instanceof OutOfMemoryError) System.gc();
        e.printStackTrace();
        if (e instanceof OutOfMemoryError || crashes++ < 5) error(e);
    }

    public static void ask(String title, String text, Act a, int id) { push(new Msg(title, text, a, id)); }

    public static void toast(String s) {
        toast = s;
        toastEnd = System.currentTimeMillis() + 1600;
        dirty();
    }

    public static void input(String title, String init, int max, Act a, int id) {
        input(title, init, max, TextField.ANY, a, id);
    }

    public static void input(String title, String init, int max, int constraints, Act a, int id) {
        if (init != null && init.length() > max) init = init.substring(0, max);
        // the phone's own text box, so T9 works
        me.tb = new TextBox(title, init, max, constraints);
        me.tb.addCommand(new Command("OK", Command.OK, 1));
        me.tb.addCommand(new Command("Cancel", Command.BACK, 2));
        me.tb.setCommandListener(me);
        me.tbAct = a;
        me.tbId = id;
        disp.setCurrent(me.tb);
    }

    public void commandAction(Command c, Displayable d) {
        if (d != tb) return;
        String s = tb.getString();
        disp.setCurrent(this);
        setFullScreenMode(true);
        dirty();
        if (c.getCommandType() == Command.OK) tbAct.act(tbId, s);
    }

    public static void back(Graphics g, int w, int h) {
        g.setColor(BG);
        g.fillRect(0, 0, w, h);
    }

    public static int title(Graphics g, String s, int w) {
        g.setColor(BG2);
        g.fillRect(0, 0, w, BAR + 2);
        g.setColor(accent);
        g.fillRect(0, BAR + 1, w, 1);
        g.setFont(bold);
        g.setColor(FG);
        g.drawString(fit(s, bold, w - 12), 6, (BAR + 1 - bold.getHeight()) / 2, 20);
        return BAR + 3;
    }

    public static void panel(Graphics g, int x, int y, int w, int h) {
        g.setColor(0);
        g.fillRect(x + 3, y + 3, w, h);
        g.setColor(BG2);
        g.fillRect(x, y, w, h);
        g.setColor(LINE);
        g.drawRect(x, y, w - 1, h - 1);
        g.setColor(accent);
        g.fillRect(x, y, w, 2);
    }

    public static void scroll(Graphics g, int x, int y, int h, int top, int vis, int n) {
        if (n <= 0) return;
        g.setColor(LINE);
        g.fillRect(x, y, 2, h);
        g.setColor(accent);
        g.fillRect(x, y + h * top / n, 2, Math.max(4, h * vis / n));
    }

    public static String fit(String s, Font f, int w) {
        if (f.stringWidth(s) <= w) return s;
        int n = s.length();
        while (n > 1 && f.substringWidth(s, 0, n) > w - f.charWidth('.') * 2) n--;
        return s.substring(0, n) + "..";
    }

    public static Vector wrap(String s, Font f, int w) {
        Vector out = new Vector();
        Vector paras = Str.split(s, '\n');
        for (int p = 0; p < paras.size(); p++) {
            String t = (String) paras.elementAt(p);
            while (f.stringWidth(t) > w) {
                int n = t.length();
                while (n > 1 && f.substringWidth(t, 0, n) > w) n--;
                int sp = t.lastIndexOf(' ', n);
                if (sp > 0) n = sp;
                out.addElement(t.substring(0, n));
                t = t.substring(n).trim();
            }
            out.addElement(t);
        }
        return out;
    }

    protected void sizeChanged(int w, int h) {
        W = w;
        H = h;
        dirty();
    }

    protected void showNotify() {
        setFullScreenMode(true);
        dirty();
    }

    protected void paint(Graphics g) {
        try {
            draw(g);
            bad = 0;
        } catch (Throwable e) {
            if (bad++ == 1) crash(e);
            dirty();
        }
    }

    private int bad;

    private void draw(Graphics g) {
        View[] all;
        synchronized (stack) {
            all = new View[stack.size()];
            stack.copyInto(all);
        }
        int n = all.length;
        if (n == 0) return;
        boolean p = part;
        part = false;
        if (p && toast == null && !pad && g.getClipHeight() < H) {
            View v = all[n - 1];
            int y = v.liveTop();
            g.setClip(0, y, W, H - BAR - y);
            v.live(g, W, H - BAR);
            return;
        }
        int base = n - 1;
        while (base > 0 && all[base].popup) base--;
        int bh = H - BAR;
        for (int i = base; i < n; i++) {
            g.setClip(0, 0, W, bh);
            all[i].paint(g, W, bh);
        }
        g.setClip(0, 0, W, H);
        if (toast != null) {
            int tw = Math.min(W - 10, bold.stringWidth(toast) + 16), th = bold.getHeight() + 8;
            panel(g, (W - tw) / 2, bh - th - 8, tw, th);
            g.setFont(bold);
            g.setColor(FG);
            g.drawString(fit(toast, bold, tw - 10), W / 2, bh - th - 3, 17);
        }
        if (pad) keys(g, bh);
        View v = all[n - 1];
        g.setColor(BG2);
        g.fillRect(0, bh, W, BAR);
        g.setColor(LINE);
        g.drawLine(0, bh, W, bh);
        g.setFont(font);
        g.setColor(FG);
        int ty = bh + 1 + (BAR - font.getHeight()) / 2;
        if (v.left != null) g.drawString(v.left, 4, ty, 20);
        if (v.right != null) g.drawString(v.right, W - 4, ty, 24);
        if (touch) {
            int x = W / 2 + (v.mid == null ? -7 : bold.stringWidth(v.mid) / 2 + 10);
            g.setColor(pad ? accent : DIM);
            if (v.right == null || x + 18 < W - font.stringWidth(v.right))
                for (int i = 0; i < 9; i++) g.fillRect(x + i % 3 * 5, bh + BAR / 2 - 5 + i / 3 * 4, 4, 3);
        }
        if (v.mid != null) {
            g.setColor(accent);
            g.setFont(bold);
            g.drawString(v.mid, W / 2, ty, 17);
        }
    }

    private static boolean hasPad() {
        String p = System.getProperty("com.sonyericsson.java.platform");
        return p != null && (p.startsWith("JP") || p.startsWith("jp"));
    }

    protected void keyPressed(int code) { press(Keys.of(this, code), false); }

    protected void keyRepeated(int code) { press(Keys.of(this, code), true); }

    protected void keyReleased(int code) {
        View v = top();
        if (v != null) v.keyUp(Keys.of(this, code));
    }

    private int padH() { return Math.min(H * 2 / 5, 4 * 44); }

    private void keys(Graphics g, int bh) {
        int h = padH(), y0 = bh - h, cw = W / 5, ch = h / 4;
        g.setColor(BG2);
        g.fillRect(0, y0, W, h);
        g.setFont(bold);
        for (int i = 0; i < 20; i++) {
            int x = i % 5 * cw, y = y0 + i / 5 * ch;
            boolean d = PAD[i] == padKey;
            g.setColor(d ? accent : BG);
            g.fillRect(x + 1, y + 1, cw - 2, ch - 2);
            g.setColor(d ? 0 : i % 5 == 0 || i % 5 == 4 ? accent : FG);
            g.drawString(PADT[i], x + cw / 2, y + (ch - bold.getHeight()) / 2, 17);
        }
    }

    protected void pointerPressed(int x, int y) {
        if (!touch) {
            touch = true;
            dirty();
        }
        sx = px = x;
        sy = py = y;
        moved = false;
        int bh = H - BAR;
        if (pad && y < bh && y >= bh - padH()) {
            padKey = PAD[Math.min(3, (y - bh + padH()) * 4 / padH()) * 5 + Math.min(4, x * 5 / W)];
            press(padKey, false);
        }
    }

    protected void pointerDragged(int x, int y) {
        if (padKey != 0) return;
        int s = Math.max(14, W / 14);
        while (Math.abs(x - px) >= s || Math.abs(y - py) >= s) {
            moved = true;
            int dx = x - px, dy = y - py;
            if (Math.abs(dx) > Math.abs(dy)) {
                press(dx > 0 ? K_RIGHT : K_LEFT, false);
                px += dx > 0 ? s : -s;
            } else {
                press(dy > 0 ? K_UP : K_DOWN, false);
                py += dy > 0 ? s : -s;
            }
        }
    }

    protected void pointerReleased(int x, int y) {
        View v = top();
        if (padKey != 0) {
            if (v != null) v.keyUp(padKey);
            padKey = 0;
            dirty();
            return;
        }
        if (moved || v == null) return;
        int bh = H - BAR;
        if (y >= bh - (sy >= bh ? 12 : 0)) {
            if (x < W / 3) press(K_SL, false);
            else if (x > W * 2 / 3) press(K_SR, false);
            else if (v.mid == null || x > W / 2 + bold.stringWidth(v.mid) / 2 + 4) {
                pad = !pad;
                dirty();
            } else press(K_FIRE, false);
        } else if (!v.tap(x, y)) press(K_FIRE, false);
    }

    private void press(int k, boolean rep) {
        View v = top();
        if (v == null) return;
        try {
            if (k == K_SL) {
                if (!rep) v.softLeft();
            } else if (k == K_SR || k == K_BACK) {
                if (!rep) v.softRight();
            } else v.key(k, rep);
        } catch (Throwable e) {
            crash(e);
        }
        dirty();
    }

    public void run() {
        long next = 0;
        while (running) {
            View v = top();
            int d = v == null ? 0 : v.delay();
            long now = System.currentTimeMillis();
            if (d > 0 && now >= next) {
                next = now + d;
                try {
                    v.tick();
                } catch (Throwable e) {
                    crash(e);
                }
            }
            if (toast != null && now > toastEnd) {
                toast = null;
                dirty = true;
            }
            if (dirty) {
                dirty = live = part = false;
                repaint();
                serviceRepaints();
            } else if (live) {
                live = false;
                View t = top();
                int y = t == null ? 0 : t.liveTop();
                part = true;
                repaint(0, y, W, Math.max(1, H - BAR - y));
                serviceRepaints();
            }
            now = System.currentTimeMillis();
            long s = d > 0 ? Math.min(40, next - now) : 40;
            try {
                Thread.sleep(s < 2 ? 2 : s);
            } catch (InterruptedException e) {}
        }
    }
}
