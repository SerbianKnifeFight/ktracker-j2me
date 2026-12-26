package ktracker.lib;

// AAC-LC with long blocks only, enough for a ringtone
public final class AacEnc {
    private static final int[] RATES = {
            96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000};
    private final int rate, ch, sri, budget;
    private final int[] edge;
    private final short[][] prev;
    private final int[] win = new int[1024], z = new int[2048], re = new int[512], im = new int[512],
                        spec = new int[1024], lg = new int[1024], q = new int[1024];
    private final int[] cosT = new int[512], sinT = new int[512];
    private final int[] off, sf, book;
    private static int[] LOG, EXP;
    private byte[] out = new byte[4096];
    private int op, acc, nb;
    private boolean primed;
    private int reserve;

    public AacEnc(int rate, int ch, int kbps) {
        this.rate = rate;
        this.ch = ch;
        int k = 0;
        while (RATES[k] != rate) k++;
        sri = k;
        String s = rate >= 44100 ? AacTab.B48
                : rate == 32000  ? AacTab.B32
                : rate >= 22050  ? AacTab.B24
                : rate >= 11025  ? AacTab.B16
                                 : AacTab.B8;
        edge = new int[s.length()];
        for (int i = 0; i < edge.length; i++) edge[i] = s.charAt(i);
        off = new int[edge.length];
        sf = new int[edge.length];
        book = new int[edge.length];
        budget = (int) ((long) kbps * 1000 * 1024 / rate) / ch;
        prev = new short[ch][1024];
        for (int i = 0; i < 1024; i++) win[i] = (int) (Math.sin((i + 0.5) * Math.PI / 2048) * 65536);
        for (int i = 0; i < 512; i++) {
            double a = Math.PI * (4 * i + 1) / 4096;
            cosT[i] = (int) (Math.cos(a) * 65536);
            sinT[i] = (int) (Math.sin(a) * 65536);
        }
        if (LOG == null) {
            LOG = new int[257];
            EXP = new int[1025];
            for (int i = 0; i <= 256; i++) LOG[i] = (int) (log2(1 + i / 256.0) * 4096 + 0.5);
            for (int i = 0; i <= 1024; i++) {
                double t = i / 1024.0, p = 1, x = 1;
                t *= 0.6931471805599453;
                for (int j = 1; j < 10; j++) {
                    p *= t / j;
                    x += p;
                }
                EXP[i] = (int) (x * 65536 + 0.5);
            }
        }
    }

    private static double log2(double v) {
        double y = (v - 1) / (v + 1), y2 = y * y, t = y, s = 0;
        for (int i = 1; i < 30; i += 2) {
            s += t / i;
            t *= y2;
        }
        return 2 * s / 0.6931471805599453;
    }

    public byte[] config() {
        int c = 2 << 11 | sri << 7 | ch << 3;
        return new byte[] {(byte) (c >> 8), (byte) c};
    }

    public byte[] data() { return out; }

    private void put(int v, int n) {
        if (n > 16) {
            put(v >>> 16, n - 16);
            n = 16;
        }
        acc = acc << n | v & (1 << n) - 1;
        nb += n;
        while (nb >= 8) {
            if (op == out.length) {
                byte[] b = new byte[op * 2];
                System.arraycopy(out, 0, b, 0, op);
                out = b;
            }
            out[op++] = (byte) (acc >> nb - 8);
            nb -= 8;
        }
    }

    public int encode(byte[] pcm) {
        op = acc = nb = 0;
        if (primed) put(ch - 1, 3);
        if (primed) put(0, 4);
        if (primed && ch == 2) put(0, 1);
        for (int c = 0; c < ch; c++) {
            short[] p = prev[c];
            for (int i = 0; i < 1024; i++) {
                int o = (i * ch + c) * 2, s = (short) (pcm[o] & 255 | pcm[o + 1] << 8);
                z[i] = p[i] * win[i] >> 14;
                z[1024 + i] = s * win[1023 - i] >> 14;
                p[i] = (short) s;
            }
            if (primed) {
                mdct();
                channel();
            }
        }
        if (!primed) {
            primed = true;
            return 0;
        }
        put(7, 3);
        while (nb != 0) put(0, 1);
        return op;
    }

    private void mdct() {
        int[] u = spec;
        // MDCT with a 512 point FFT
        for (int i = 0; i < 512; i++) {
            u[i] = -z[1535 - i] - z[1536 + i];
            u[512 + i] = z[i] - z[1023 - i];
        }
        for (int i = 0; i < 512; i++) {
            int a = u[2 * i], b = u[1023 - 2 * i], c = cosT[i], s = sinT[i], r = rev(i);
            re[r] = (int) ((long) a * c + (long) b * s >> 16);
            im[r] = (int) ((long) b * c - (long) a * s >> 16);
        }
        for (int n = 2; n <= 512; n <<= 1) {
            int h = n >> 1, st = 4096 / n;
            for (int k = 0; k < h; k++) {
                int c = Fx.cos(k * st), s = Fx.sin(k * st);
                for (int i = k; i < 512; i += n) {
                    int j = i + h, xr, xi;
                    if (k == 0) {
                        xr = re[j];
                        xi = im[j];
                    } else {
                        xr = (int) ((long) re[j] * c + (long) im[j] * s >> 16);
                        xi = (int) ((long) im[j] * c - (long) re[j] * s >> 16);
                    }
                    re[j] = re[i] - xr;
                    im[j] = im[i] - xi;
                    re[i] += xr;
                    im[i] += xi;
                }
            }
        }
        for (int k = 0; k < 512; k++) {
            int c = cosT[k], s = sinT[k];
            spec[2 * k] = (int) ((long) re[k] * c + (long) im[k] * s >> 16);
            spec[1023 - 2 * k] = -(int) ((long) im[k] * c - (long) re[k] * s >> 16);
        }
    }

    private static int rev(int i) {
        int r = 0;
        for (int k = 0; k < 9; k++) {
            r = r << 1 | i & 1;
            i >>= 1;
        }
        return r;
    }

    private static int lg2(int x) {
        if (x <= 0) return -40960;
        int e = 0, v = x;
        while (v >= 512) {
            v >>= 1;
            e++;
        }
        while (v < 256) {
            v <<= 1;
            e--;
        }
        return (e + 8 << 12) + LOG[v - 256];
    }

    private int quant(int base, int nb) {
        int bits = 0, last = -1;
        for (int b = 0; b < nb; b++) {
            int s = Math.max(1, Math.min(255, base + off[b])), sub = (s - 100) * 768, max = 0;
            sf[b] = s;
            for (int i = edge[b]; i < edge[b + 1]; i++) {
                int y = lg[i] - sub, v = 0;
                if (y > -3073) {
                    int e = y >> 12, f = y & 4095, m = EXP[f >> 2];
                    if (e > 13) v = 9999;
                    else v = (e >= 0 ? m << e : m >> -e) + 26568 >> 16;
                }
                q[i] = v;
                if (v > max) max = v;
            }
            if (max > 8191) return 1 << 24;
            int k = max == 0    ? 0
                    : max == 1  ? 1
                    : max == 2  ? 3
                    : max <= 4  ? 5
                    : max <= 7  ? 7
                    : max <= 12 ? 9
                                : 11,
                c = 0;
            if (k > 0) {
                c = count(k, b);
                if (k < 11) {
                    int d = count(k + 1, b);
                    if (d < c) {
                        c = d;
                        k++;
                    }
                }
            }
            book[b] = k;
            bits += c;
            if (k != last) bits += 9;
            last = k;
            if (k > 0) bits += 3;
        }
        return bits;
    }

    private int idx(int k, int i, boolean sign) {
        int a = q[i], b = q[i + 1];
        if (sign) {
            if (spec[i] < 0) a = -a;
            if (spec[i + 1] < 0) b = -b;
        }
        switch (k) {
            case 1:
            case 2: {
                int c = q[i + 2], d = q[i + 3];
                if (spec[i + 2] < 0) c = -c;
                if (spec[i + 3] < 0) d = -d;
                return 27 * a + 9 * b + 3 * c + d + 40;
            }
            case 3:
            case 4: return 27 * a + 9 * b + 3 * q[i + 2] + q[i + 3];
            case 5:
            case 6: return 9 * a + b + 40;
            case 7:
            case 8: return 8 * a + b;
            case 9:
            case 10: return 13 * a + b;
            default: return 17 * Math.min(16, a) + Math.min(16, b);
        }
    }

    private int count(int k, int b) {
        int n = 0, st = AacTab.START[k], w = k < 5 ? 4 : 2;
        boolean sg = k < 3 || k == 5 || k == 6;
        for (int i = edge[b]; i < edge[b + 1]; i += w) {
            n += AacTab.BITS.charAt(st + idx(k, i, sg));
            if (!sg)
                for (int j = 0; j < w; j++)
                    if (q[i + j] != 0) n++;
            if (k == 11)
                for (int j = 0; j < 2; j++) {
                    int v = q[i + j];
                    if (v > 15) {
                        int e = 4;
                        while (v >> e + 1 != 0) e++;
                        n += 2 * e - 3;
                    }
                }
        }
        return n;
    }

    private void channel() {
        int nb = edge.length - 1;
        int top = -40960;
        for (int b = 0; b < nb; b++) {
            long e = 0;
            for (int i = edge[b]; i < edge[b + 1]; i++) {
                int x = spec[i] < 0 ? -spec[i] : spec[i];
                lg[i] = (lg2(x) - 4096) * 3 >> 2;
                long y = x >> 4;
                e += y * y;
            }
            int l = lg2(Fx.isqrt(e / (edge[b + 1] - edge[b])));
            off[b] = l;
            top = Math.max(top, l);
        }
        for (int b = 0; b < nb; b++) off[b] = Math.max(-28, (off[b] - top) * 9 / (5 * 4096));
        // smallest step that still fits
        int want = budget + reserve / 2, lo = 60, hi = 255;
        while (lo < hi) {
            int m = lo + hi >> 1;
            if (quant(m, nb) <= want) hi = m;
            else lo = m + 1;
        }
        int got = quant(lo, nb);
        reserve = Math.max(-budget, Math.min(budget * 2, reserve + budget - got));
        int max = nb;
        while (max > 0 && book[max - 1] == 0) max--;
        int g = 100;
        for (int b = 0; b < max; b++)
            if (book[b] != 0) {
                g = sf[b];
                break;
            }
        put(g, 8);
        put(0, 1);
        put(0, 2);
        put(0, 1);
        put(max, 6);
        put(0, 1);
        for (int b = 0; b < max;) {
            int n = 1;
            while (b + n < max && book[b + n] == book[b]) n++;
            put(book[b], 4);
            b += n;
            while (n >= 31) {
                put(31, 5);
                n -= 31;
            }
            put(n, 5);
        }
        for (int b = 0; b < max; b++)
            if (book[b] != 0) {
                int d = Math.max(-60, Math.min(60, sf[b] - g)) + 60, a = AacTab.SF.charAt(d * 2),
                    c = AacTab.SF.charAt(d * 2 + 1);
                put(a << 8 | c >> 8, c & 255);
                g = sf[b];
            }
        put(0, 3);
        for (int b = 0; b < max; b++) {
            int k = book[b], st = AacTab.START[k], w = k < 5 ? 4 : 2;
            if (k == 0) continue;
            boolean sg = k < 3 || k == 5 || k == 6;
            for (int i = edge[b]; i < edge[b + 1]; i += w) {
                int x = st + idx(k, i, sg);
                put(AacTab.CODE.charAt(x), AacTab.BITS.charAt(x));
                if (!sg)
                    for (int j = 0; j < w; j++)
                        if (q[i + j] != 0) put(spec[i + j] < 0 ? 1 : 0, 1);
                if (k == 11)
                    for (int j = 0; j < 2; j++) {
                        int v = q[i + j];
                        if (v > 15) {
                            int e = 4;
                            while (v >> e + 1 != 0) e++;
                            put((1 << e - 3) - 2, e - 3);
                            put(v, e);
                        }
                    }
            }
        }
    }
}
