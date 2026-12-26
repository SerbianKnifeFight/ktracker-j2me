package ktracker;

import java.util.Random;

import ktracker.lib.Fx;

final class Synth {
    static final String[] NAMES = {"Sine", "Triangle", "Saw", "Square", "Pulse 25%", "Pulse 12%", "Organ",
            "Bell", "Soft pad", "Pluck", "Bass pluck", "Kick", "Snare", "Closed hat", "Open hat", "Clap",
            "Tom", "Zap", "Noise"};

    private Synth() {}

    static Smp make(int k) {
        Smp s = k < 9 ? cycle(k) : k < 11 ? pluck(k == 10) : drum(k);
        s.name = NAMES[k];
        s.fix();
        return s;
    }

    private static Smp cycle(int k) {
        Smp s = new Smp();
        int n = k == 8 ? 2048 : 64;
        s.alloc(n, true);
        for (int i = 0; i < n; i++) {
            int a = i * 64 & 4095, v = 0;
            switch (k) {
                case 0: v = Fx.sin(a) >> 1; break;
                case 1: v = a < 1024 ? a * 32 : a < 3072 ? 65536 - a * 32 : a * 32 - 131072; break;
                case 2: v = (a < 2048 ? a : a - 4096) * 15; break;
                case 3: v = a < 2048 ? 24000 : -24000; break;
                case 4: v = a < 1024 ? 27000 : -9000; break;
                case 5: v = a < 512 ? 29000 : -4100; break;
                case 6:
                    v = Fx.sin(a) / 5 + Fx.sin(a * 2) / 7 + Fx.sin(a * 3) / 10 + Fx.sin(a * 4) / 12
                            + Fx.sin(a * 8) / 20;
                    break;
                case 7: v = Fx.sin(a + (Fx.sin(a * 3) >> 7)) >> 1; break;
                case 8: {
                    int b = i * 2;
                    v = (Fx.sin(b * 32) + Fx.sin(b * 33) + Fx.sin(b * 31)) / 7 + Fx.sin(b * 64) / 12
                            + Fx.sin(b * 65) / 14;
                    break;
                }
            }
            s.set(i, v);
        }
        s.loop = 1;
        s.loopStart = 0;
        s.loopEnd = n;
        s.vol = 48;
        s.rel = 12;
        return s;
    }

    private static Smp pluck(boolean bass) {
        Smp s = new Smp();
        // Karplus-Strong
        int p = bass ? 128 : 64, n = bass ? 14000 : 11000;
        s.alloc(n, true);
        int[] d = new int[p];
        Random r = new Random(7);
        int lp = 0;
        for (int i = 0; i < p; i++) {
            int x = (r.nextInt() & 65535) - 32768;
            lp += (x - lp) * (bass ? 5 : 11) >> 4;
            d[i] = lp;
        }
        for (int i = 0, k = 0; i < n; i++) {
            int a = d[k], b = d[k + 1 == p ? 0 : k + 1];
            s.set(i, a);
            d[k] = (a + b >> 1) * (bass ? 1021 : 1018) >> 10;
            if (++k == p) k = 0;
        }
        s.vol = 56;
        s.rel = 12;
        return s;
    }

    private static Smp drum(int k) {
        Smp s = new Smp();
        int[] len = {3600, 3000, 700, 3600, 2600, 4200, 2400, 8000};
        int n = len[k - 11];
        s.alloc(n, true);
        Random r = new Random(k * 31);
        int ph = 0, hp = 0, last = 0;
        for (int i = 0; i < n; i++) {
            int left = (int) ((long) (n - i) * 65536 / n), e = Fx.mul(left, left), e2 = Fx.mul(e, e),
                e4 = Fx.mul(e2, e2);
            int no = (r.nextInt() & 65535) - 32768, v = 0;
            hp = no - last;
            last = no;
            switch (k) {
                case 11:
                    ph += 24 * 4 + (Fx.mul(e4, e4) * 260 >> 14);
                    v = Fx.mul(Fx.sin(ph >> 2), e) >> 1;
                    if (i < 60) v += no * (60 - i) / 150;
                    break;
                case 12:
                    ph += 90 * 4 + (e4 * 60 >> 14);
                    v = (Fx.mul(Fx.sin(ph >> 2), e2) >> 2) + (Fx.mul(no, e2) * 5 >> 3);
                    break;
                case 13: v = Fx.mul(hp, e2) >> 1; break;
                case 14: v = Fx.mul(hp, e) >> 1; break;
                case 15: {
                    int g = i < 900 ? (300 - i % 300) * 218 : e2;
                    v = Fx.mul(no, Math.min(65536, g)) * 3 >> 2;
                    break;
                }
                case 16:
                    ph += 44 * 4 + (e2 * 70 >> 14);
                    v = Fx.mul(Fx.sin(ph >> 2), e) >> 1;
                    break;
                case 17:
                    ph += 60 + (e4 * 900 >> 14);
                    v = Fx.mul((ph & 4095) * 8 - 16384, e);
                    break;
                default:
                    v = no;
                    s.loop = 1;
                    s.loopEnd = n;
            }
            s.set(i, v);
        }
        s.vol = 60;
        return s;
    }
}
