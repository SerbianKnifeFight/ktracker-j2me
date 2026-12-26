package ktracker;

import javax.microedition.lcdui.Graphics;

import ktracker.lib.Act;
import ktracker.lib.BFont;
import ktracker.lib.Menu;
import ktracker.lib.UI;
import ktracker.lib.View;

final class SmpView extends View implements Act {
    private final int ins;
    private Smp s, old;
    private int cur, markA, markB, from, span;

    SmpView(int ins, Smp s) {
        this.ins = ins;
        this.s = s;
        span = Math.max(1, s.len);
        markB = s.len;
        mid = "Hear";
    }

    public void paint(Graphics g, int w, int h) {
        UI.back(g, w, h);
        int y = UI.title(g, s.name.length() == 0 ? "Sample" : s.name, w) + 4, wh = h - y - 62,
            cy = y + wh / 2;
        g.setColor(UI.BG2);
        g.fillRect(0, y, w, wh);
        int a = Math.min(markA, markB), b = Math.max(markA, markB);
        int xa = x(a, w), xb = x(b, w);
        g.setColor(0x263B52);
        g.fillRect(Math.max(0, xa), y, Math.max(1, Math.min(w, xb) - Math.max(0, xa)), wh);
        g.setColor(UI.LINE);
        g.drawLine(0, cy, w, cy);
        g.setColor(UI.accent);
        if (s.len > 0)
            for (int i = 0; i < w; i++) {
                int p = from + (int) ((long) span * i / w),
                    q = Math.max(p + 1, from + (int) ((long) span * (i + 1) / w)), lo = 32767, hi = -32768;
                if (p >= s.len) break;
                int st = Math.max(1, (q - p) / 24);
                for (int k = p; k < q && k < s.len; k += st) {
                    int v = s.get(k);
                    if (v < lo) lo = v;
                    if (v > hi) hi = v;
                }
                g.drawLine(i, cy - hi * (wh / 2 - 1) / 32768, i, cy - lo * (wh / 2 - 1) / 32768);
            }
        if (s.loop != 0) {
            g.setColor(0x7FD08A);
            g.drawLine(x(s.loopStart, w), y, x(s.loopStart, w), y + wh);
            g.drawLine(x(s.loopEnd, w), y, x(s.loopEnd, w), y + wh);
        }
        g.setColor(UI.FG);
        g.drawLine(x(cur, w), y, x(cur, w), y + wh);
        y += wh + 4;
        BFont f = BFont.SMALL;
        f.draw(g, s.len + " frames  " + (s.d16 != null ? 16 : 8) + " bit  " + s.c5() + " Hz", 6, y, UI.FG);
        f.draw(g, "cursor " + cur + "  sel " + a + "-" + b, 6, y + 11, UI.DIM);
        f.draw(g,
                "loop "
                        + (s.loop == 0 ? "off"
                                       : (s.loop == 1 ? "fwd " : "pong ") + s.loopStart + "-" + s.loopEnd),
                6, y + 22, 0x7FD08A);
        BFont.TINY.draw(g, "2/8 zoom  1/3 marks  4/6 fine  7/9 loop  0 all  5 hear", 6, y + 36, UI.DIM);
    }

    private int x(int p, int w) { return (int) ((long) (p - from) * w / Math.max(1, span)); }

    private void view() {
        if (span > s.len) span = Math.max(1, s.len);
        if (cur < from) from = Math.max(0, cur - span / 4);
        if (cur > from + span) from = cur - span * 3 / 4;
        from = Math.max(0, Math.min(from, s.len - span));
    }

    public void key(int k, boolean rep) {
        int st = Math.max(1, span / 40);
        switch (k) {
            case UI.K_LEFT: cur = Math.max(0, cur - st); break;
            case UI.K_RIGHT: cur = Math.min(s.len, cur + st); break;
            case '4': cur = Math.max(0, cur - 1); break;
            case '6': cur = Math.min(s.len, cur + 1); break;
            case '2':
            case UI.K_UP: {
                int n = Math.max(32, span / 2);
                from = Math.max(0, cur - n / 2);
                span = n;
                break;
            }
            case '8':
            case UI.K_DOWN: {
                int n = Math.min(s.len, span * 2);
                from = Math.max(0, cur - n / 2);
                span = Math.max(1, n);
                break;
            }
            case '1': markA = cur; break;
            case '3': markB = cur; break;
            case '7':
                s.loopStart = zero(cur);
                if (s.loop == 0) s.loop = 1;
                if (s.loopEnd <= s.loopStart) s.loopEnd = s.len;
                s.fix();
                break;
            case '9':
                s.loopEnd = zero(cur);
                if (s.loop == 0) s.loop = 1;
                s.fix();
                break;
            case '0':
                markA = 0;
                markB = s.len;
                from = 0;
                span = Math.max(1, s.len);
                break;
            case '5':
            case UI.K_FIRE:
                if (!rep) KTracker.jam(KTracker.octave * 12 + 1, ins);
                break;
        }
        view();
        KTracker.changed = true;
    }

    private int zero(int p) {
        // nearest zero crossing
        for (int d = 0; d < 400; d++)
            for (int q = -1; q <= 1; q += 2) {
                int i = p + d * q;
                if (i > 0 && i < s.len && s.get(i - 1) < 0 && s.get(i) >= 0) return i;
            }
        return p;
    }

    public Menu menu() {
        return new Menu("Sample", this)
                .add("Normalise", 1)
                .add("Fade in", 2)
                .add("Fade out", 3)
                .add("Louder x1.5", 4)
                .add("Reverse", 5)
                .add("Keep selection only", 6)
                .add("Delete selection", 7)
                .add("Silence", 8)
                .add("Loop selection", 9)
                .add("Smooth the loop", 10)
                .add("Half rate (saves memory)", 11)
                .add("Convert to 8 bit", 12)
                .add("Instrument settings", 13)
                .add("Undo", 14);
    }

    public void act(int id, Object o) {
        if (id == 13) {
            UI.push(new InsProps(ins));
            return;
        }
        KTracker.stop();
        if (id == 14) {
            if (old != null) {
                put(old);
                old = null;
            } else UI.toast("Nothing to undo");
            return;
        }
        try {
            old = s.copy();
        } catch (OutOfMemoryError e) {
            old = null;
            System.gc();
        }
        int a = Math.max(0, Math.min(markA, markB)), b = Math.min(s.len, Math.max(markA, markB)), n = b - a,
            pk = 1;
        switch (id) {
            case 1:
                for (int i = a; i < b; i++) pk = Math.max(pk, Math.abs(s.get(i)));
                for (int i = a; i < b; i++) s.set(i, (int) ((long) s.get(i) * 32700 / pk));
                break;
            case 2:
                for (int i = a; i < b; i++) s.set(i, (int) ((long) s.get(i) * (i - a) / n));
                break;
            case 3:
                for (int i = a; i < b; i++) s.set(i, (int) ((long) s.get(i) * (b - i) / n));
                break;
            case 4:
                for (int i = a; i < b; i++) s.set(i, s.get(i) * 3 / 2);
                break;
            case 5:
                for (int i = a, k = b - 1; i < k; i++, k--) {
                    int t = s.get(i);
                    s.set(i, s.get(k));
                    s.set(k, t);
                }
                break;
            case 6: splice(a, n, 0, 0); break;
            case 7: splice(0, a, b, s.len - b); break;
            case 8:
                for (int i = a; i < b; i++) s.set(i, 0);
                break;
            case 9:
                s.loop = 1;
                s.loopStart = zero(a);
                s.loopEnd = b == s.len ? b : zero(b);
                break;
            case 10: {
                // crossfade what comes before the loop into its end
                int l = Math.min(Math.min(s.loopStart, (s.loopEnd - s.loopStart) / 2), 2048);
                if (s.loop != 1 || l < 8) {
                    UI.toast("Needs a loop with sound before it");
                    break;
                }
                for (int i = 0; i < l; i++) {
                    int p = s.loopEnd - l + i;
                    s.set(p, (int) (((long) s.get(p) * (l - i) + (long) s.get(s.loopStart - l + i) * i) / l));
                }
                break;
            }
            case 11: {
                Smp q = s.copy();
                q.alloc(s.len / 2, s.d16 != null);
                for (int i = 0; i < q.len; i++) q.set(i, s.get(i * 2) + s.get(i * 2 + 1) >> 1);
                q.rel -= 12;
                q.loopStart /= 2;
                q.loopEnd /= 2;
                put(q);
                return;
            }
            case 12: s.to8(); break;
        }
        s.fix();
        KTracker.changed = true;
        dirty();
    }

    private void splice(int a, int n, int b, int m) {
        if (n + m < 1) return;
        Smp q = s.copy();
        q.alloc(n + m, s.d16 != null);
        for (int i = 0; i < n; i++) q.set(i, s.get(a + i));
        for (int i = 0; i < m; i++) q.set(n + i, s.get(b + i));
        if (n > 0 && m == 0) {
            q.loopStart -= a;
            q.loopEnd -= a;
        }
        if (q.loopStart < 0 || q.loopEnd > q.len) q.loop = 0;
        put(q);
    }

    private void put(Smp q) {
        int i = KTracker.mod.smp.indexOf(s);
        if (i > 0) KTracker.mod.smp.setElementAt(q, i);
        s = q;
        q.fix();
        cur = Math.min(cur, q.len);
        markA = 0;
        markB = q.len;
        from = 0;
        span = Math.max(1, q.len);
        dirty();
    }
}
