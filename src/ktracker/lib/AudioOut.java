package ktracker.lib;

import java.io.ByteArrayInputStream;

import javax.microedition.media.Manager;
import javax.microedition.media.MediaException;
import javax.microedition.media.Player;
import javax.microedition.media.control.VolumeControl;

// The phone can't stream PCM from Java, it only plays finished WAVs, but several at once.
// So the song is cut into clips that overlap a little and get crossfaded. One thread makes
// the clips and stays two ahead, the other one starts them.
public final class AudioOut implements Runnable {
    public interface Src {
        int pcm(byte[] b, int off, int frames);

        boolean slower();
    }

    public static final int AHEAD = 2;

    public final int rate, ch;
    private final int len, bits, outCh;
    private volatile int fade;
    private volatile boolean single;
    private final Src src;
    private volatile boolean run = true, ended;
    private volatile Player cur, old;
    private volatile long base;
    private volatile Player clock;
    private long clockT0;
    private int vol = 100;
    private final Thread th, maker;
    private final Object lock = new Object();
    private final byte[][] clips = new byte[AHEAD][], free = new byte[AHEAD + 4][];
    private final int[] total = new int[AHEAD], size = new int[AHEAD];
    private int head, count, nFree;
    private boolean complete;
    public volatile int load, late;
    public static int lead = 15;
    public volatile String error;

    public AudioOut(int rate, int ch, int chunkMs, int fadeMs, Src s) {
        this.rate = rate;
        this.ch = ch;
        int f = format(rate, ch);
        outCh = f == 0 ? ch : f >> 8;
        bits = f == 0 ? 16 : f & 255;
        single = Store.get("single", 0) != 0 || "false".equals(System.getProperty("supports.mixing"));
        len = rate / 100 * chunkMs / 10;
        fade = single ? 0 : rate * fadeMs / 1000;
        src = s;
        th = new Thread(this);
        maker = new Thread() {
            public void run() { make(); }
        };
    }

    private static String type = "audio/x-wav";

    static Player player(byte[] b, int n) throws Exception {
        try {
            return Manager.createPlayer(new ByteArrayInputStream(b, 0, n), type);
        } catch (MediaException e) {
            if (type.equals("audio/wav")) throw e;
            Player p = Manager.createPlayer(new ByteArrayInputStream(b, 0, n), "audio/wav");
            type = "audio/wav";
            return p;
        }
    }

    public static int format(int rate, int ch) {
        String key = "wav" + rate + "." + ch;
        int r = Store.get(key, -1);
        if (r >= 0) return r;
        r = 0;
        // try 16 bit stereo, 16 bit mono, 8 bit stereo, 8 bit mono
        for (int i = 0; i < 4 && r == 0; i++) {
            int c = i == 1 || i == 3 ? 1 : ch, bit = i < 2 ? 16 : 8, n = 256 * c * bit / 8;
            if (c != ch && ch == 1) continue;
            byte[] b = new byte[44 + n];
            if (bit == 8)
                for (int k = 44; k < b.length; k++) b[k] = (byte) 128;
            Wav.header(b, rate, c, bit, n);
            Player p = null;
            try {
                p = player(b, b.length);
                p.realize();
                p.prefetch();
                r = c << 8 | bit;
            } catch (Throwable e) {}
            close(p);
        }
        Store.put(key, r);
        return r;
    }

    public static int rate(int want, int ch) {
        int[] r = {want, 16000, 22050, 11025, 8000, 44100};
        for (int i = 0; i < r.length; i++)
            if (format(r[i], ch) != 0) return r[i];
        return want;
    }

    private static int pack(byte[] b, int rate, int ch, int frames, int f) {
        int oc = f == 0 ? ch : f >> 8, bit = f == 0 ? 16 : f & 255;
        if (oc != ch || bit != 16) {
            int o = 44, q = 44;
            for (int i = 0; i < frames; i++) {
                int v = (short) (b[q] & 255 | b[q + 1] << 8);
                q += 2;
                if (ch == 2 && oc == 1) {
                    v = v + (short) (b[q] & 255 | b[q + 1] << 8) >> 1;
                    q += 2;
                }
                for (int c = 0;; c++) {
                    if (bit == 8) b[o++] = (byte) ((v >> 8) + 128);
                    else {
                        b[o++] = (byte) v;
                        b[o++] = (byte) (v >> 8);
                    }
                    if (c + 1 >= oc) break;
                    v = (short) (b[q] & 255 | b[q + 1] << 8);
                    q += 2;
                }
            }
        }
        int n = frames * oc * bit / 8;
        Wav.header(b, rate, oc, bit, n);
        return 44 + n;
    }

    public static Player clip(byte[] b, int rate, int frames) throws Exception {
        return player(b, pack(b, rate, 1, frames, format(rate, 1)));
    }

    public void start() {
        maker.start();
        th.start();
        try {
            th.setPriority(Thread.MAX_PRIORITY);
            maker.setPriority(Thread.NORM_PRIORITY + 2);
        } catch (Exception e) {}
    }

    public void setVolume(int v) {
        vol = v;
        Player p = cur;
        if (p != null) volume(p);
    }

    private void volume(Player p) {
        try {
            ((VolumeControl) p.getControl("VolumeControl")).setLevel(vol);
        } catch (Exception e) {}
    }

    public long position() {
        Player p = clock;
        if (p == null) return base;
        long t = media(p);
        long f = t * rate / 1000;
        return base + Math.min(f, len);
    }

    private long media(Player p) {
        long t = -1;
        try {
            t = p.getMediaTime();
        } catch (Exception e) {}
        long wall = System.currentTimeMillis() - clockT0;
        if (t < 0) return wall;
        t /= 1000;
        // some phones only update the media time now and then
        return Math.abs(t - wall) > 400 ? t : wall;
    }

    public boolean finished() { return ended; }

    public void stop() {
        run = false;
        synchronized (lock) { lock.notifyAll(); }
        th.interrupt();
        close(cur);
        close(old);
        cur = old = null;
    }

    private static void close(Player p) {
        if (p == null) return;
        try {
            p.stop();
        } catch (Throwable e) {}
        try {
            p.deallocate();
        } catch (Throwable e) {}
        try {
            p.close();
        } catch (Throwable e) {}
    }

    private void make() {
        int bpf = ch * 2, kept = 0, busy = 0;
        byte[] tail = new byte[fade * bpf];
        boolean last = false;
        try {
            while (run && !last) {
                byte[] b;
                synchronized (lock) {
                    while (run && count == AHEAD) lock.wait();
                    b = nFree > 0 ? free[--nFree] : null;
                }
                if (!run) break;
                if (b == null) b = new byte[44 + (len + tail.length / bpf) * bpf];
                long t = System.currentTimeMillis();
                int fade = this.fade, h = Math.min(kept, fade), want = len + fade - h;
                System.arraycopy(tail, (kept - h) * bpf, b, 44, h * bpf);
                int got = src.pcm(b, 44 + h * bpf, want);
                if (!run) break;
                last = got < want;
                int n = h + got;
                if (!last && fade > 0) System.arraycopy(b, 44 + len * bpf, tail, 0, fade * bpf);
                ramp(b, bpf, h, last ? 0 : fade, n);
                kept = last ? 0 : fade;
                int s = pack(b, rate, ch, n, outCh << 8 | bits);
                load = (int) ((System.currentTimeMillis() - t) * 100 * rate / Math.max(1, (long) len * 1000));
                busy = load > 70 ? busy + 1 : 0;
                synchronized (lock) {
                    int k = (head + count) % AHEAD;
                    clips[k] = b;
                    size[k] = s;
                    total[k] = n;
                    count++;
                    complete = last;
                    lock.notifyAll();
                }
                if (busy > 1) {
                    busy = 0;
                    src.slower();
                }
                Thread.yield();
            }
        } catch (InterruptedException e) {
        } catch (Throwable e) {
            error = e.toString();
        }
        synchronized (lock) {
            complete = true;
            lock.notifyAll();
        }
    }

    private void release(byte[] b) {
        synchronized (lock) {
            if (b != null && nFree < free.length) free[nFree++] = b;
        }
    }

    public void run() {
        boolean first = true;
        long k = 0;
        byte[] curBuf = null, oldBuf = null;
        try {
            while (run) {
                byte[] b;
                int n, s;
                boolean waited = false;
                synchronized (lock) {
                    while (run && !complete && count < (first ? AHEAD : 1)) {
                        waited = true;
                        lock.wait();
                    }
                    if (!run || count == 0) break;
                    b = clips[head];
                    n = total[head];
                    s = size[head];
                    clips[head] = null;
                    head = (head + 1) % AHEAD;
                    count--;
                    lock.notifyAll();
                }
                Player p = player(b, s);
                p.realize();
                if (!single) {
                    try {
                        p.prefetch();
                    } catch (Exception e) {
                        oneAtATime();
                    }
                }
                volume(p);
                if (!first) {
                    long ms = (long) len * 1000 / rate - (single ? 0 : lead), d;
                    while (run && (d = ms - media(cur)) > 0) Thread.sleep(d > 60 ? 40 : d > 6 ? d / 2 : 1);
                    if (waited && media(cur) > ms + 60) {
                        late++;
                        src.slower();
                    }
                }
                if (!run) {
                    close(p);
                    break;
                }
                if (single) {
                    close(cur);
                    cur = null;
                }
                try {
                    p.start();
                } catch (Exception e) {
                    if (first) throw e;
                    oneAtATime();
                    close(cur);
                    cur = null;
                    p.start();
                }
                clockT0 = System.currentTimeMillis();
                base = k * len;
                clock = p;
                close(old);
                // the phone reads from the buffer while it plays, so it can only be used again now
                release(oldBuf);
                oldBuf = curBuf;
                curBuf = b;
                old = cur;
                cur = p;
                k++;
                first = false;
                boolean last;
                synchronized (lock) { last = complete && count == 0; }
                if (last) {
                    long ms = (long) n * 1000 / rate;
                    while (run && media(cur) < ms) Thread.sleep(40);
                    break;
                }
            }
        } catch (InterruptedException e) {
        } catch (Throwable e) {
            error = e.toString();
        }
        run = false;
        synchronized (lock) { lock.notifyAll(); }
        ended = true;
        close(old);
        old = null;
    }

    private void oneAtATime() {
        single = true;
        fade = 0;
        Store.put("single", 1);
    }

    private void ramp(byte[] b, int bpf, int in, int out, int total) {
        for (int i = 0; i < in; i++) scale(b, 44 + i * bpf, (i << 12) / in);
        for (int i = 0; i < out; i++) scale(b, 44 + (total - 1 - i) * bpf, (i << 12) / out);
    }

    private void scale(byte[] b, int o, int v) {
        for (int c = 0; c < ch; c++, o += 2) {
            int s = (short) (b[o] & 255 | b[o + 1] << 8) * v >> 12;
            b[o] = (byte) s;
            b[o + 1] = (byte) (s >> 8);
        }
    }
}
