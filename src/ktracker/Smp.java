package ktracker;

final class Smp {
    String name = "";
    int len, loopStart, loopEnd;
    int loop;
    int vol = 64, gvol = 64, pan = -1;
    // 1/128 semitones, semitones
    int fine, rel;
    byte[] d8;
    short[] d16;
    int vibType, vibSweep, vibDepth, vibRate;

    boolean empty() { return len <= 0 || d8 == null && d16 == null; }

    // one frame more than needed, because interpolation reads the next one
    void alloc(int n, boolean wide) {
        len = n;
        d8 = wide ? null : new byte[n + 1];
        d16 = wide ? new short[n + 1] : null;
    }

    int get(int i) { return d16 != null ? d16[i] : d8[i] << 8; }

    void set(int i, int v) {
        if (v > 32767) v = 32767;
        else if (v < -32768) v = -32768;
        if (d16 != null) d16[i] = (short) v;
        else d8[i] = (byte) (v >> 8);
    }

    void fix() {
        if (empty()) {
            len = 0;
            loop = 0;
            return;
        }
        if (loopEnd > len) loopEnd = len;
        if (loopStart < 0) loopStart = 0;
        if (loopEnd - loopStart < 2) loop = 0;
        int g = loop == 1 ? get(loopStart) : loop == 2 ? get(loopEnd - 1) : 0;
        if (loop == 0 || loopEnd == len) set(len, g);
    }

    void trim() {
        if (loop == 0 || loopEnd >= len || loopEnd - loopStart < 2) return;
        Smp o = copyHead(loopEnd);
        d8 = o.d8;
        d16 = o.d16;
        len = loopEnd;
    }

    private Smp copyHead(int n) {
        Smp s = new Smp();
        s.alloc(n, d16 != null);
        if (d8 != null) System.arraycopy(d8, 0, s.d8, 0, n);
        else System.arraycopy(d16, 0, s.d16, 0, n);
        return s;
    }

    void setC5(int hz) {
        if (hz <= 0) hz = 8363;
        double l = Tab.log2(hz / 8363.0) * 1536.0;
        int f = (int) (l + (l >= 0 ? 0.5 : -0.5));
        rel = f >= 0 ? f >> 7 : -(-f >> 7);
        fine = f - (rel << 7);
    }

    int c5() { return (int) (8363.0 * Tab.pow2(((rel << 7) + fine) / 1536.0) + 0.5); }

    void to8() {
        if (d16 == null) return;
        byte[] b = new byte[d16.length];
        for (int i = 0; i < b.length; i++) b[i] = (byte) (d16[i] >> 8);
        d8 = b;
        d16 = null;
    }

    Smp copy() {
        Smp s = new Smp();
        s.name = name;
        s.len = len;
        s.loopStart = loopStart;
        s.loopEnd = loopEnd;
        s.loop = loop;
        s.vol = vol;
        s.gvol = gvol;
        s.pan = pan;
        s.fine = fine;
        s.rel = rel;
        s.vibType = vibType;
        s.vibSweep = vibSweep;
        s.vibDepth = vibDepth;
        s.vibRate = vibRate;
        if (d8 != null) {
            s.d8 = new byte[d8.length];
            System.arraycopy(d8, 0, s.d8, 0, d8.length);
        }
        if (d16 != null) {
            s.d16 = new short[d16.length];
            System.arraycopy(d16, 0, s.d16, 0, d16.length);
        }
        return s;
    }
}
