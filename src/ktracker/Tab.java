package ktracker;

final class Tab {
    // one octave: 2^(i/768) * 2^22
    static final int[] EXP = new int[768];
    static final int[] PT = {1712, 1616, 1524, 1440, 1356, 1280, 1208, 1140, 1076, 1016, 960, 907};
    static final short[] SINE = new short[64];
    static final short[] SQRT = new short[257];

    static {
        for (int i = 0; i < 768; i++) EXP[i] = (int) (pow2(i / 768.0) * 4194304.0 + 0.5);
        for (int i = 0; i < 64; i++) SINE[i] = (short) (Math.sin(i * Math.PI / 32.0) * 255.0);
        for (int i = 0; i <= 256; i++) SQRT[i] = (short) (Math.sqrt(i / 256.0) * 256.0 + 0.5);
    }

    private Tab() {}

    static double pow2(double x) {
        int k = (int) Math.floor(x);
        double f = (x - k) * 0.6931471805599453, t = 1, s = 1;
        for (int i = 1; i < 14; i++) {
            t *= f / i;
            s += t;
        }
        while (k > 0) {
            s *= 2;
            k--;
        }
        while (k < 0) {
            s /= 2;
            k++;
        }
        return s;
    }

    static double log2(double v) {
        int k = 0;
        while (v >= 2) {
            v /= 2;
            k++;
        }
        while (v < 1) {
            v *= 2;
            k--;
        }
        double y = (v - 1) / (v + 1), y2 = y * y, t = y, s = 0;
        for (int i = 1; i < 40; i += 2) {
            s += t / i;
            t *= y2;
        }
        return k + 2 * s / 0.6931471805599453;
    }

    static int wave(int w, int pos) {
        pos &= 63;
        switch (w & 3) {
            case 0: return SINE[pos];
            case 1: return pos < 32 ? -(pos * 8) : 255 - (pos - 32) * 8;
            case 2: return pos < 32 ? 255 : -255;
            default: return ((pos * 1103515245 + 12345) >> 9 & 511) - 255;
        }
    }
}
