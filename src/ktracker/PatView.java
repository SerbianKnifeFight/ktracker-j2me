package ktracker;

import java.util.Vector;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.TextField;

import ktracker.lib.Act;
import ktracker.lib.BFont;
import ktracker.lib.ListView;
import ktracker.lib.Menu;
import ktracker.lib.Store;
import ktracker.lib.Str;
import ktracker.lib.UI;
import ktracker.lib.View;

final class PatView extends View implements Act {
    private static final String[] N = {
            "C-", "C#", "D-", "D#", "E-", "F-", "F#", "G-", "G#", "A-", "A#", "B-"};
    static final String[] FX = {"0 Arpeggio xy", "1 Slide up", "2 Slide down", "3 Slide to note", "4 Vibrato",
            "5 Slide to note + vol", "6 Vibrato + vol", "7 Tremolo", "8 Panning", "9 Sample offset",
            "A Volume slide", "B Jump to order", "C Set volume", "D Pattern break", "E Extended",
            "F Speed / tempo", "G Global volume", "H Global vol slide", "K Key off", "L Envelope pos",
            "P Pan slide", "R Retrig + vol", "T Tremor", "X Extra fine slide"};
    private static final int[] FXN = {
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 20, 21, 25, 27, 29, 33};
    private static final String HELP =
            "Note column: 1 C, 2 C#, 3 D, 4 D#, 5 E, 6 F, 7 F#, 8 G, 9 G#, * A, 0 A#, # B. "
            + "Hold a key for one octave higher.\n\n"
            + "Other columns: digits type hex, hold 1 to 6 for A to F.\n\n"
            + "C clears the cell. Volume keys change the octave. Fire plays or stops, on the effect column it lists the effects.\n\n"
            + "The rest is in the menu: blocks, undo, pattern length.";
    static int jump = -1;

    // ring buffer of drawn rows, scrolling only draws the new ones
    private static Image ring;
    private static Graphics rg;
    private static long[] tag;
    private static int version;

    private int ord, pat, row, ch, col, first, skip = 1;
    private int markA = -1, markCh;
    private byte[] clip;
    private int clipRows, clipCh;
    private boolean follow = true, record = true;
    private final Vector undo = new Vector();

    PatView() {
        right = "Back";
        mid = "Play";
        if (jump >= 0) ord = jump;
        jump = -1;
        pat = KTracker.mod.orders[ord];
        skip = Store.get("skip", 1);
        version++;
    }

    static String noteName(int n) {
        if (n == 0) return "...";
        if (n == Module.OFF) return "===";
        if (n == Module.CUT) return "^^^";
        if (n > 120) return "~~~";
        return N[(n - 1) % 12] + (char) ('0' + (n - 1) / 12);
    }

    static char fxChar(int f) {
        return f < 10 ? (char) ('0' + f) : f < 36 ? (char) ('A' + f - 10) : (char) f;
    }

    static void grid(Graphics g, int pat, int row, int first, int y0, int w, int h, int curCh, int curCol,
            boolean dim) {
        BFont f = Store.get("tiny", UI.W < 200 ? 1 : 0) != 0 ? BFont.TINY : BFont.SMALL;
        Module m = KTracker.mod;
        int rh = f.ch, cw = f.cw * 10 + 8, x0 = f.cw * 2 + 5, n = Math.min((w - x0) / cw, m.channels),
            vis = (h - y0 - 8) / rh;
        first = Math.max(0, Math.min(first, m.channels - n));
        if (ring == null || ring.getHeight() != vis * rh || tag.length != vis) {
            ring = Image.createImage(w, vis * rh);
            rg = ring.getGraphics();
            tag = new long[vis];
            version++;
        }
        for (int c = 0; c < n; c++) {
            boolean mu = (KTracker.mute >> c + first & 1) != 0;
            BFont.TINY.draw(g, "CH " + (c + first + 1) + (mu ? " MUTE" : ""), x0 + c * cw + 2, y0 + 1,
                    mu                           ? 0xFF7060
                            : c + first == curCh ? UI.accent
                                                 : UI.DIM);
        }
        y0 += 8;
        byte[] d = m.pattern(pat);
        int rows = m.rows(pat), top = row - vis / 2;
        for (int i = 0; i < vis; i++) {
            int r = top + i, slot = ((r % vis) + vis) % vis;
            long t = (long) version << 40 | (long) (r + 4096) << 24 | first << 18 | (pat & 0xffff)
                    | (dim ? 1L << 62 : 0) | (f == BFont.TINY ? 1L << 61 : 0);
            if (tag[slot] == t) continue;
            tag[slot] = t;
            int y = slot * rh;
            rg.setColor(r < 0 || r >= rows ? UI.BG : r % 16 == 0 ? 0x2B3442 : r % 4 == 0 ? 0x1E2530 : UI.BG);
            rg.fillRect(0, y, w, rh);
            if (r < 0 || r >= rows) continue;
            f.draw(rg, Str.pad(r % 100, 2), 2, y, r % 4 == 0 ? UI.FG : UI.DIM);
            for (int c = 0; c < n; c++) {
                int o = (r * m.channels + c + first) * 5, x = x0 + c * cw;
                int no = 0, in = 0, vo = 0, fx = 0, pr = 0;
                if (d != null && o + 4 < d.length) {
                    no = d[o] & 255;
                    in = d[o + 1] & 255;
                    vo = d[o + 2] & 255;
                    fx = d[o + 3] & 255;
                    pr = d[o + 4] & 255;
                }
                f.draw(rg, noteName(no), x, y, no == 0 ? 0x4A5566 : UI.FG);
                x += f.cw * 3 + 2;
                f.draw(rg, in == 0 ? ".." : Str.hex(in, 2), x, y, in == 0 ? 0x4A5566 : UI.accent);
                x += f.cw * 2 + 2;
                f.draw(rg,
                        vo == 0                        ? ".."
                                : vo >= 16 && vo <= 80 ? Str.hex(vo - 16, 2)
                                                       : ""
                                        + "??????-+DUSVPLRM".charAt(vo >> 4) + Str.hexc(vo),
                        x, y, vo == 0 ? 0x4A5566 : 0x7FD08A);
                x += f.cw * 2 + 2;
                f.draw(rg, fx == 0 && pr == 0 ? "..." : fxChar(fx) + Str.hex(pr, 2), x, y,
                        fx == 0 && pr == 0 ? 0x4A5566 : 0x7FB4F0);
            }
        }
        int s0 = ((top % vis) + vis) % vis, a = vis - s0;
        g.drawRegion(ring, 0, s0 * rh, w, a * rh, 0, 0, y0, 20);
        if (s0 > 0) g.drawRegion(ring, 0, 0, w, s0 * rh, 0, 0, y0 + a * rh, 20);
        int cy = y0 + vis / 2 * rh;
        g.setColor(dim ? UI.LINE : UI.accent);
        g.drawLine(0, cy - 1, w, cy - 1);
        g.drawLine(0, cy + rh - 1, w, cy + rh - 1);
        if (curCh >= first && curCh < first + n) {
            int[] off = {0, 3, 4, 5, 6, 7, 8, 9}, gap = {0, 2, 2, 4, 4, 6, 6, 6};
            int x = x0 + (curCh - first) * cw + off[curCol] * f.cw + gap[curCol];
            g.drawRect(x - 1, cy - 1, curCol == 0 ? f.cw * 3 : f.cw, rh);
        }
        g.setColor(UI.LINE);
        for (int c = 1; c <= n; c++) g.drawLine(x0 + c * cw - 2, y0 - 8, x0 + c * cw - 2, y0 + vis * rh);
    }

    public int delay() { return KTracker.playing() ? 60 : 0; }

    public void tick() {
        boolean p = KTracker.playing();
        mid = p ? "Stop" : "Play";
        if (p && follow) {
            int e = KTracker.now();
            if (e >= 0) {
                int v = KTracker.play.evP[e], r = v & 65535;
                if (!KTracker.play.patternOnly && ord != v >> 16) {
                    ord = v >> 16;
                    pat = KTracker.mod.orders[ord];
                }
                if (r != row) {
                    row = r;
                    dirty();
                }
            }
        }
    }

    public void paint(Graphics g, int w, int h) {
        UI.back(g, w, h);
        Module m = KTracker.mod;
        g.setColor(UI.BG2);
        g.fillRect(0, 0, w, 22);
        BFont f = BFont.SMALL;
        f.fit(g,
                "Ord " + Str.pad(ord, 2) + " Pat " + Str.pad(pat, 2) + " Oct " + KTracker.octave + " Skip "
                        + skip + (record ? " EDIT" : " JAM"),
                4, 2, w - 6, UI.FG);
        Ins n = m.ins(KTracker.curIns);
        f.fit(g, Str.hex(KTracker.curIns, 2) + " " + (n == null ? "(no instrument)" : n.name), 4, 12, w - 40,
                UI.accent);
        BFont.TINY.draw(g, String.valueOf(m.rows(pat)) + " rows", w - 34, 13, UI.DIM);
        BFont bf = Store.get("tiny", UI.W < 200 ? 1 : 0) != 0 ? BFont.TINY : f;
        int vis = Math.min(m.channels, (w - bf.cw * 2 - 5) / (bf.cw * 10 + 8));
        if (ch < first) first = ch;
        if (ch >= first + vis) first = ch - vis + 1;
        grid(g, pat, row, first, 24, w, h - 9, ch, col, false);
        String hint = markA >= 0
                ? "Block " + Math.min(markA, row) + "-" + Math.max(markA, row) + ": menu to copy"
                : hint();
        BFont.TINY.draw(g, hint, w > 200 ? 4 : 1, h - 7, UI.DIM);
    }

    private String hint() {
        Module m = KTracker.mod;
        if (col == 0)
            return UI.W < 200 ? "1-9 * 0 # notes, hold = up, C del"
                              : "1-9 * 0 # = C to B, hold = octave up, C = clear";
        if (col < 3) return "Instrument (hex). Hold 1-6 for A-F";
        if (col < 5) return "Volume 00-40. Menu has slides and vibrato";
        byte[] d = m.pattern(pat);
        int fx = d == null ? 0 : d[(row * m.channels + ch) * 5 + 3];
        for (int i = 0; i < FXN.length; i++)
            if (FXN[i] == fx) return "Effect " + FX[i] + ". Fire: list";
        return "Effect. Fire: list";
    }

    public Menu menu() {
        return new Menu("Pattern", this)
                .add(record ? "Jam without writing" : "Write notes", 1)
                .add("Play song from here", 2)
                .add("Play this pattern", 3)
                .add("Octave, skip...", 4)
                .add(markA < 0 ? "Mark block" : "Unmark", 5)
                .add("Block...", 6)
                .add("Pattern...", 7)
                .add("Key off", 8)
                .add("Instruments", 9)
                .add("Order list", 10)
                .add("Undo", 11)
                .check("Follow playback", 12, follow)
                .check("Tiny font (4 channels)", 13, Store.get("tiny", UI.W < 200 ? 1 : 0) != 0)
                .add("Help", 14);
    }

    private void backup() {
        byte[] d = KTracker.mod.edit(pat), c = new byte[d.length];
        System.arraycopy(d, 0, c, 0, d.length);
        undo.addElement(new Object[] {new Integer(pat), c, new Integer(KTracker.mod.rows(pat))});
        if (undo.size() > 12) undo.removeElementAt(0);
        KTracker.changed = true;
        version++;
    }

    private void go(int o) {
        Module m = KTracker.mod;
        ord = Math.max(0, Math.min(m.nOrders - 1, o));
        pat = m.orders[ord];
        row = Math.min(row, m.rows(pat) - 1);
        dirty();
    }

    public void act(int id, Object arg) {
        Module m = KTracker.mod;
        int nc = m.channels;
        int r0 = markA < 0 ? 0 : Math.min(markA, row),
            r1 = markA < 0 ? m.rows(pat) - 1 : Math.max(markA, row),
            c0 = markA < 0 ? ch : Math.min(markCh, ch), c1 = markA < 0 ? ch : Math.max(markCh, ch);
        switch (id) {
            case 1: record = !record; break;
            case 2: KTracker.start(ord, row, -1); break;
            case 3: KTracker.start(ord, row, pat); break;
            case 4:
                UI.push(new Menu("Entry", this)
                                .add("Octave up", 40)
                                .add("Octave down", 41)
                                .add("Skip rows +", 42)
                                .add("Skip rows -", 43)
                                .add("Next position", 44)
                                .add("Previous position", 45));
                break;
            case 40: KTracker.octave = Math.min(8, KTracker.octave + 1); break;
            case 41: KTracker.octave = Math.max(0, KTracker.octave - 1); break;
            case 42:
                skip = Math.min(16, skip + 1);
                Store.put("skip", skip);
                break;
            case 43:
                skip = Math.max(0, skip - 1);
                Store.put("skip", skip);
                break;
            case 44: go(ord + 1); break;
            case 45: go(ord - 1); break;
            case 5:
                if (markA < 0) {
                    markA = row;
                    markCh = ch;
                    UI.toast("Move to the other corner");
                } else markA = -1;
                break;
            case 6:
                UI.push(new Menu(markA < 0 ? "Whole channel" : "Block", this)
                                .add("Copy", 60)
                                .add("Cut", 61)
                                .add("Paste", 62)
                                .add("Clear", 63)
                                .add("Transpose +1", 64)
                                .add("Transpose -1", 65)
                                .add("Transpose +12", 66)
                                .add("Transpose -12", 67)
                                .add("Set instrument", 68)
                                .add("Interpolate volume", 69)
                                .add("Halve volume", 70));
                break;
            case 60:
            case 61:
                clipRows = r1 - r0 + 1;
                clipCh = c1 - c0 + 1;
                clip = new byte[clipRows * clipCh * 5];
                byte[] d = m.edit(pat);
                for (int r = 0; r < clipRows; r++)
                    System.arraycopy(d, ((r0 + r) * nc + c0) * 5, clip, r * clipCh * 5, clipCh * 5);
                if (id == 60) {
                    markA = -1;
                    UI.toast("Copied");
                    break;
                }
            case 63:
                backup();
                for (int r = r0; r <= r1; r++)
                    for (int i = (r * nc + c0) * 5; i < (r * nc + c1 + 1) * 5; i++) m.pat[pat][i] = 0;
                markA = -1;
                break;
            case 62:
                if (clip == null) {
                    UI.toast("Nothing copied");
                    break;
                }
                backup();
                for (int r = 0; r < clipRows && row + r < m.rows(pat); r++)
                    System.arraycopy(clip, r * clipCh * 5, m.pat[pat], ((row + r) * nc + ch) * 5,
                            Math.min(clipCh, nc - ch) * 5);
                break;
            case 64:
            case 65:
            case 66:
            case 67: {
                backup();
                int t = id == 64 ? 1 : id == 65 ? -1 : id == 66 ? 12 : -12;
                for (int r = r0; r <= r1; r++)
                    for (int c = c0; c <= c1; c++) {
                        int i = (r * nc + c) * 5, v = m.pat[pat][i];
                        if (v > 0 && v <= 120) m.pat[pat][i] = (byte) Math.max(1, Math.min(96, v + t));
                    }
                break;
            }
            case 68:
                backup();
                for (int r = r0; r <= r1; r++)
                    for (int c = c0; c <= c1; c++) {
                        int i = (r * nc + c) * 5;
                        if (m.pat[pat][i] > 0 && m.pat[pat][i] <= 120)
                            m.pat[pat][i + 1] = (byte) KTracker.curIns;
                    }
                break;
            case 69:
            case 70: {
                backup();
                byte[] p = m.pat[pat];
                for (int c = c0; c <= c1; c++) {
                    int a = p[(r0 * nc + c) * 5 + 2] - 16, b = p[(r1 * nc + c) * 5 + 2] - 16;
                    if (a < 0 || a > 64) a = 64;
                    if (b < 0 || b > 64) b = 0;
                    for (int r = r0; r <= r1; r++) {
                        int i = (r * nc + c) * 5;
                        if (id == 69)
                            p[i + 2] = (byte) (16 + (r1 == r0 ? a : a + (b - a) * (r - r0) / (r1 - r0)));
                        else if (p[i + 2] >= 16 && p[i + 2] <= 80)
                            p[i + 2] = (byte) (16 + (p[i + 2] - 16 >> 1));
                        else if (p[i] > 0 && p[i] <= 120) p[i + 2] = 48;
                    }
                }
                break;
            }
            case 7:
                UI.push(new Menu("Pattern " + pat, this)
                                .add("Rows...", 71)
                                .add("Insert row", 72)
                                .add("Delete row", 73)
                                .add("Double length", 74)
                                .add("Clear pattern", 75)
                                .add("New pattern after this", 76)
                                .add("Clone after this", 77));
                break;
            case 71: UI.input("Rows (1-256)", "" + m.rows(pat), 3, TextField.NUMERIC, this, 78); break;
            case 78: {
                int n = Math.max(1, Math.min(256, Str.num((String) arg, 64)));
                backup();
                m.resize(pat, n);
                row = Math.min(row, n - 1);
                break;
            }
            case 72:
            case 73: {
                backup();
                byte[] p = m.pat[pat];
                int last = m.rows(pat) - 1;
                if (id == 72) {
                    for (int r = last; r > row; r--)
                        System.arraycopy(p, ((r - 1) * nc + ch) * 5, p, (r * nc + ch) * 5, 5);
                    zero(p, (row * nc + ch) * 5);
                } else {
                    for (int r = row; r < last; r++)
                        System.arraycopy(p, ((r + 1) * nc + ch) * 5, p, (r * nc + ch) * 5, 5);
                    zero(p, (last * nc + ch) * 5);
                }
                break;
            }
            case 74: {
                int n = m.rows(pat);
                if (n > 128) break;
                backup();
                m.resize(pat, n * 2);
                System.arraycopy(m.pat[pat], 0, m.pat[pat], n * nc * 5, n * nc * 5);
                break;
            }
            case 75:
                backup();
                m.pat[pat] = new byte[m.pat[pat].length];
                break;
            case 76:
            case 77: {
                OrderView v = new OrderView();
                v.sel = ord;
                v.act(id == 76 ? 3 : 4, null);
                go(v.sel);
                version++;
                break;
            }
            case 8:
                set(0, Module.OFF);
                advance();
                break;
            case 9: UI.push(new InsList()); break;
            case 10: {
                OrderView v = new OrderView();
                v.sel = ord;
                UI.push(v);
                break;
            }
            case 11:
                if (undo.size() == 0) {
                    UI.toast("Nothing to undo");
                    break;
                }
                Object[] u = (Object[]) undo.lastElement();
                undo.removeElementAt(undo.size() - 1);
                pat = ((Integer) u[0]).intValue();
                m.rows[pat] = ((Integer) u[2]).intValue();
                m.pat[pat] = (byte[]) u[1];
                row = Math.min(row, m.rows[pat] - 1);
                version++;
                break;
            case 12: follow = !follow; break;
            case 13:
                Store.put("tiny", 1 - Store.get("tiny", UI.W < 200 ? 1 : 0));
                version++;
                break;
            case 14: UI.alert("Pattern editor", HELP); break;
            case 100:
                if (arg instanceof Integer) set(3, FXN[((Integer) arg).intValue()]);
                UI.pop();
                col = 6;
                break;
        }
        dirty();
    }

    private static void zero(byte[] p, int i) {
        for (int k = 0; k < 5; k++) p[i + k] = 0;
    }

    private void set(int field, int v) {
        backup();
        KTracker.mod.pat[pat][(row * KTracker.mod.channels + ch) * 5 + field] = (byte) v;
    }

    private void advance() {
        if (!KTracker.playing() || !follow) {
            int n = KTracker.mod.rows(pat);
            row = (row + skip) % n;
        }
    }

    public void key(int k, boolean rep) {
        Module m = KTracker.mod;
        int n = m.rows(pat);
        switch (k) {
            case UI.K_UP: row = (row + n - 1) % n; return;
            case UI.K_DOWN: row = (row + 1) % n; return;
            case UI.K_LEFT:
                if (--col < 0) {
                    col = 7;
                    ch = (ch + m.channels - 1) % m.channels;
                }
                return;
            case UI.K_RIGHT:
                if (++col > 7) {
                    col = 0;
                    ch = (ch + 1) % m.channels;
                }
                return;
            case UI.K_VUP: KTracker.octave = Math.min(8, KTracker.octave + 1); return;
            case UI.K_VDN: KTracker.octave = Math.max(0, KTracker.octave - 1); return;
            case UI.K_CLEAR:
                backup();
                int o = (row * m.channels + ch) * 5;
                byte[] d = m.pat[pat];
                if (col == 0) d[o] = d[o + 1] = 0;
                else if (col < 3) d[o + 1] = 0;
                else if (col < 5) d[o + 2] = 0;
                else d[o + 3] = d[o + 4] = 0;
                advance();
                return;
            case UI.K_FIRE:
                if (rep) return;
                if (col >= 5 && !KTracker.playing()) {
                    ListView l = new ListView("Effect", this, 100);
                    for (int i = 0; i < FX.length; i++) l.items.addElement(FX[i]);
                    UI.push(l);
                    return;
                }
                if (KTracker.playing()) KTracker.stop();
                else KTracker.start(ord, 0, pat);
                return;
        }
        int dig = k >= '0' && k <= '9' ? k - '0' : -1;
        if (col == 0) {
            int s = dig > 0 ? dig - 1 : k == '*' ? 9 : k == '0' ? 10 : k == '#' ? 11 : -1;
            if (s < 0) return;
            if (rep) {
                // held down: one octave up
                if (lastNote > 0 && record) {
                    int o = lastAt;
                    lastNote += 12;
                    if (lastNote <= 96) {
                        m.edit(pat)[o] = (byte) lastNote;
                        version++;
                        KTracker.jam(lastNote, KTracker.curIns);
                    }
                    lastNote = 0;
                }
                return;
            }
            int note = KTracker.octave * 12 + s + 1;
            if (note > 96) return;
            if (record) {
                backup();
                int o = (row * m.channels + ch) * 5;
                m.pat[pat][o] = (byte) note;
                m.pat[pat][o + 1] = (byte) KTracker.curIns;
                lastAt = o;
                lastNote = note;
                advance();
            }
            if (!KTracker.playing()) KTracker.jam(note, KTracker.curIns);
            return;
        }
        if (rep) {
            if (dig >= 1 && dig <= 6 && lastHex) {
                lastHex = false;
                hex(9 + dig, true);
            }
            return;
        }
        if (dig >= 0) {
            lastHex = true;
            hex(dig, false);
        } else if (k == '*') {
            if (row > 0) row--;
        } else if (k == '#') row = (row + 1) % n;
    }

    private int lastNote, lastAt, hexCol, hexRow;
    private boolean lastHex;

    private void hex(int v, boolean fix) {
        Module m = KTracker.mod;
        if (fix) {
            col = hexCol;
            row = hexRow;
        }
        hexCol = col;
        hexRow = row;
        if (!fix) backup();
        else version++;
        int o = (row * m.channels + ch) * 5;
        byte[] d = m.pat[pat];
        int x;
        switch (col) {
            case 1:
                d[o + 1] = (byte) (d[o + 1] & 15 | v << 4);
                col = 2;
                break;
            case 2:
                d[o + 1] = (byte) (d[o + 1] & 0xF0 | v);
                if ((d[o + 1] & 255) > 0) KTracker.curIns = Math.min(255, d[o + 1] & 255);
                col = 1;
                advance();
                break;
            case 3:
                x = d[o + 2] >= 16 && d[o + 2] <= 80 ? d[o + 2] - 16 : 0;
                d[o + 2] = (byte) (16 + Math.min(64, x & 15 | v << 4));
                col = 4;
                break;
            case 4:
                x = d[o + 2] >= 16 && d[o + 2] <= 80 ? d[o + 2] - 16 : 0;
                d[o + 2] = (byte) (16 + Math.min(64, x & 0xF0 | v));
                col = 3;
                advance();
                break;
            case 5:
                d[o + 3] = (byte) v;
                col = 6;
                break;
            case 6:
                d[o + 4] = (byte) (d[o + 4] & 15 | v << 4);
                col = 7;
                break;
            case 7:
                d[o + 4] = (byte) (d[o + 4] & 0xF0 | v);
                col = 5;
                advance();
                break;
        }
    }
}
