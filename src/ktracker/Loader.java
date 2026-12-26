package ktracker;

import java.io.IOException;

import ktracker.lib.RIn;
import ktracker.lib.Str;

final class Loader {
    private final RIn in;
    private final Module m = new Module();
    private int budget;

    private Loader(RIn in, int budget) {
        this.in = in;
        this.budget = budget;
    }

    static Module load(RIn in, int budget) throws IOException {
        Loader l = new Loader(in, budget);
        byte[] h = new byte[64];
        int n = in.read(h, 0, 64);
        String a = Str.ascii(h, 0, 17);
        try {
            if (n >= 60 && a.startsWith("Extended Module:")) l.xm();
            else if (n >= 60 && h[0] == 'I' && h[1] == 'M' && h[2] == 'P' && h[3] == 'M') l.it();
            else if (n >= 48 && h[44] == 'S' && h[45] == 'C' && h[46] == 'R' && h[47] == 'M') l.s3m();
            else l.mod();
        } catch (IOException e) {
            // broken file, still good if there is a sample
            boolean any = false;
            for (int i = 1; i < l.m.smp.size(); i++)
                if (l.m.smp(i) != null && !l.m.smp(i).empty()) any = true;
            if (!any) throw e;
            l.m.message = "File is damaged: " + e.getMessage();
        }
        for (int i = 1; i < l.m.ins.size(); i++)
            if (l.m.ins(i) != null) {
                l.m.ins(i).vol.check();
                l.m.ins(i).pan.check();
            }
        for (int i = 1; i < l.m.smp.size(); i++) {
            Smp s = l.m.smp(i);
            if (s != null) {
                s.trim();
                s.fix();
            }
        }
        return l.m;
    }

    private boolean wide(int len, boolean is16) {
        if (!is16) {
            budget -= len;
            return false;
        }
        if (budget < len * 2) {
            budget -= len;
            return false;
        }
        budget -= len * 2;
        return true;
    }

    // ModPlug ADPCM
    private void adpcm(Smp s, int len) throws IOException {
        byte[] t = in.bytes(16);
        s.alloc(len, false);
        budget -= len;
        int x = 0;
        for (int i = 0; i < len; i += 2) {
            int b = in.u8();
            s.d8[i] = (byte) (x += t[b & 15]);
            if (i + 1 < len) s.d8[i + 1] = (byte) (x += t[b >> 4]);
        }
    }

    private void pcm(Smp s, int len, boolean is16, boolean signed, boolean delta) throws IOException {
        long left = in.size() - in.pos();
        int bytes = is16 ? len * 2 : len;
        if (bytes > left) len = (int) (is16 ? left / 2 : left);
        if (len < 0) len = 0;
        s.alloc(len, wide(len, is16));
        int x = 0, v;
        if (!is16) {
            if (!delta && signed) {
                in.full(s.d8, 0, len);
                return;
            }
            for (int i = 0; i < len; i++) {
                v = in.u8();
                if (delta) {
                    x += v;
                    v = x;
                }
                s.d8[i] = (byte) (signed ? v : v - 128);
            }
        } else {
            for (int i = 0; i < len; i++) {
                v = in.le16();
                if (delta) {
                    x += v;
                    v = x;
                }
                if (!signed) v -= 32768;
                if (s.d16 != null) s.d16[i] = (short) v;
                else s.d8[i] = (byte) (v >> 8);
            }
        }
    }

    private void mod() throws IOException {
        if (in.size() < 1084) throw new IOException("Unknown module format");
        in.seek(1080);
        byte[] t = in.bytes(4);
        String tag = Str.ascii(t, 0, 4);
        int ch = 0;
        boolean flt8 = false;
        if (tag.equals("M.K.") || tag.equals("M!K!") || tag.equals("FLT4") || tag.equals("M&K!")
                || tag.equals("N.T.") || tag.equals("NSMS") || tag.equals("LARD") || tag.equals("PATT"))
            ch = 4;
        else if (tag.equals("FLT8")) {
            ch = 8;
            flt8 = true;
        } else if (tag.equals("OCTA") || tag.equals("OKTA") || tag.equals("CD81")) ch = 8;
        else if (tag.endsWith("CHN")) ch = t[0] - '0';
        else if (tag.endsWith("CH") || tag.endsWith("CN")) ch = Str.num(tag.substring(0, 2), 0);
        else if (tag.startsWith("TDZ")) ch = t[3] - '0';
        // 31 samples, or 15 in old Soundtracker files, which have no tag
        int ns = 31;
        if (ch < 1 || ch > 32) {
            ns = 15;
            ch = 4;
            in.seek(20);
            long need = 600;
            for (int i = 0; i < 15; i++) {
                byte[] h = in.bytes(30);
                need += ((h[22] & 255) << 8 | h[23] & 255) * 2;
                if ((h[25] & 255) > 64 || (h[24] & 255) != 0) throw new IOException("Unknown module format");
            }
            int len = in.u8(), hi = 0;
            in.u8();
            for (int i = 0; i < 128; i++) hi = Math.max(hi, in.u8());
            need += (hi + 1) * 1024;
            if (len == 0 || len > 128 || hi > 63 || Math.abs(need - in.size()) > 2048 + in.size() / 8)
                throw new IOException("Unknown module format");
        }
        m.type = Module.MOD;
        m.linear = false;
        m.channels = ch;
        in.seek(0);
        m.title = in.str(20);
        int[] lens = new int[ns + 1];
        for (int i = 1; i <= ns; i++) {
            Smp s = new Smp();
            s.name = in.str(22);
            lens[i] = in.be16() * 2;
            int f = in.u8() & 15;
            s.fine = (f > 7 ? f - 16 : f) * 16;
            s.vol = Math.min(64, in.u8());
            s.loopStart = in.be16() * 2;
            int ll = in.be16() * 2;
            if (ns == 15) s.loopStart >>= 1;
            if (s.loopStart + ll > lens[i] && s.loopStart / 2 + ll <= lens[i]) s.loopStart /= 2;
            s.loopEnd = Math.min(lens[i], s.loopStart + ll);
            s.loop = ll > 2 ? 1 : 0;
            m.smp.addElement(s);
            m.ins.addElement(Ins.single(i, s.name));
        }
        m.nOrders = Math.min(128, in.u8());
        m.restart = in.u8();
        if (m.restart >= m.nOrders) m.restart = 0;
        int np = 0;
        for (int i = 0; i < 128; i++) {
            m.orders[i] = in.u8();
            np = Math.max(np, m.orders[i] + 1);
        }
        if (ns == 31) in.skip(4);
        if (flt8) np = (np + 1 | 1) - 1;
        long total = 0;
        for (int i = 1; i <= ns; i++) total += lens[i];
        // .WOW from Grave Composer: says M.K. but has 8 channels
        boolean wow = ch == 4 && ns == 31;
        for (int i = 1; i <= ns; i++)
            if (lens[i] > 0 && (m.smp(i).vol != 64 || m.smp(i).fine != 0 || m.smp(i).loop != 0)) wow = false;
        if (wow && in.size() == 1084 + np * 2048L + total) m.channels = ch = 8;
        long room = (in.size() - in.pos() - total) / (ch * 256);
        if (room < np && room > 0 && np > 128) np = (int) room;
        m.pat = new byte[np][];
        m.rows = new int[np];
        m.amigaLimits = ch == 4;
        byte[] raw = new byte[256 * (flt8 ? 4 : ch)];
        for (int p = 0; p < np; p++) {
            m.rows[p] = 64;
            byte[] d = new byte[64 * ch * 5];
            for (int half = 0; half < (flt8 ? 2 : 1); half++) {
                if (in.read(raw, 0, raw.length) != raw.length) break;
                int c4 = flt8 ? 4 : ch;
                for (int r = 0; r < 64; r++)
                    for (int c = 0; c < c4; c++) {
                        int q = (r * c4 + c) * 4, o = (r * ch + c + half * 4) * 5;
                        int per = (raw[q] & 15) << 8 | raw[q + 1] & 255;
                        d[o] = (byte) note(per);
                        if (per != 0 && (per < 113 || per > 856)) m.amigaLimits = false;
                        d[o + 1] = (byte) (raw[q] & 0xF0 | (raw[q + 2] & 0xF0) >> 4);
                        d[o + 3] = (byte) (raw[q + 2] & 15);
                        d[o + 4] = raw[q + 3];
                    }
            }
            m.pat[p] = d;
            if (flt8) {
                p++;
                if (p < np) m.rows[p] = 64;
            }
        }
        if (flt8)
            for (int i = 0; i < 128; i++) m.orders[i] &= ~1;
        for (int c = 0; c < ch; c++) m.pan[c] = (c & 3) == 0 || (c & 3) == 3 ? 0 : 255;
        for (int i = 1; i <= ns; i++) {
            Smp s = m.smp(i);
            if (lens[i] == 0) continue;
            long at = in.pos();
            byte[] h = new byte[5];
            if (in.read(h, 0, 5) == 5 && h[0] == 'A' && h[1] == 'D' && h[2] == 'P' && h[3] == 'C'
                    && h[4] == 'M') {
                adpcm(s, lens[i]);
                continue;
            }
            in.seek(at);
            pcm(s, lens[i], false, true, false);
        }
    }

    static int note(int per) {
        if (per == 0) return 0;
        // C-4 is 428
        double n = 48 + 12 * Tab.log2(428.0 / per);
        int k = (int) (n + 0.5) + 1;
        return k < 1 ? 1 : k > 119 ? 119 : k;
    }

    private void s3m() throws IOException {
        m.type = Module.S3M;
        m.linear = false;
        in.seek(0);
        m.title = in.str(28);
        in.seek(32);
        int no = in.le16(), ni = in.le16(), np = in.le16(), flags = in.le16(), cwt = in.le16(),
            ffi = in.le16();
        in.skip(4);
        m.fastSlides = (flags & 64) != 0 || cwt == 0x1300;
        m.gvol = Math.min(64, in.u8());
        m.speed = Math.max(1, in.u8());
        m.bpm = Math.max(33, in.u8());
        int mv = in.u8();
        m.stereo = (mv & 128) != 0;
        m.mixVol = Math.max(16, mv & 127);
        in.u8();
        boolean dp = in.u8() == 252;
        in.seek(64);
        int[] cs = new int[32], mapc = new int[32];
        int nc = 0;
        for (int i = 0; i < 32; i++) {
            cs[i] = in.u8();
            mapc[i] = -1;
            if (cs[i] < 16) {
                m.pan[nc] = m.stereo ? (cs[i] < 8 ? 51 : 204) : 128;
                mapc[i] = nc++;
            }
        }
        if (nc == 0) throw new IOException("No sample channels in this S3M");
        m.nOrders = 0;
        for (int i = 0; i < no; i++) {
            int o = in.u8();
            if (o != 254 && m.nOrders < 256) m.orders[m.nOrders++] = o;
        }
        while (m.nOrders > 1 && m.orders[m.nOrders - 1] == 255) m.nOrders--;
        int[] ip = new int[ni], pp = new int[np];
        for (int i = 0; i < ni; i++) ip[i] = in.le16() * 16;
        for (int i = 0; i < np; i++) pp[i] = in.le16() * 16;
        if (dp)
            for (int i = 0; i < 32; i++) {
                int v = in.u8();
                if ((v & 32) != 0 && mapc[i] >= 0) m.pan[mapc[i]] = (v & 15) * 17;
            }
        m.pat = new byte[Math.max(1, np)][];
        m.rows = new int[Math.max(1, np)];
        int used = 1;
        for (int p = 0; p < np; p++) {
            m.rows[p] = 64;
            if (pp[p] == 0) continue;
            in.seek(pp[p] + 2);
            byte[] d = new byte[64 * nc * 5];
            for (int r = 0; r < 64;) {
                int b = in.read();
                if (b < 0) break;
                if (b == 0) {
                    r++;
                    continue;
                }
                int c = mapc[b & 31], o = (r * nc + c) * 5;
                if ((b & 32) != 0) {
                    int n = in.u8(), i = in.u8();
                    if (c >= 0) {
                        d[o] = (byte) (n == 255 ? 0 : n == 254 ? Module.CUT : (n >> 4) * 12 + (n & 15) + 1);
                        d[o + 1] = (byte) i;
                    }
                }
                if ((b & 64) != 0) {
                    int v = in.u8();
                    if (c >= 0 && v <= 64) d[o + 2] = (byte) (v + 16);
                }
                if ((b & 128) != 0) {
                    int f = in.u8(), x = in.u8();
                    if (c >= 0 && f > 0 && f < 27) {
                        d[o + 3] = (byte) (f + 64);
                        d[o + 4] = (byte) x;
                    }
                }
                if (c >= used) used = c + 1;
            }
            m.pat[p] = d;
        }
        m.channels = nc;
        if (used < nc) m.setChannels(used);
        for (int i = 0; i < ni; i++) {
            Smp s = new Smp();
            in.seek(ip[i]);
            int t = in.u8();
            in.skip(12);
            int hi = in.u8(), seg = hi << 16 | in.le16();
            int len = in.le32();
            s.loopStart = in.le32();
            s.loopEnd = in.le32();
            s.vol = Math.min(64, in.u8());
            in.u8();
            int pack = in.u8(), fl = in.u8();
            int c2 = in.le32();
            in.skip(12);
            s.name = in.str(28);
            s.setC5(c2);
            s.loop = fl & 1;
            m.smp.addElement(s);
            m.ins.addElement(Ins.single(i + 1, s.name));
            if (t == 1 && len > 0 && seg > 0) {
                in.seek(seg * 16L);
                if (pack == 4) {
                    adpcm(s, len);
                    continue;
                }
                pcm(s, Math.min(len, 4000000), (fl & 4) != 0, ffi == 1, false);
            }
        }
    }

    private void xm() throws IOException {
        m.type = Module.XM;
        in.seek(17);
        m.title = in.str(20);
        in.skip(21);
        int ver = in.le16();
        long base = in.pos();
        int hs = in.le32();
        m.nOrders = Math.min(256, in.le16());
        m.restart = in.le16();
        if (m.restart >= m.nOrders) m.restart = 0;
        m.channels = in.le16();
        int np = in.le16(), ni = in.le16();
        m.linear = (in.le16() & 1) != 0;
        m.speed = Math.max(1, in.le16());
        m.bpm = Math.max(32, in.le16());
        if (m.channels < 1 || m.channels > 64) throw new IOException("Bad channel count");
        for (int i = 0; i < 256; i++) m.orders[i] = in.read();
        in.seek(base + hs);
        if (ver < 0x0104) throw new IOException("XM version " + Str.hex(ver, 4) + " is not supported");
        m.pat = new byte[Math.max(1, np)][];
        m.rows = new int[Math.max(1, np)];
        m.rows[0] = 64;
        for (int p = 0; p < np; p++) {
            long b = in.pos();
            int hl = in.le32();
            in.u8();
            m.rows[p] = Math.max(1, Math.min(256, in.le16()));
            int size = in.le16();
            in.seek(b + hl);
            if (size == 0) continue;
            byte[] d = new byte[m.rows[p] * m.channels * 5];
            long end = in.pos() + size;
            for (int o = 0; o < d.length && in.pos() < end; o += 5) {
                int k = in.u8();
                if ((k & 128) != 0) {
                    for (int j = 0; j < 5; j++)
                        if ((k & 1 << j) != 0) d[o + j] = (byte) in.u8();
                } else {
                    d[o] = (byte) k;
                    for (int j = 1; j < 5; j++) d[o + j] = (byte) in.u8();
                }
                if (d[o] == 97) d[o] = Module.OFF;
                else if ((d[o] & 255) > 97) d[o] = 0;
            }
            m.pat[p] = d;
            in.seek(end);
        }
        for (int i = 0; i < ni && !in.eof(); i++) {
            long b = in.pos();
            int hl = in.le32();
            Ins n = new Ins();
            n.name = in.str(22);
            in.u8();
            int ns = in.le16();
            m.ins.addElement(n);
            if (ns == 0 || hl < 33) {
                in.seek(b + Math.max(29, hl));
                continue;
            }
            int sh = in.le32(), first = m.smp.size();
            int[] map = new int[96];
            for (int k = 0; k < 96; k++) map[k] = in.u8();
            for (int k = 0; k < 120; k++) {
                int q = map[Math.min(95, k)];
                n.map[k] = (short) (q < ns ? first + q : 0);
            }
            for (int e = 0; e < 2; e++) {
                Env v = e == 0 ? n.vol : n.pan;
                for (int k = 0; k < 12; k++) {
                    v.x[k] = in.le16();
                    v.y[k] = in.le16();
                }
            }
            n.vol.n = Math.min(12, in.u8());
            n.pan.n = Math.min(12, in.u8());
            for (int e = 0; e < 2; e++) {
                Env v = e == 0 ? n.vol : n.pan;
                v.susB = v.susE = Math.min(11, in.u8());
                v.loopB = Math.min(11, in.u8());
                v.loopE = Math.min(11, in.u8());
            }
            for (int e = 0; e < 2; e++) {
                Env v = e == 0 ? n.vol : n.pan;
                int f = in.u8();
                v.on = (f & 1) != 0 && v.n > 0;
                v.sus = (f & 2) != 0;
                v.loop = (f & 4) != 0;
            }
            int vt = in.u8(), vs = in.u8(), vd = in.u8(), vr = in.u8();
            n.fade = in.le16() * 2;
            in.seek(b + hl);
            int[] len = new int[ns], ty = new int[ns], pk = new int[ns];
            for (int k = 0; k < ns; k++) {
                long sb = in.pos();
                Smp s = new Smp();
                len[k] = in.le32();
                s.loopStart = in.le32();
                s.loopEnd = s.loopStart + in.le32();
                s.vol = Math.min(64, in.u8());
                s.fine = (byte) in.u8();
                ty[k] = in.u8();
                s.pan = in.u8();
                s.rel = (byte) in.u8();
                pk[k] = in.u8();
                s.name = in.str(22);
                s.loop = ty[k] & 3;
                if (s.loop == 3) s.loop = 2;
                if ((ty[k] & 16) != 0) {
                    len[k] >>= 1;
                    s.loopStart >>= 1;
                    s.loopEnd >>= 1;
                }
                s.vibType = vt;
                s.vibSweep = vs;
                s.vibDepth = vd;
                s.vibRate = vr;
                m.smp.addElement(s);
                in.seek(sb + sh);
            }
            for (int k = 0; k < ns; k++) {
                Smp s = m.smp(first + k);
                long sb = in.pos();
                if (pk[k] == 0xAD && (ty[k] & 16) == 0 && len[k] > 0) {
                    adpcm(s, len[k]);
                    in.seek(sb + 16 + (len[k] + 1) / 2);
                    continue;
                }
                if (len[k] > 0) pcm(s, len[k], (ty[k] & 16) != 0, true, true);
                in.seek(sb + ((ty[k] & 16) != 0 ? len[k] * 2L : len[k]));
            }
        }
    }

    private void it() throws IOException {
        m.type = Module.IT;
        in.seek(4);
        m.title = in.str(26);
        in.skip(2);
        int no = in.le16(), ni = in.le16(), ns = in.le16(), np = in.le16();
        in.le16();
        int cmwt = in.le16(), flags = in.le16(), special = in.le16();
        m.gvol = Math.min(128, in.u8());
        m.mixVol = Math.max(16, in.u8());
        m.speed = Math.max(1, in.u8());
        m.bpm = Math.max(32, in.u8());
        in.skip(2);
        int ml = in.le16(), mo = in.le32();
        m.linear = (flags & 8) != 0;
        m.itOldFx = (flags & 16) != 0;
        m.itCompatG = (flags & 32) != 0;
        m.stereo = (flags & 1) != 0;
        boolean useIns = (flags & 4) != 0;
        in.seek(64);
        int[] cp = new int[64];
        for (int i = 0; i < 64; i++) {
            int v = cp[i] = in.u8();
            m.pan[i] = (v & 127) <= 64 && m.stereo ? Math.min(255, (v & 127) * 4) : 128;
        }
        for (int i = 0; i < 64; i++) {
            m.chVol[i] = in.u8();
            if ((cp[i] & 128) != 0) m.chVol[i] = 0;
        }
        m.nOrders = 0;
        for (int i = 0; i < no; i++) {
            int o = in.u8();
            if (o != 254 && m.nOrders < 256) m.orders[m.nOrders++] = o;
        }
        while (m.nOrders > 1 && m.orders[m.nOrders - 1] == 255) m.nOrders--;
        int[] ip = new int[ni], sp = new int[ns], pp = new int[np];
        for (int i = 0; i < ni; i++) ip[i] = in.le32();
        for (int i = 0; i < ns; i++) sp[i] = in.le32();
        for (int i = 0; i < np; i++) pp[i] = in.le32();
        if ((special & 1) != 0 && ml > 0 && ml < 8000) {
            in.seek(mo);
            m.message = in.str(ml);
        }
        if (useIns)
            for (int i = 0; i < ni; i++) {
                in.seek(ip[i]);
                m.ins.addElement(cmwt >= 0x200 ? itIns() : itOldIns());
            }
        itPatterns(pp);
        for (int i = 0; i < ns; i++) {
            Smp s = itSample(sp[i]);
            m.smp.addElement(s);
            if (!useIns) m.ins.addElement(Ins.single(i + 1, s.name));
        }
    }

    private Ins itIns() throws IOException {
        Ins n = new Ins();
        in.skip(17);
        n.nna = in.u8();
        n.dct = in.u8();
        n.dca = in.u8();
        n.fade = in.le16() * 64;
        in.skip(2);
        n.gvol = Math.min(128, in.u8());
        int dp = in.u8();
        n.defPan = (dp & 128) == 0 ? Math.min(255, dp * 4) : -1;
        in.skip(6);
        n.name = in.str(26);
        in.skip(6);
        itMap(n);
        n.vol = itEnv(0);
        n.pan = itEnv(32);
        n.pitch = itEnv(32);
        return n;
    }

    private void itMap(Ins n) throws IOException {
        n.trans = new byte[120];
        boolean same = true;
        for (int k = 0; k < 120; k++) {
            int t = in.u8();
            n.trans[k] = (byte) t;
            n.map[k] = (short) in.u8();
            if (t != k) same = false;
        }
        if (same) n.trans = null;
    }

    private Env itEnv(int add) throws IOException {
        Env e = new Env();
        int f = in.u8();
        e.n = Math.min(25, in.u8());
        e.loopB = Math.min(24, in.u8());
        e.loopE = Math.min(24, in.u8());
        e.susB = Math.min(24, in.u8());
        e.susE = Math.min(24, in.u8());
        for (int i = 0; i < 25; i++) {
            e.y[i] = (byte) in.u8() + add;
            e.x[i] = in.le16();
        }
        in.u8();
        e.on = (f & 1) != 0 && e.n > 0;
        e.loop = (f & 2) != 0;
        e.sus = (f & 4) != 0;
        if ((f & 128) != 0 && add != 0) e.on = false; // filter, not supported
        return e;
    }

    private Ins itOldIns() throws IOException {
        Ins n = new Ins();
        in.skip(17);
        int f = in.u8();
        Env v = n.vol;
        v.loopB = Math.min(24, in.u8());
        v.loopE = Math.min(24, in.u8());
        v.susB = Math.min(24, in.u8());
        v.susE = Math.min(24, in.u8());
        in.skip(2);
        n.fade = in.le16() * 128;
        n.nna = in.u8();
        n.dct = in.u8() != 0 ? 1 : 0;
        in.skip(4);
        n.name = in.str(26);
        in.skip(6);
        itMap(n);
        in.skip(200);
        for (int i = 0; i < 25; i++) {
            int x = in.u8(), y = in.u8();
            if (x != 255 && v.n == i) {
                v.x[i] = x;
                v.y[i] = y;
                v.n = i + 1;
            }
        }
        v.on = (f & 1) != 0 && v.n > 0;
        v.loop = (f & 2) != 0;
        v.sus = (f & 4) != 0;
        return n;
    }

    private void itPatterns(int[] pp) throws IOException {
        int np = pp.length, nc = 1;
        byte[][] raw = new byte[Math.max(1, np)][];
        m.pat = new byte[Math.max(1, np)][];
        m.rows = new int[Math.max(1, np)];
        m.rows[0] = 64;
        // first pass only counts the channels
        for (int pass = 0; pass < 2; pass++) {
            for (int p = 0; p < np; p++) {
                if (pass == 0) {
                    m.rows[p] = 64;
                    if (pp[p] == 0) continue;
                    in.seek(pp[p]);
                    int len = in.le16();
                    m.rows[p] = Math.max(1, Math.min(256, in.le16()));
                    in.skip(4);
                    raw[p] = new byte[len];
                    in.read(raw[p], 0, len);
                }
                if (raw[p] == null) continue;
                byte[] q = raw[p], d = pass == 1 ? new byte[m.rows[p] * nc * 5] : null;
                byte[] mask = new byte[64], lv = new byte[256];
                int i = 0;
                for (int r = 0; r < m.rows[p] && i < q.length;) {
                    int b = q[i++] & 255;
                    if (b == 0) {
                        r++;
                        continue;
                    }
                    int c = b - 1 & 63;
                    if ((b & 128) != 0 && i < q.length) mask[c] = q[i++];
                    int k = mask[c];
                    if (i + 5 > q.length + 4) break;
                    if ((k & 1) != 0 && i < q.length) lv[c * 4] = q[i++];
                    if ((k & 2) != 0 && i < q.length) lv[c * 4 + 1] = q[i++];
                    if ((k & 4) != 0 && i < q.length) lv[c * 4 + 2] = q[i++];
                    int fx = 0, x = 0;
                    if ((k & 8) != 0 && i + 1 < q.length) {
                        lv[c * 4 + 3] = q[i++];
                        fxp[c] = q[i++];
                    }
                    if ((k & 0x88) != 0) {
                        fx = lv[c * 4 + 3] & 255;
                        x = fxp[c] & 255;
                    }
                    if (pass == 0) {
                        if ((k & 0xff) != 0 && c >= nc) nc = c + 1;
                        continue;
                    }
                    if (c >= nc) continue;
                    int o = (r * nc + c) * 5;
                    if ((k & 0x11) != 0) {
                        int n = lv[c * 4] & 255;
                        d[o] = (byte) (n < 120     ? Math.max(1, n - 11)
                                        : n == 255 ? Module.OFF
                                        : n == 254 ? Module.CUT
                                                   : Module.FADE);
                    }
                    if ((k & 0x22) != 0) d[o + 1] = lv[c * 4 + 1];
                    if (fx > 0 && fx < 27) {
                        d[o + 3] = (byte) (fx + 64);
                        d[o + 4] = (byte) x;
                    }
                    if ((k & 0x44) != 0) itVol(d, o, lv[c * 4 + 2] & 255);
                }
                if (pass == 1) {
                    m.pat[p] = d;
                    raw[p] = null;
                }
            }
        }
        m.channels = nc;
    }

    private final byte[] fxp = new byte[64];
    private static final int[] GVOL = {0, 1, 4, 8, 16, 32, 64, 96, 128, 255};

    private static void itVol(byte[] d, int o, int v) {
        int r = 0;
        if (v <= 64) r = v + 16;
        else if (v <= 74) r = 0x90 + v - 65;
        else if (v <= 84) r = 0x80 + v - 75;
        else if (v <= 94) r = 0x70 + v - 85;
        else if (v <= 104) r = 0x60 + v - 95;
        else if (v <= 114) {
            if (d[o + 3] == 0) {
                d[o + 3] = 'E';
                d[o + 4] = (byte) ((v - 105) * 4);
            }
        } else if (v <= 124) {
            if (d[o + 3] == 0) {
                d[o + 3] = 'F';
                d[o + 4] = (byte) ((v - 115) * 4);
            }
        } else if (v >= 128 && v <= 192) {
            if (d[o + 3] == 0) {
                d[o + 3] = 'X';
                d[o + 4] = (byte) Math.min(255, (v - 128) * 4);
            } else r = 0xC0 + (v - 128) * 15 / 64;
        } else if (v >= 193 && v <= 202) {
            if (d[o + 3] == 0) {
                d[o + 3] = 'G';
                d[o + 4] = (byte) GVOL[v - 193];
            } else r = 0xF0 + (GVOL[v - 193] >> 4);
        } else if (v >= 203 && v <= 212) r = 0xB0 + v - 203;
        d[o + 2] = (byte) r;
    }

    private Smp itSample(int at) throws IOException {
        Smp s = new Smp();
        in.seek(at + 17);
        s.gvol = Math.min(64, in.u8());
        int fl = in.u8();
        s.vol = Math.min(64, in.u8());
        s.name = in.str(26);
        int cv = in.u8(), dp = in.u8();
        if ((dp & 128) != 0) s.pan = Math.min(255, (dp & 127) * 4);
        int len = in.le32(), lb = in.le32(), le = in.le32(), c5 = in.le32(), sb = in.le32(), se = in.le32(),
            ptr = in.le32();
        s.vibRate = in.u8();
        s.vibDepth = in.u8();
        s.vibSweep = in.u8();
        s.vibType = in.u8();
        s.setC5(c5);
        if ((fl & 16) != 0) {
            s.loopStart = lb;
            s.loopEnd = le;
            s.loop = (fl & 64) != 0 ? 2 : 1;
        } else if ((fl & 32) != 0) {
            s.loopStart = sb;
            s.loopEnd = se;
            s.loop = (fl & 128) != 0 ? 2 : 1;
        }
        if ((fl & 1) == 0 || len <= 0 || len > 8000000) return s;
        in.seek(ptr);
        boolean w = (fl & 2) != 0;
        if (cv == 0xFF && !w) adpcm(s, len);
        else if ((fl & 8) != 0) itUnpack(s, len, w, (cv & 4) != 0);
        else pcm(s, len, w, (cv & 1) != 0, (cv & 4) != 0);
        return s;
    }

    private int bb, bn;

    private int bits(int n) throws IOException {
        int v = 0, got = 0;
        while (got < n) {
            if (bn == 0) {
                bb = Math.max(0, in.read());
                bn = 8;
            }
            int k = Math.min(n - got, bn);
            v |= (bb & (1 << k) - 1) << got;
            bb >>= k;
            bn -= k;
            got += k;
        }
        return v;
    }

    // IT 2.14 and 2.15
    private void itUnpack(Smp s, int len, boolean w16, boolean v215) throws IOException {
        s.alloc(len, wide(len, w16));
        int blk = w16 ? 0x4000 : 0x8000, top = w16 ? 17 : 9, lowT = 7, done = 0, bitsN = w16 ? 16 : 8;
        while (done < len) {
            int clen = in.le16();
            long end = in.pos() + clen;
            bn = 0;
            int n = Math.min(blk, len - done), width = top, d1 = 0, d2 = 0;
            for (int i = 0; i < n;) {
                if (width < 1 || width > top) throw new IOException("Bad compressed sample");
                int v = bits(width);
                if (width < lowT) {
                    if (v == 1 << width - 1) {
                        v = bits(w16 ? 4 : 3) + 1;
                        width = v < width ? v : v + 1;
                        continue;
                    }
                } else if (width < top) {
                    int border = ((w16 ? 0xFFFF : 0xFF) >> top - width) - (w16 ? 8 : 4);
                    if (v > border && v <= border + (w16 ? 16 : 8)) {
                        v -= border;
                        width = v < width ? v : v + 1;
                        continue;
                    }
                } else if ((v & 1 << top - 1) != 0) {
                    width = (v & 255) + 1;
                    continue;
                }
                int sh = 32 - Math.min(width, bitsN);
                v = v << sh >> sh;
                d1 += v;
                d2 += d1;
                int o = v215 ? d2 : d1;
                if (w16) {
                    if (s.d16 != null) s.d16[done + i] = (short) o;
                    else s.d8[done + i] = (byte) (o >> 8);
                } else s.d8[done + i] = (byte) o;
                i++;
            }
            done += n;
            in.seek(end);
        }
    }
}
