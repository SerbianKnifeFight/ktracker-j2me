package ktracker;

import java.util.Vector;

import javax.microedition.lcdui.Graphics;

import ktracker.lib.Act;
import ktracker.lib.Browser;
import ktracker.lib.Files;
import ktracker.lib.ListView;
import ktracker.lib.Menu;
import ktracker.lib.RIn;
import ktracker.lib.ROut;
import ktracker.lib.Str;
import ktracker.lib.UI;
import ktracker.lib.Wav;

final class InsList extends ListView implements Act {
    InsList() {
        super("Instruments", null, 0);
        left = "Menu";
        mid = "Edit";
        fill();
        sel = Math.max(0, KTracker.curIns - 1);
    }

    private void fill() {
        Vector v = new Vector();
        Module m = KTracker.mod;
        for (int i = 1; i <= m.nIns(); i++) {
            Ins n = m.ins(i);
            Smp s = n == null ? null : m.smp(n.map[48]);
            String t = n == null ? "" : n.name.length() > 0 ? n.name : s != null ? s.name : "";
            v.addElement(Str.hex(i, 2) + " " + t);
        }
        items = v;
    }

    public void shown() { fill(); }

    protected String value(int i) {
        Ins n = KTracker.mod.ins(i + 1);
        Smp s = n == null ? null : KTracker.mod.smp(n.map[48]);
        return s == null || s.empty() ? "-" : Str.size(s.d16 != null ? s.len * 2 : s.len);
    }

    public void key(int k, boolean rep) {
        super.key(k, rep);
        if (items.size() > 0) KTracker.curIns = sel + 1;
        if (k == '5' && !rep) KTracker.jam(KTracker.octave * 12 + 1, sel + 1);
    }

    protected void choose() {
        Ins n = KTracker.mod.ins(sel + 1);
        Smp s = n == null ? null : KTracker.mod.smp(n.map[48]);
        if (s != null) UI.push(new SmpView(sel + 1, s));
        else UI.toast("No sample. Load or make one.");
    }

    public Menu menu() {
        return new Menu("Instruments", this)
                .add("Load WAV", 1)
                .add("Make synth sound", 2)
                .add("Take from another song", 7)
                .add("Replace with WAV", 3)
                .add("Settings and envelope", 4)
                .add("Rename", 5)
                .add("Clear", 6)
                .add("Save as WAV", 8);
    }

    public void act(int id, Object o) {
        Module m = KTracker.mod;
        if (o instanceof Exception) {
            UI.error((Exception) o);
            return;
        }
        int cur = sel + 1;
        switch (id) {
            case 1: UI.push(new Browser("Load sample", "|wav|", "smp", this, 10)); break;
            case 3: UI.push(new Browser("Replace sample", "|wav|", "smp", this, 11)); break;
            case 2: {
                ListView l = new ListView("Make a sound", this, 12);
                for (int i = 0; i < Synth.NAMES.length; i++) l.items.addElement(Synth.NAMES[i]);
                UI.push(l);
                break;
            }
            case 4:
                if (m.ins(cur) != null) UI.push(new InsProps(cur));
                break;
            case 5:
                if (m.ins(cur) != null) UI.input("Name", m.ins(cur).name, 22, this, 13);
                break;
            case 6: UI.ask("Clear instrument?", "Pattern data stays.", this, 14); break;
            case 7: UI.push(new Browser("Song to take sounds from", PlayView.EXT, "song", this, 15)); break;
            case 8: {
                Ins n = m.ins(cur);
                Smp s = n == null ? null : m.smp(n.map[48]);
                if (s == null || s.empty()) break;
                try {
                    String p = Files.fresh(Files.home() + "sample" + cur, "wav");
                    ROut r = new ROut(p);
                    byte[] h = new byte[44];
                    Wav.header(h, s.c5(), 1, 16, s.len * 2);
                    r.write(h);
                    for (int i = 0; i < s.len; i++) r.le16(s.get(i));
                    r.close();
                    UI.toast("Saved " + Str.name(p));
                } catch (Exception e) {
                    UI.error(e);
                }
                break;
            }
            case 10:
            case 11: {
                try {
                    RIn in = new RIn((String) o);
                    Wav w = Wav.read(in, 600000);
                    in.close();
                    Smp s = new Smp();
                    s.alloc(w.frames, w.d16 != null);
                    if (w.d16 != null) System.arraycopy(w.d16, 0, s.d16, 0, w.frames);
                    else System.arraycopy(w.d8, 0, s.d8, 0, w.frames);
                    s.name = Str.name(Str.stem((String) o));
                    s.setC5(w.rate);
                    if (w.loopEnd > 0) {
                        s.loop = 1;
                        s.loopStart = w.loopStart;
                        s.loopEnd = w.loopEnd;
                    }
                    s.fix();
                    put(s, id == 11);
                } catch (Throwable e) {
                    UI.error(e);
                }
                break;
            }
            case 12:
                UI.pop();
                put(Synth.make(((Integer) o).intValue()), false);
                KTracker.jam(49, KTracker.curIns);
                break;
            case 13:
                m.ins(cur).name = (String) o;
                fill();
                break;
            case 14:
                if (m.ins(cur) != null) {
                    Ins n = m.ins(cur);
                    for (int i = 0; i < 120; i++)
                        if (n.map[i] < m.smp.size() && n.map[i] > 0) m.smp.setElementAt(null, n.map[i]);
                    m.ins.setElementAt(Ins.single(0, ""), cur);
                    fill();
                }
                break;
            case 15:
                try {
                    RIn in = new RIn((String) o);
                    Module q = Loader.load(in, 1000000);
                    in.close();
                    int base = m.nSmp(), added = 0;
                    for (int i = 1; i <= q.nIns() && m.nIns() < 128; i++) {
                        Ins n = q.ins(i);
                        if (n == null || q.smp(n.map[48]) == null || q.smp(n.map[48]).empty()) continue;
                        m.smp.addElement(q.smp(n.map[48]));
                        for (int k = 0; k < 120; k++) n.map[k] = (short) m.nSmp();
                        n.trans = null;
                        m.ins.addElement(n);
                        added++;
                    }
                    fill();
                    UI.toast(added + " sounds added");
                } catch (Throwable e) {
                    UI.error(e);
                }
                break;
        }
        KTracker.changed = true;
        dirty();
    }

    private void put(Smp s, boolean replace) {
        Module m = KTracker.mod;
        KTracker.stop();
        if (replace && m.ins(sel + 1) != null && m.ins(sel + 1).map[48] > 0)
            m.smp.setElementAt(s, m.ins(sel + 1).map[48]);
        else sel = m.addSample(s) - 1;
        KTracker.curIns = sel + 1;
        fill();
    }
}
