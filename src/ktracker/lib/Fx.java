package ktracker.lib;

public final class Fx {
    private static final int[] SIN = new int[1025];

    static {
        for (int i = 0; i <= 1024; i++) SIN[i] = (int) (Math.sin(i * Math.PI / 2048.0) * 65536.0 + 0.5);
    }

    private Fx() {}

    public static int mul(int a, int b) { return (int) (((long) a * b) >> 16); }

    // 4096 is a full turn
    public static int sin(int a) {
        a &= 4095;
        if (a < 1024) return SIN[a];
        if (a < 2048) return SIN[2048 - a];
        if (a < 3072) return -SIN[a - 2048];
        return -SIN[4096 - a];
    }

    public static int cos(int a) { return sin(a + 1024); }

    public static int isqrt(long v) {
        long r = 0, b = 1L << 62;
        while (b > v) b >>= 2;
        while (b != 0) {
            if (v >= r + b) {
                v -= r + b;
                r = (r >> 1) + b;
            } else r >>= 1;
            b >>= 2;
        }
        return (int) r;
    }
}
