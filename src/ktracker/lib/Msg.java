package ktracker.lib;

import java.util.Vector;

import javax.microedition.lcdui.Graphics;

public final class Msg extends View {
    private final String title;
    private final Vector lines;
    private final Act act;
    private final int id;
    private int top, vis = 1;

    Msg(String title, String text, Act a, int id) {
        this.title = title;
        lines = UI.wrap(text, UI.font, UI.W - 32);
        act = a;
        this.id = id;
        popup = true;
        left = a != null ? "Yes" : null;
        right = a != null ? "No" : "OK";
    }

    public void paint(Graphics g, int w, int h) {
        int rh = UI.font.getHeight() + 1, n = lines.size();
        vis = Math.max(1, Math.min(n, (h - rh - 20) / rh));
        if (top > n - vis) top = n - vis;
        int mh = vis * rh + rh + 14, y = (h - mh) / 2;
        UI.panel(g, 6, y, w - 12, mh);
        g.setFont(UI.bold);
        g.setColor(UI.accent);
        g.drawString(UI.fit(title, UI.bold, w - 24), 14, y + 4, 20);
        g.setFont(UI.font);
        g.setColor(UI.FG);
        for (int i = 0; i < vis; i++)
            g.drawString((String) lines.elementAt(top + i), 14, y + rh + 7 + i * rh, 20);
        if (vis < n) UI.scroll(g, w - 10, y + rh + 4, mh - rh - 8, top, vis, n);
    }

    public void key(int k, boolean rep) {
        if (k == UI.K_UP && top > 0) top--;
        else if (k == UI.K_DOWN && top + vis < lines.size()) top++;
        else if (k == UI.K_FIRE) {
            if (act != null) softLeft();
            else UI.pop();
        }
        dirty();
    }

    public void softLeft() {
        if (act != null) {
            UI.pop();
            act.act(id, Boolean.TRUE);
        }
    }
}
