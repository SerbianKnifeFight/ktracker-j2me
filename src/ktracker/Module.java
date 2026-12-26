package ktracker;

import java.util.Vector;

final class Module {
    // a cell is 5 bytes: note, instrument, volume column, effect, parameter
    // effects 0-35 are numbered like in XM, 65-90 are the letters of S3M and IT
    static final int MOD = 0, S3M = 1, XM = 2, IT = 3;
    static final int OFF = 121, CUT = 122, FADE = 123;
    static final String[] TYPE = {"MOD", "S3M", "XM", "IT"};

    String title = "", message = "";
    int type = XM, channels = 4, speed = 6, bpm = 125, gvol = 64, mixVol = 48, restart;
    int[] orders = new int[256];
    int nOrders = 1;
    byte[][] pat = new byte[1][];
    int[] rows = {64};
    // both start at 1
    Vector ins = new Vector(), smp = new Vector();
    boolean linear = true, itOldFx, itCompatG, amigaLimits, fastSlides, stereo = true;
    int[] pan = new int[64], chVol = new int[64];

    Module() {
        ins.addElement(null);
        smp.addElement(null);
        for (int i = 0; i < 64; i++) {
            pan[i] = 128;
            chVol[i] = 64;
        }
    }

    static Module blank(int ch) {
        Module m = new Module();
        m.title = "untitled";
        m.channels = ch;
        for (int i = 0; i < 64; i++) m.pan[i] = (i & 3) == 0 || (i & 3) == 3 ? 64 : 192;
        return m;
    }

    int nIns() { return ins.size() - 1; }

    int nSmp() { return smp.size() - 1; }

    Ins ins(int i) { return i > 0 && i < ins.size() ? (Ins) ins.elementAt(i) : null; }

    Smp smp(int i) { return i > 0 && i < smp.size() ? (Smp) smp.elementAt(i) : null; }

    int rows(int p) { return p >= 0 && p < rows.length ? rows[p] : 64; }

    byte[] pattern(int p) { return p >= 0 && p < pat.length ? pat[p] : null; }

    byte[] edit(int p) {
        if (p >= pat.length) {
            byte[][] a = new byte[p + 1][];
            int[] r = new int[p + 1];
            System.arraycopy(pat, 0, a, 0, pat.length);
            System.arraycopy(rows, 0, r, 0, rows.length);
            for (int i = rows.length; i <= p; i++) r[i] = 64;
            pat = a;
            rows = r;
        }
        if (pat[p] == null) pat[p] = new byte[rows[p] * channels * 5];
        return pat[p];
    }

    void resize(int p, int nr) {
        byte[] o = edit(p), n = new byte[nr * channels * 5];
        System.arraycopy(o, 0, n, 0, Math.min(o.length, n.length));
        pat[p] = n;
        rows[p] = nr;
    }

    void setChannels(int c) {
        for (int p = 0; p < pat.length; p++) {
            if (pat[p] == null) continue;
            byte[] n = new byte[rows[p] * c * 5];
            int k = Math.min(c, channels) * 5;
            for (int r = 0; r < rows[p]; r++) System.arraycopy(pat[p], r * channels * 5, n, r * c * 5, k);
            pat[p] = n;
        }
        channels = c;
    }

    int addSample(Smp s) {
        smp.addElement(s);
        ins.addElement(Ins.single(nSmp(), s.name));
        return nIns();
    }

    int bytes() {
        int n = 0;
        for (int i = 1; i < smp.size(); i++) {
            Smp s = smp(i);
            if (s != null && !s.empty()) n += s.d16 != null ? s.len * 2 : s.len;
        }
        for (int i = 0; i < pat.length; i++)
            if (pat[i] != null) n += pat[i].length;
        return n;
    }

    void toXM() {
        if (type == S3M || type == IT) {
            for (int p = 0; p < pat.length; p++) {
                byte[] d = pat[p];
                if (d == null) continue;
                for (int i = 0; i < d.length; i += 5) xmFx(d, i);
            }
            for (int i = 1; i < ins.size(); i++)
                if (ins(i) != null) ins(i).trans = null;
        }
        type = XM;
        if (channels > 32) setChannels(32);
        if ((channels & 1) != 0) setChannels(channels + 1);
    }

    private static void xmFx(byte[] d, int i) {
        int f = d[i + 3] & 255, x = d[i + 4] & 255, hi = x >> 4, lo = x & 15;
        if (d[i] == (byte) CUT || d[i] == (byte) FADE) d[i] = OFF;
        if (f < 65) return;
        int nf = 0, nx = x;
        switch (f) {
            case 'A':
                nf = 15;
                nx = Math.min(x, 31);
                break;
            case 'B': nf = 11; break;
            case 'C': nf = 13; break;
            case 'D':
                nf = 10;
                if (lo == 15 && hi != 0) {
                    nf = 14;
                    nx = 0xA0 | hi;
                } else if (hi == 15 && lo != 0) {
                    nf = 14;
                    nx = 0xB0 | lo;
                }
                break;
            case 'E':
                nf = 2;
                if (hi == 15) {
                    nf = 14;
                    nx = 0x20 | lo;
                } else if (hi == 14) {
                    nf = 33;
                    nx = 0x20 | lo;
                }
                break;
            case 'F':
                nf = 1;
                if (hi == 15) {
                    nf = 14;
                    nx = 0x10 | lo;
                } else if (hi == 14) {
                    nf = 33;
                    nx = 0x10 | lo;
                }
                break;
            case 'G': nf = 3; break;
            case 'H': nf = 4; break;
            case 'I': nf = 29; break;
            case 'J': nf = 0; break;
            case 'K': nf = 6; break;
            case 'L': nf = 5; break;
            case 'O': nf = 9; break;
            case 'P':
                nf = 25;
                nx = lo << 4 | hi;
                break;
            case 'Q': nf = 27; break;
            case 'R': nf = 7; break;
            case 'S':
                nf = 14;
                switch (hi) {
                    case 1: nx = 0x30 | lo; break;
                    case 2: nx = 0x50 | lo; break;
                    case 3: nx = 0x40 | lo; break;
                    case 4: nx = 0x70 | lo; break;
                    case 8:
                        nf = 8;
                        nx = lo * 17;
                        break;
                    case 11: nx = 0x60 | lo; break;
                    case 12: nx = 0xC0 | lo; break;
                    case 13: nx = 0xD0 | lo; break;
                    case 14: nx = 0xE0 | lo; break;
                    default: nf = nx = 0;
                }
                break;
            case 'T':
                nf = 15;
                nx = Math.max(32, x);
                break;
            case 'U':
                nf = 4;
                nx = hi << 4 | (lo + 3) / 4;
                break;
            case 'V':
                nf = 16;
                nx = Math.min(64, x);
                break;
            case 'W': nf = 17; break;
            case 'X': nf = 8; break;
            default: nf = nx = 0;
        }
        d[i + 3] = (byte) nf;
        d[i + 4] = (byte) nx;
    }
}
