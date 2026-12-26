package ktracker;

import java.util.Random;
import java.util.Vector;

import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

import ktracker.lib.Act;
import ktracker.lib.BFont;
import ktracker.lib.Browser;
import ktracker.lib.Files;
import ktracker.lib.Menu;
import ktracker.lib.Store;
import ktracker.lib.Str;
import ktracker.lib.Task;
import ktracker.lib.UI;
import ktracker.lib.View;

final class PlayView extends View implements Act {
    static final String EXT = "|mod|xm|s3m|it|";
    private static final String HELP = "Player\n"
            + "Fire: play or stop\n"
            + "Left/right: previous or next position\n"
            + "Up/down: scroll\n"
            + "Volume keys or 2/8: volume\n"
            + "1/3: previous or next song\n"
            + "4/6: choose channel\n"
            + "5: mute channel\n"
            + "0: solo\n"
            + "*: change view\n"
            + "#: shuffle\n\n"
            + "The pattern editor has its own help in its menu.\n\n"
            + "Made by June (SerbianKnifeFight)\n"
            + "Free software, MIT License.";
    private int mode, scroll;
    private String dir;
    private Vector list;
    private int listPos;
    private boolean autoNext;

    PlayView() {
        right = "Exit";
        mid = "Play";
    }

    public int delay() { return mode == 0 ? 90 : 60; }

    private int headT, lastE = -2;

    public void tick() {
        String s = KTracker.playing() ? "Stop" : "Play";
        if (!s.equals(mid)) {
            mid = s;
            dirty();
        }
        if (KTracker.playing()) {
            headT += delay();
            int e = KTracker.now();
            if (mode == 0 || headT >= (mode == 1 ? 250 : 500) || mode == 1 && e != lastE) UI.live();
        } else if (KTracker.out != null && autoNext) {
            KTracker.stop();
            next(1);
        }
    }

    public void softRight() {
        if (KTracker.playing()) {
            UI.push(new Menu("KTracker is playing", this)
                            .add("Keep playing in background", 40)
                            .add("Exit", 41));
        } else if (KTracker.changed) UI.ask("Exit?", "The song has unsaved changes.", this, 41);
        else UI.quit();
    }

    public Menu menu() {
        return new Menu("KTracker", this)
                .add("Open song", 1)
                .add("Edit patterns", 2)
                .add("Instruments", 3)
                .add("Song settings", 4)
                .add("New song", 5)
                .add("Save as...", 6)
                .add("Playlist: folder", 8)
                .add("Sound settings", 7)
                .add("Help", 9);
    }

    public void act(int id, Object o) {
        if (o instanceof Exception) {
            UI.error((Exception) o);
            return;
        }
        switch (id) {
            case 0:
                if (o instanceof Module) {
                    scroll = 0;
                    if (KTracker.mod.message.startsWith("File is")) UI.toast("Damaged file");
                    KTracker.start(0, 0, -1);
                }
                break;
            case 1: UI.push(new Browser("Open song", EXT, "song", this, 20)); break;
            case 2: edit(); break;
            case 3: UI.push(new InsList()); break;
            case 4: UI.push(new SongProps()); break;
            case 5: UI.ask("New song?", "Unsaved changes are lost.", this, 21); break;
            case 6:
                UI.push(new Menu("Save as", this)
                                .add("XM module", 30)
                                .add("MOD module", 31)
                                .add("WAV 16 kHz stereo", 32)
                                .add("WAV 16 kHz mono", 33)
                                .add("WAV 44.1 kHz stereo", 34)
                                .add("Small WAV (ADPCM)", 35)
                                .add("M4A (AAC, small)", 36));
                break;
            case 7: UI.push(new SoundProps()); break;
            case 8:
                if (dir == null) {
                    UI.alert("Playlist",
                            "Open a song first. Its whole folder then plays in a row, and 1 and 3 change song.");
                    break;
                }
                autoNext = !autoNext;
                UI.toast(autoNext ? "Folder plays in a row" : "Playlist off");
                break;
            case 9: UI.alert("KTracker", HELP); break;
            case 20:
                KTracker.stop();
                dir = Str.dir((String) o);
                list = null;
                KTracker.open((String) o, this);
                break;
            case 21:
                KTracker.stop();
                KTracker.play = null;
                KTracker.mod = Module.blank(4);
                KTracker.path = null;
                KTracker.changed = false;
                KTracker.length = 0;
                KTracker.mod.addSample(Synth.make(11));
                KTracker.mod.addSample(Synth.make(12));
                KTracker.mod.addSample(Synth.make(13));
                KTracker.mod.addSample(Synth.make(10));
                KTracker.mod.addSample(Synth.make(3));
                KTracker.mod.addSample(Synth.make(8));
                edit();
                break;
            case 30:
            case 31:
            case 32:
            case 33:
            case 34:
            case 35:
            case 36:
                saveKind = id;
                UI.input("File name", Str.name(KTracker.defName()), 50, this, 22);
                break;
            case 22: save((String) o); break;
            case 23: UI.toast("Saved"); break;
            case 24:
                if (o != null) UI.alert("Saved", (String) o);
                else UI.toast("Saved");
                break;
            case 40: UI.minimize(); break;
            case 41:
                KTracker.stop();
                UI.quit();
                break;
        }
    }

    private int saveKind;

    private void edit() {
        if (KTracker.mod.type != Module.XM) {
            KTracker.stop();
            KTracker.play = null;
            KTracker.mod.toXM();
        }
        UI.push(new PatView());
    }

    private void save(String name) {
        KTracker.stop();
        final int k = saveKind;
        String ext = k == 30 ? "xm" : k == 31 ? "mod" : k == 36 ? "m4a" : "wav";
        if (Str.ext(name).equals(ext)) name = Str.stem(name);
        String d = KTracker.path != null ? Str.dir(KTracker.path) : Files.home();
        final String p = d + name + "." + ext;
        new Task("Saving " + ext.toUpperCase(), this, k == 31 ? 24 : 23) {
            protected Object work() throws Exception {
                note = Str.name(p);
                if (k == 30) {
                    Save.xm(KTracker.mod, p);
                    KTracker.path = p;
                    KTracker.changed = false;
                } else if (k == 31) return Save.mod(KTracker.mod, p);
                else
                    Save.wav(KTracker.mod, p,
                            k == 34           ? 44100
                                    : k == 36 ? 22050
                                              : 16000,
                            k == 33 ? 1 : 2,
                            k == 35           ? 1
                                    : k == 36 ? 2
                                              : 0,
                            Store.get("sep", 60), true, this);
                if (cancel) {
                    Files.delete(p);
                    return null;
                }
                return p;
            }
        }.begin();
    }

    private void next(int d) {
        if (dir == null) return;
        try {
            if (list == null) {
                list = Files.list(dir, EXT);
                for (int i = list.size() - 1; i >= 0; i--)
                    if (((String) list.elementAt(i)).endsWith("/")) list.removeElementAt(i);
                for (int i = 0; i < list.size(); i++)
                    if (KTracker.path != null && KTracker.path.endsWith("/" + list.elementAt(i))) listPos = i;
            }
            int n = list.size();
            if (n == 0) return;
            listPos = shuffle ? (new Random().nextInt() & 0x7fffffff) % n : (listPos + d + n) % n;
            KTracker.open(dir + list.elementAt(listPos), this);
        } catch (Exception e) {
            UI.error(e);
        }
    }

    private boolean shuffle;
    private int chan;

    public void key(int k, boolean rep) {
        Module m = KTracker.mod;
        int n = m.channels;
        switch (k) {
            case UI.K_FIRE:
                if (!rep) KTracker.toggle();
                break;
            case UI.K_LEFT:
            case UI.K_RIGHT:
                if (KTracker.playing()) {
                    int e = KTracker.now(), ord = e < 0 ? 0 : KTracker.play.evP[e] >> 16;
                    ord = Math.max(0, Math.min(m.nOrders - 1, ord + (k == UI.K_LEFT ? -1 : 1)));
                    KTracker.start(ord, 0, -1);
                }
                break;
            case UI.K_UP: scroll = Math.max(0, scroll - 1); break;
            case UI.K_DOWN: scroll++; break;
            case UI.K_VUP:
            case '2': KTracker.volume(5); break;
            case UI.K_VDN:
            case '8': KTracker.volume(-5); break;
            case '1':
                if (!rep) next(-1);
                break;
            case '3':
                if (!rep) next(1);
                break;
            case '4': chan = (chan + n - 1) % n; break;
            case '6': chan = (chan + 1) % n; break;
            case '5':
                if (!rep) KTracker.setMute(KTracker.mute ^ 1L << chan);
                break;
            case '0':
                if (!rep) KTracker.setMute(KTracker.mute == ~(1L << chan) ? 0 : ~(1L << chan));
                break;
            case '*':
                if (!rep) {
                    mode = (mode + 1) % 4;
                    scroll = 0;
                }
                break;
            case '#':
                if (!rep) {
                    shuffle = !shuffle;
                    UI.toast(shuffle ? "Shuffle on" : "Shuffle off");
                }
                break;
        }
        dirty();
    }

    public void paint(Graphics g, int w, int h) {
        UI.back(g, w, h);
        Module m = KTracker.mod;
        top = UI.title(g,
                m.title.length() == 0 ? (KTracker.path == null ? "KTracker" : Str.name(KTracker.path))
                                      : m.title,
                w);
        full = true;
        live(g, w, h);
    }

    private int top;
    private boolean full;

    public int liveTop() { return top; }

    public void live(Graphics g, int w, int h) {
        Module m = KTracker.mod;
        int y = top, e = KTracker.now(), ord = 0, row = 0, tempo = m.speed << 16 | m.bpm;
        lastE = e;
        if (e >= 0) {
            ord = KTracker.play.evP[e] >> 16;
            row = KTracker.play.evP[e] & 65535;
            tempo = KTracker.play.evTempo[e];
        }
        if (full || headT >= 250) {
            headT = 0;
            g.setColor(UI.BG);
            g.fillRect(0, y, w, 43);
            BFont f = BFont.SMALL;
            f.fit(g,
                    Module.TYPE[m.type] + " " + m.channels + "ch  " + m.nSmp() + " samples  "
                            + Str.size(m.bytes()),
                    6, y + 3, w - 8, UI.DIM);
            f.fit(g,
                    "pos " + Str.pad(ord, 2) + "/" + Str.pad(m.nOrders, 2) + "  pat "
                            + Str.pad(m.orders[Math.min(255, ord)], 2) + "  row " + Str.pad(row, 2) + "  "
                            + (tempo >> 16) + "/" + (tempo & 65535),
                    6, y + 14, w - 8, UI.FG);
            String t = Str.time(KTracker.seconds()) + " / " + Str.time((int) (KTracker.length / 1000));
            if (KTracker.playing() && KTracker.out.position() == 0) t = "Loading...";
            f.draw(g, t, 6, y + 25, UI.accent);
            String fl = "vol " + KTracker.vol + (autoNext ? " LIST" : "") + (shuffle ? " SHUF" : "");
            f.draw(g, fl, w - 6 - f.width(fl), y + 25, UI.DIM);
            g.setColor(UI.LINE);
            g.fillRect(6, y + 36, w - 12, 3);
            g.setColor(UI.accent);
            g.fillRect(6, y + 36, (w - 12) * Math.min(ord + 1, m.nOrders) / Math.max(1, m.nOrders), 3);
        }
        y += 43;
        if (!full && mode != 0) {
            g.setColor(UI.BG);
            g.fillRect(0, y, w, h - y);
        }
        switch (mode) {
            case 0: scopes(g, y, w, h, e); break;
            case 1:
                PatView.grid(g, m.orders[Math.min(255, ord)], row,
                        Math.min(scroll, Math.max(0, m.channels - 4)), y, w, h, -1, -1, true);
                break;
            case 2: names(g, y, w, h); break;
            default: info(g, y, w, h);
        }
        full = false;
        if (KTracker.out != null && KTracker.out.error != null) {
            g.setColor(UI.BG);
            g.fillRect(0, h - 11, w, 11);
            BFont.SMALL.draw(g, "Audio: " + KTracker.out.error, 6, h - 10, 0xFF6060);
        }
    }

    // text is slow to draw, so the boxes are kept and only redrawn when a channel gets a new note
    private Image boxes;
    private Graphics bg;
    private int boxN = -1;
    private int[] shown = {};

    private void scopes(Graphics g, int y, int w, int h, int e) {
        Module m = KTracker.mod;
        int n = m.channels, cols = n <= 4 ? 1 : n <= 12 ? 2 : 4, rows = (n + cols - 1) / cols;
        int cw = (w - 8) / cols, chh = Math.max(12, (h - y - 2) / rows);
        while (n > 0 && y + (n - 1) / cols * chh + chh > h + 4) n--;
        if (boxes == null || boxes.getHeight() != h - y || boxes.getWidth() != w || boxN != n
                || shown.length != n) {
            boxes = null;
            boxes = Image.createImage(w, h - y);
            bg = boxes.getGraphics();
            boxN = n;
            shown = new int[n];
            bg.setColor(UI.BG);
            bg.fillRect(0, 0, w, h - y);
            full = true;
        }
        for (int i = 0; i < n; i++) {
            Chan c =
                    e >= 0 && KTracker.play != null && i < KTracker.play.c.length ? KTracker.play.c[i] : null;
            boolean named = cols < 3 && chh >= 14 && c != null && c.on && c.ins != null;
            int look = (named ? c.note << 8 | c.insNo : 0) << 1 | (i == chan ? 1 : 0);
            if (!full && look == shown[i]) continue;
            shown[i] = look;
            int x = 4 + i % cols * cw, yy = i / cols * chh;
            bg.setColor(UI.BG2);
            bg.fillRect(x + 1, yy + 1, cw - 2, chh - 2);
            if (i == chan) {
                bg.setColor(UI.LINE);
                bg.drawRect(x + 1, yy + 1, cw - 3, chh - 3);
            }
            if (chh < 14) continue;
            BFont.TINY.draw(bg, String.valueOf(i + 1), x + 4, yy + 3, UI.DIM);
            if (named)
                BFont.TINY.draw(
                        bg, PatView.noteName(c.note) + " " + cut(c.ins.name, 18), x + 14, yy + 3, UI.DIM);
        }
        g.drawImage(boxes, 0, y, 20);
        long now = KTracker.out == null ? 0 : KTracker.out.position();
        for (int i = 0; i < n; i++) {
            int x = 4 + i % cols * cw, yy = y + i / cols * chh;
            boolean mu = (KTracker.mute >> i & 1) != 0;
            int cy = yy + chh / 2, amp = chh / 2 - 2;
            g.setColor(mu ? 0x5A3030 : UI.accent);
            Chan c =
                    e >= 0 && KTracker.play != null && i < KTracker.play.c.length ? KTracker.play.c[i] : null;
            Smp s = c == null ? null : c.s;
            byte[] d8 = s == null ? null : s.d8;
            short[] d16 = s == null ? null : s.d16;
            int lv = c == null ? 0 : Math.min(256, c.newL + c.newR) * amp;
            if (s == null || !c.on || mu || lv == 0 || d8 == null && d16 == null) {
                g.drawLine(x + 4, cy, x + cw - 5, cy);
                continue;
            }
            int wd = cw - 8, st = Math.max(1, c.step * KTracker.play.rate / 8000) * 2;
            int ix = c.pos, fr = (int) (now * c.step & 0x3fffff), ls = s.loop != 0 ? s.loopStart : 0,
                le = s.loop != 0 ? s.loopEnd : s.len, py = cy, lo = yy + 2, hi = yy + chh - 3, from = 0;
            if (le > (d8 != null ? d8.length : d16.length)) continue;
            ix += fr >> 16;
            fr &= 65535;
            for (int q = 0; q < wd; q += 2) {
                if (ix >= le) {
                    if (s.loop == 0) break;
                    ix = ls + (ix - ls) % (le - ls);
                }
                int v = cy - ((d8 != null ? d8[ix] << 8 : d16[ix]) >> 5) * lv / 262144;
                if (v < lo) v = lo;
                else if (v > hi) v = hi;
                if (q > 0 && v != py) {
                    if (from < q - 2) g.drawLine(x + 4 + from, py, x + 2 + q, py);
                    g.drawLine(x + 2 + q, py, x + 4 + q, v);
                    from = q;
                }
                py = v;
                fr += st;
                ix += fr >> 16;
                fr &= 65535;
            }
            if (from < wd - 2) g.drawLine(x + 4 + from, py, x + 2 + wd, py);
        }
    }

    private static String cut(String s, int n) { return s.length() > n ? s.substring(0, n) : s; }

    private void names(Graphics g, int y, int w, int h) {
        Module m = KTracker.mod;
        int vis = (h - y) / 9;
        scroll = Math.min(scroll, Math.max(0, m.nIns() - vis));
        for (int i = 0; i < vis && i + scroll < m.nIns(); i++) {
            int k = i + scroll + 1, on = 0;
            if (KTracker.playing() && KTracker.play != null)
                for (int c = 0; c < KTracker.play.c.length; c++)
                    if (KTracker.play.c[c].on && KTracker.play.c[c].insNo == k)
                        on = Math.max(on, KTracker.play.c[c].level());
            Ins n = m.ins(k);
            String s = n == null ? "" : n.name;
            if (s.length() == 0 && n != null && m.smp(n.map[48]) != null) s = m.smp(n.map[48]).name;
            BFont.SMALL.draw(g, Str.hex(k, 2), 6, y + i * 9, UI.DIM);
            BFont.SMALL.draw(g, s, 24, y + i * 9, on > 0 ? UI.accent : UI.FG);
        }
        UI.scroll(g, w - 3, y, h - y, scroll, vis, m.nIns());
    }

    private void info(Graphics g, int y, int w, int h) {
        Module m = KTracker.mod;
        Font f = UI.font;
        g.setFont(f);
        g.setColor(UI.FG);
        Runtime r = Runtime.getRuntime();
        String s = (KTracker.path == null ? "Not saved yet" : Str.name(KTracker.path)) + "\nOutput "
                + KTracker.rate() + " Hz " + (KTracker.stereo() ? "stereo" : "mono")
                + "\nTuning: " + (m.linear ? "linear" : "Amiga periods") + "\nHeap: " + (r.freeMemory() >> 10)
                + " of " + (r.totalMemory() >> 10) + " KB free\n"
                + (KTracker.out == null ? ""
                                        : "Mixing: " + KTracker.out.load + "% of the time, "
                                        + KTracker.out.late + " late clips\n"
                                        + (KTracker.play.interp ? "" : "Interpolation off, phone too slow\n"))
                + m.message;
        Vector v = UI.wrap(s, f, w - 14);
        int vis = (h - y) / f.getHeight();
        scroll = Math.min(scroll, Math.max(0, v.size() - vis));
        for (int i = 0; i < vis && i + scroll < v.size(); i++)
            g.drawString((String) v.elementAt(i + scroll), 6, y + i * f.getHeight(), 20);
    }
}
