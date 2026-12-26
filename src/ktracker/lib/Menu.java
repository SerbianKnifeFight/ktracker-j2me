package ktracker.lib;

import java.util.Vector;

import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

public final class Menu extends View {
    private final String title;
    private final Act act;
    private final Vector text = new Vector();
    private int[] ids = new int[16];
    private byte[] st = new byte[16];
    private int sel, top, x0, y0, x1, rowH = 1;

    public Menu(String title, Act a) {
        this.title = title;
        act = a;
        popup = true;
        left = "Select";
        right = "Back";
    }

    public Menu add(String s, int id) { return add(s, id, 0); }

    public Menu check(String s, int id, boolean on) { return add(s, id, on ? 2 : 1); }

    private Menu add(String s, int id, int state) {
        int n = text.size();
        if (n == ids.length) {
            int[] a = new int[n * 2];
            System.arraycopy(ids, 0, a, 0, n);
            ids = a;
            byte[] b = new byte[n * 2];
            System.arraycopy(st, 0, b, 0, n);
            st = b;
        }
        text.addElement(s);
        ids[n] = id;
        st[n] = (byte) state;
        return this;
    }

    public void paint(Graphics g, int w, int h) {
        Font f = UI.font;
        int rh = f.getHeight() + (UI.touch ? 13 : 3), pad = (rh - f.getHeight()) / 2, n = text.size(),
            vis = Math.min(n, (h - rh - 10) / rh);
        if (sel < top) top = sel;
        if (sel >= top + vis) top = sel - vis + 1;
        int mw = UI.bold.stringWidth(title) + 16;
        for (int i = 0; i < n; i++) mw = Math.max(mw, f.stringWidth((String) text.elementAt(i)) + 40);
        mw = Math.min(mw, w - 8);
        int mh = rh * (vis + 1) + 4, x = 4, y = h - mh - 2;
        x0 = x;
        x1 = x + mw;
        y0 = y + rh + 1;
        rowH = rh;
        UI.panel(g, x, y, mw, mh);
        g.setFont(UI.bold);
        g.setColor(UI.accent);
        g.drawString(title, x + 6, y + 1 + pad, 20);
        g.setFont(f);
        for (int i = 0; i < vis; i++) {
            int k = i + top, yy = y + rh * (i + 1) + 1;
            if (k == sel) {
                g.setColor(UI.accent);
                g.fillRect(x + 2, yy, mw - 4, rh);
            }
            g.setColor(k == sel ? 0 : UI.FG);
            if (k < 9)
                BFont.TINY.draw(
                        g, String.valueOf(k + 1), x + 6, yy + rh / 2 - 2, k == sel ? 0x202020 : UI.DIM);
            if (st[k] != 0) {
                g.drawRect(x + mw - 14, yy + rh / 2 - 4, 7, 7);
                if (st[k] == 2) g.fillRect(x + mw - 12, yy + rh / 2 - 2, 4, 4);
            }
            g.drawString(UI.fit((String) text.elementAt(k), f, mw - 32), x + 14, yy + pad, 20);
        }
        if (vis < n) UI.scroll(g, x + mw - 3, y + rh, mh - rh - 3, top, vis, n);
    }

    private void go(int i) {
        if (i < 0 || i >= text.size()) return;
        UI.pop();
        act.act(ids[i], text.elementAt(i));
    }

    public void key(int k, boolean rep) {
        int n = text.size();
        if (n == 0) return;
        if (k == UI.K_UP) sel = (sel + n - 1) % n;
        else if (k == UI.K_DOWN) sel = (sel + 1) % n;
        else if (k == UI.K_FIRE || k == UI.K_RIGHT) go(sel);
        else if (k == UI.K_LEFT) UI.pop();
        else if (k >= '1' && k <= '9') go(k - '1');
        dirty();
    }

    public void softLeft() { go(sel); }

    public boolean tap(int x, int y) {
        int i = top + (y - y0) / rowH;
        if (x < x0 || x > x1 || y < y0 - rowH) UI.pop();
        else if (y >= y0) go(i);
        dirty();
        return true;
    }
}
