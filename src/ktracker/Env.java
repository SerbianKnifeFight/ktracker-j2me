package ktracker;

final class Env {
    boolean on, sus, loop;
    int n, susB, susE, loopB, loopE;
    int[] x = new int[25], y = new int[25];

    void check() {
        if (n == 0) {
            on = false;
            return;
        }
        int k = n - 1;
        susB = Math.min(susB, k);
        susE = Math.min(susE, k);
        loopB = Math.min(loopB, k);
        loopE = Math.min(loopE, k);
        for (int i = 0; i < n; i++) y[i] = Math.max(0, Math.min(64, y[i]));
        if (loopB > loopE) loop = false;
    }

    int value(int pos) {
        if (n == 0) return 64;
        for (int i = 0; i < n; i++) {
            if (pos <= x[i]) {
                if (pos == x[i] || i == 0) return y[i];
                int d = x[i] - x[i - 1];
                return y[i - 1] + (y[i] - y[i - 1]) * (pos - x[i - 1]) / d;
            }
        }
        return y[n - 1];
    }

    int step(int pos, boolean key, boolean ft2) {
        if (sus && key) {
            pos++;
            if (pos > x[susE]) return x[susB];
            return pos;
        }
        pos++;
        // FT2 jumps as soon as it gets to the loop end, IT plays that point first
        if (loop && (ft2 ? pos >= x[loopE] : pos > x[loopE]) && pos <= x[loopE] + 1) return x[loopB];
        return pos;
    }

    boolean done(int pos) { return n > 0 && pos > x[n - 1] && !loop; }
}
