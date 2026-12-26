package ktracker;

import java.io.IOException;
import java.util.Vector;

import ktracker.lib.AacEnc;
import ktracker.lib.M4a;
import ktracker.lib.ROut;
import ktracker.lib.Task;
import ktracker.lib.Wav;

final class Save {
    private Save() {}

    static void xm(Module m, String path) throws IOException {
        ROut o = new ROut(path);
        try {
            xm(m, o);
        } finally {
            o.close();
        }
    }

    static void xm(Module m, ROut o) throws IOException {
        o.ascii("Extended Module: ");
        String t = m.title;
        while (t.length() < 20) t += " ";
        o.str(t, 20);
        o.write(0x1A);
        String tn = "KTracker";
        while (tn.length() < 20) tn += " ";
        o.str(tn, 20);
        o.le16(0x0104);
        o.le32(276);
        o.le16(m.nOrders);
        o.le16(m.restart);
        o.le16(m.channels);
        int np = 0;
        for (int i = 0; i < m.pat.length; i++)
            if (m.pat[i] != null) np = i + 1;
        for (int i = 0; i < m.nOrders; i++) np = Math.max(np, m.orders[i] + 1);
        np = Math.min(256, np);
        o.le16(np);
        o.le16(m.nIns());
        o.le16(m.linear ? 1 : 0);
        o.le16(m.speed);
        o.le16(m.bpm);
        for (int i = 0; i < 256; i++) o.write(i < m.nOrders ? m.orders[i] : 0);
        for (int p = 0; p < np; p++) {
            byte[] d = m.pattern(p);
            ROut b = new ROut();
            if (d != null)
                for (int i = 0; i < d.length; i += 5) {
                    int k = 128;
                    for (int j = 0; j < 5; j++)
                        if (d[i + j] != 0) k |= 1 << j;
                    if (k != 159) b.write(k);
                    for (int j = 0; j < 5; j++)
                        if ((k & 1 << j) != 0) {
                            int v = d[i + j] & 255;
                            if (j == 0) v = v == Module.OFF || v > 120 ? 97 : Math.min(96, v);
                            b.write(v);
                        }
                }
            byte[] q = b.toByteArray();
            o.le32(9);
            o.write(0);
            o.le16(m.rows(p));
            o.le16(q.length);
            o.write(q);
        }
        for (int i = 1; i <= m.nIns(); i++) ins(m, m.ins(i), o);
    }

    private static void ins(Module m, Ins n, ROut o) throws IOException {
        Vector use = new Vector();
        int[] map = new int[96];
        if (n != null)
            for (int k = 0; k < 96; k++) {
                Smp s = m.smp(n.map[k]);
                if (s == null) continue;
                int q = use.indexOf(s);
                if (q < 0 && use.size() < 16) {
                    q = use.size();
                    use.addElement(s);
                }
                map[k] = Math.max(0, q);
            }
        if (use.size() == 0) {
            o.le32(29);
            o.str(n == null ? "" : n.name, 22);
            o.write(0);
            o.le16(0);
            return;
        }
        o.le32(263);
        o.str(n.name, 22);
        o.write(0);
        o.le16(use.size());
        o.le32(40);
        for (int k = 0; k < 96; k++) o.write(map[k]);
        for (int e = 0; e < 2; e++) {
            Env v = e == 0 ? n.vol : n.pan;
            for (int k = 0; k < 12; k++) {
                o.le16(v.x[k]);
                o.le16(v.y[k]);
            }
        }
        o.write(Math.min(12, n.vol.n));
        o.write(Math.min(12, n.pan.n));
        for (int e = 0; e < 2; e++) {
            Env v = e == 0 ? n.vol : n.pan;
            o.write(v.susB);
            o.write(v.loopB);
            o.write(v.loopE);
        }
        for (int e = 0; e < 2; e++) {
            Env v = e == 0 ? n.vol : n.pan;
            o.write((v.on ? 1 : 0) | (v.sus ? 2 : 0) | (v.loop ? 4 : 0));
        }
        Smp f = (Smp) use.elementAt(0);
        o.write(f.vibType & 3);
        o.write(f.vibSweep);
        o.write(Math.min(15, f.vibDepth));
        o.write(Math.min(63, f.vibRate));
        o.le16(Math.min(32767, n.fade / 2));
        for (int k = 0; k < 22; k++) o.write(0);
        for (int k = 0; k < use.size(); k++) {
            Smp s = (Smp) use.elementAt(k);
            int w = s.d16 != null ? 2 : 1;
            o.le32(s.len * w);
            o.le32(s.loopStart * w);
            o.le32((s.loopEnd - s.loopStart) * w);
            o.write(s.vol);
            o.write(s.fine);
            o.write(s.loop | (w == 2 ? 16 : 0));
            o.write(s.pan < 0 ? 128 : s.pan);
            o.write(s.rel);
            o.write(0);
            o.str(s.name, 22);
        }
        for (int k = 0; k < use.size(); k++) {
            Smp s = (Smp) use.elementAt(k);
            int x = 0;
            for (int i = 0; i < s.len; i++) {
                if (s.d16 != null) {
                    o.le16(s.d16[i] - x);
                    x = s.d16[i];
                } else {
                    o.write(s.d8[i] - x);
                    x = s.d8[i];
                }
            }
        }
    }

    static String mod(Module m, String path) throws IOException {
        ROut o = new ROut(path);
        try {
            return mod(m, o);
        } finally {
            o.close();
        }
    }

    static String mod(Module m, ROut o) throws IOException {
        int lost = 0;
        int ch = m.channels;
        o.str(m.title, 20);
        Smp[] ss = new Smp[32];
        int[] len = new int[32];
        for (int i = 1; i < 32; i++) {
            Ins n = m.ins(i);
            Smp s = n == null ? null : m.smp(n.map[48]);
            ss[i] = s;
            if (s != null) len[i] = Math.min(131070, s.len + 1 & ~1);
            o.str(s == null ? "" : s.name.length() > 0 ? s.name : n.name, 22);
            o.be16(len[i] / 2);
            o.write(s == null ? 0 : (s.fine + 8 >> 4 > 7 ? 7 : s.fine + 8 >> 4) & 15);
            o.write(s == null ? 0 : s.vol);
            if (s != null && s.loop != 0) {
                o.be16(s.loopStart / 2);
                o.be16(Math.max(1, (s.loopEnd - s.loopStart) / 2));
            } else {
                o.be16(0);
                o.be16(1);
            }
            if (s != null && s.loop == 2) lost |= 1;
        }
        if (m.nIns() > 31) lost |= 2;
        int no = Math.min(128, m.nOrders), np = 0;
        o.write(no);
        o.write(m.restart < no ? m.restart : 127);
        for (int i = 0; i < 128; i++) {
            int v = i < no ? m.orders[i] : 0;
            np = Math.max(np, v + 1);
            o.write(v);
        }
        o.ascii(ch == 4 ? (np > 64 ? "M!K!" : "M.K.") : ch < 10 ? ch + "CHN" : ch + "CH");
        for (int p = 0; p < np; p++) {
            byte[] d = m.pattern(p);
            int nr = m.rows(p);
            if (nr > 64) lost |= 4;
            for (int r = 0; r < 64; r++) {
                boolean brk = nr < 64 && r == nr - 1;
                for (int c = 0; c < ch; c++) {
                    int i = (r * ch + c) * 5, note = 0, in = 0, vc = 0, f = 0, x = 0;
                    if (d != null && r < nr) {
                        note = d[i] & 255;
                        in = d[i + 1] & 255;
                        vc = d[i + 2] & 255;
                        f = d[i + 3] & 255;
                        x = d[i + 4] & 255;
                    }
                    if (f > 15) {
                        f = x = 0;
                        lost |= 8;
                    }
                    if (f == 0 && x == 0) {
                        if (vc >= 16 && vc <= 80) {
                            f = 12;
                            x = vc - 16;
                        } else if (vc >= 0xC0 && vc < 0xD0) {
                            f = 8;
                            x = (vc & 15) * 17;
                        } else if (vc >= 0xF0) {
                            f = 3;
                            x = (vc & 15) << 4;
                        }
                        if (note > 120) {
                            f = 12;
                            x = 0;
                        }
                    } else if (vc != 0) lost |= 8;
                    if (brk && c == ch - 1) {
                        f = 13;
                        x = 0;
                    }
                    int per = 0;
                    if (note > 0 && note <= 120) {
                        Smp s = in > 0 && in < 32 ? ss[in] : null;
                        int n = note - 1 + (s == null ? 0 : s.rel);
                        if (n < 24 || n > 95) lost |= 16;
                        n = Math.max(12, Math.min(107, n));
                        int oct = n / 12 - 4;
                        per = Tab.PT[n % 12];
                        per = oct >= 0 ? per >> 2 + oct : -oct <= 2 ? per >> 2 + oct : per << -oct - 2;
                    }
                    o.write(in & 0xF0 | per >> 8 & 15);
                    o.write(per);
                    o.write((in & 15) << 4 | f);
                    o.write(x);
                }
            }
        }
        for (int i = 1; i < 32; i++)
            for (int k = 0; k < len[i]; k++) o.write(k < ss[i].len ? ss[i].get(k) >> 8 : 0);
        if (lost == 0) return null;
        String s = "Saved, but MOD cannot hold everything:";
        if ((lost & 1) != 0) s += "\nping-pong loops play forward";
        if ((lost & 2) != 0) s += "\ninstruments above 31 left out";
        if ((lost & 4) != 0) s += "\npatterns cut to 64 rows";
        if ((lost & 8) != 0) s += "\nsome volume/XM effects dropped";
        if ((lost & 16) != 0) s += "\nsome notes are outside the Amiga range";
        return s;
    }

    private static void m4a(Replayer p, String path, int rate, int ch, int len, Task t) throws IOException {
        AacEnc e = new AacEnc(rate, ch, rate <= 16000 ? 32 * ch : 48 * ch);
        M4a x = new M4a(path, rate, e.config());
        byte[] b = new byte[2048 * ch];
        for (int done = 0; done < len + 1024; done += 1024) {
            if (t.cancel) {
                x.abort();
                return;
            }
            int n = p.pcm(b, 0, 1024);
            for (int i = n * ch * 2; i < b.length; i++) b[i] = 0;
            int k = e.encode(b);
            if (k > 0) x.add(e.data(), k);
            t.pos = 15 + (int) (85L * done / len);
        }
        x.finish();
    }

    static void wav(Module m, String path, int rate, int ch, int fmt, int sep, boolean interp, Task t)
            throws IOException {
        Replayer p = new Replayer(m, rate, ch);
        p.separation = sep;
        p.interp = interp;
        t.note = "Measuring length";
        int len = (int) Math.min(p.measure(), 0x7f000000L / (ch * 2));
        // quick run at 4000 Hz to find the loudest spot
        t.note = "Finding level";
        t.max = 100;
        Replayer q = new Replayer(m, 4000, ch);
        q.separation = sep;
        q.interp = false;
        q.gain = 16;
        byte[] b = new byte[4096 * 2 * ch];
        long total = Math.max(1, (long) len * 4000 / rate), at = 0;
        int k;
        while (!t.cancel && (k = q.pcm(b, 0, 4096)) > 0) {
            at += k;
            t.pos = (int) (at * 15 / total);
        }
        p.gain = Math.max(8, (int) Math.min(256, 16L * 30000 / Math.max(1, q.peak)));
        t.note = rate + " Hz " + (ch == 2 ? "stereo" : "mono")
                + (fmt == 1                ? " ADPCM"
                                : fmt == 2 ? " AAC"
                                           : " PCM");
        if (fmt == 2) {
            m4a(p, path, rate, ch, len, t);
            return;
        }
        ROut o = new ROut(path);
        try {
            int done = 0;
            if (fmt == 0) {
                byte[] h = new byte[44];
                Wav.header(h, rate, ch, 16, len * ch * 2);
                o.write(h);
                while (done < len && !t.cancel) {
                    int n = p.pcm(b, 0, Math.min(4096, len - done));
                    if (n <= 0) {
                        for (int i = 0; i < b.length; i++) b[i] = 0;
                        n = Math.min(4096, len - done);
                    }
                    o.write(b, 0, n * ch * 2);
                    done += n;
                    t.pos = 15 + (int) (85L * done / len);
                }
            } else {
                int block = 256 * ch, bf = Wav.adpcmFrames(block, ch), blocks = (len + bf - 1) / bf;
                Wav.adpcmHeader(o, rate, ch, block, blocks, len);
                byte[] pcm = new byte[bf * ch * 2], out = new byte[block];
                int[] idx = new int[ch];
                for (int i = 0; i < blocks && !t.cancel; i++) {
                    int n = p.pcm(pcm, 0, bf);
                    for (int z = n * ch * 2; z < pcm.length; z++) pcm[z] = 0;
                    Wav.adpcmBlock(pcm, ch, out, block, idx);
                    o.write(out);
                    t.pos = 15 + (int) (85L * i / blocks);
                }
            }
        } finally {
            o.close();
        }
    }
}
