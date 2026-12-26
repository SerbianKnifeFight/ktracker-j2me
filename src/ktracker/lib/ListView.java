package ktracker.lib;

import java.util.Vector;

import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

public class ListView extends View {
    public String title;
    public Vector items = new Vector();
    public int sel;
    protected int top, vis = 8;
    private int y0, rh = 1;
    protected Act act;
    protected int id;

    public ListView(String title, Act a, int id) {
        this.title = title;
        act = a;
        this.id = id;
        left = null;
        mid = "Select";
    }

    protected String value(int i) { return null; }

    protected String label(int i) { return items.elementAt(i).toString(); }

    protected int color(int i) { return UI.FG; }

    public void paint(Graphics g, int w, int h) {
        UI.back(g, w, h);
        int n = items.size();
        Font f = UI.font;
        int y0 = this.y0 = UI.title(g, title, w), rh = this.rh = f.getHeight() + (UI.touch ? 14 : 4),
            pad = (rh - f.getHeight()) / 2;
        vis = Math.max(1, (h - y0) / rh);
        if (n > 0 && sel >= n) sel = n - 1;
        if (sel < top) top = sel;
        if (sel >= top + vis) top = sel - vis + 1;
        g.setFont(f);
        if (n == 0) {
            g.setColor(UI.DIM);
            g.drawString("Empty", w / 2, y0 + 20, 17);
        }
        for (int i = 0; i < vis && i + top < n; i++) {
            int k = i + top, y = y0 + i * rh;
            boolean s = k == sel;
            if (s) {
                g.setColor(UI.accent);
                g.fillRect(0, y, w - 5, rh);
            }
            String v = value(k);
            int vw = 0;
            if (v != null) {
                v = UI.fit(v, f, w / 2);
                vw = f.stringWidth(v) + 6;
                g.setColor(s ? 0x202020 : UI.DIM);
                g.drawString(v, w - 9, y + pad, 24);
            }
            g.setColor(s ? 0 : color(k));
            g.drawString(UI.fit(label(k), f, w - 14 - vw), 6, y + pad, 20);
        }
        if (n > vis) UI.scroll(g, w - 3, y0, h - y0, top, vis, n);
    }

    public void key(int k, boolean rep) {
        int n = items.size();
        if (n == 0) return;
        if (k == UI.K_UP) sel = (sel + n - 1) % n;
        else if (k == UI.K_DOWN) sel = (sel + 1) % n;
        else if (k == '2' || k == UI.K_VUP) sel = Math.max(0, sel - vis);
        else if (k == '8' || k == UI.K_VDN) sel = Math.min(n - 1, sel + vis);
        else if ((k == UI.K_FIRE || k == '5') && !rep) choose();
        dirty();
    }

    public boolean tap(int x, int y) {
        int i = top + (y - y0) / rh;
        if (y < y0 || i >= items.size()) return true;
        boolean again = i == sel;
        sel = i;
        if (again || mid != null && value(i) == null) key(UI.K_FIRE, false);
        else if (x > UI.W * 2 / 3) key(UI.K_RIGHT, false);
        dirty();
        return true;
    }

    protected void choose() {
        if (act != null) act.act(id, new Integer(sel));
    }
}
