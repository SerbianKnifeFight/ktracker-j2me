package ktracker;

import javax.microedition.lcdui.Graphics;

import ktracker.lib.Act;
import ktracker.lib.BFont;
import ktracker.lib.Menu;
import ktracker.lib.Str;
import ktracker.lib.UI;
import ktracker.lib.View;

final class OrderView extends View implements Act {
    int sel;

    public int delay() { return KTracker.playing() ? 150 : 0; }

    public void tick() { dirty(); }

    public void paint(Graphics g, int w, int h) {
        UI.back(g, w, h);
        int y0 = UI.title(g, "Order list", w), cw = 29, chh = 18;
        Module m = KTracker.mod;
        int e = KTracker.now(), now = e < 0 || !KTracker.playing() ? -1 : KTracker.play.evP[e] >> 16,
            vis = (h - y0 - 14) / chh, top = Math.max(0, sel / 8 - vis + 1);
        for (int i = top * 8; i < m.nOrders && i / 8 - top < vis; i++) {
            int x = 4 + i % 8 * cw, y = y0 + 4 + (i / 8 - top) * chh;
            g.setColor(i == sel ? UI.accent : i == now ? 0x3A5A3A : UI.BG2);
            g.fillRect(x, y, cw - 2, chh - 2);
            BFont.SMALL.draw(g, Str.pad(m.orders[i], 2), x + 7, y + 5, i == sel ? 0 : UI.FG);
        }
        BFont.TINY.draw(g, "2/8 pattern +/-  1 insert  3 delete  5 play  fire edit", 6, h - 9, UI.DIM);
    }

    public Menu menu() {
        return new Menu("Orders", this)
                .add("Insert copy", 1)
                .add("Delete", 2)
                .add("New pattern here", 3)
                .add("Clone pattern", 4)
                .add("Play from here", 5);
    }

    public void act(int id, Object o) {
        Module m = KTracker.mod;
        KTracker.changed = true;
        if (id == 1 || id == 3 || id == 4) {
            if (m.nOrders >= 256) return;
            for (int i = m.nOrders; i > sel; i--) m.orders[i] = m.orders[i - 1];
            m.nOrders++;
            sel++;
            if (id != 1) {
                int src = m.orders[sel], n = m.pat.length;
                for (int i = 0; i < m.pat.length; i++)
                    if (m.pat[i] == null) {
                        n = i;
                        break;
                    }
                if (n > 255) return;
                byte[] d = m.edit(n);
                if (m.rows[n] != m.rows(src)) {
                    m.resize(n, m.rows(src));
                    d = m.pat[n];
                }
                if (id == 4 && m.pattern(src) != null) System.arraycopy(m.pat[src], 0, d, 0, d.length);
                m.orders[sel] = n;
            }
        } else if (id == 2 && m.nOrders > 1) {
            for (int i = sel; i < m.nOrders - 1; i++) m.orders[i] = m.orders[i + 1];
            m.nOrders--;
            sel = Math.min(sel, m.nOrders - 1);
        } else if (id == 5) KTracker.start(sel, 0, -1);
        dirty();
    }

    public void key(int k, boolean rep) {
        Module m = KTracker.mod;
        int n = m.nOrders;
        if (k == UI.K_LEFT) sel = (sel + n - 1) % n;
        else if (k == UI.K_RIGHT) sel = (sel + 1) % n;
        else if (k == UI.K_UP) sel = Math.max(0, sel - 8);
        else if (k == UI.K_DOWN) sel = Math.min(n - 1, sel + 8);
        else if (k == '2') {
            m.orders[sel] = Math.min(255, m.orders[sel] + 1);
            KTracker.changed = true;
        } else if (k == '8') {
            m.orders[sel] = Math.max(0, m.orders[sel] - 1);
            KTracker.changed = true;
        } else if (k == '1') act(1, null);
        else if (k == '3' || k == UI.K_CLEAR) act(2, null);
        else if (k == '5') act(5, null);
        else if (k == UI.K_FIRE) {
            PatView.jump = sel;
            UI.home();
            UI.push(new PatView());
        }
    }
}
