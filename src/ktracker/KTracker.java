package ktracker;

import javax.microedition.media.Player;
import javax.microedition.midlet.MIDlet;

import ktracker.lib.Act;
import ktracker.lib.AudioOut;
import ktracker.lib.Files;
import ktracker.lib.RIn;
import ktracker.lib.Store;
import ktracker.lib.Str;
import ktracker.lib.Task;
import ktracker.lib.UI;

public final class KTracker extends MIDlet {
    static final int[] RATES = {8000, 11025, 16000, 22050, 32000, 44100};

    static Module mod = Module.blank(4);
    static String path;
    static boolean changed;
    static Replayer play;
    static AudioOut out;
    static long length;
    // start of every order in 1/8000 s
    static int[] times;
    private static int startOrd;
    static int curIns = 1, octave = 4, vol = 80;
    static long mute;
    private static Player jam;

    protected void startApp() {
        if (UI.me == null) {
            vol = Store.get("vol", 80);
            AudioOut.lead = Store.get("lead", 15);
        }
        UI.start(this, 0xF2A33A, new PlayView());
    }

    protected void pauseApp() {}

    protected void destroyApp(boolean u) { stop(); }

    static int rate() { return AudioOut.rate(Store.get("rate", 16000), stereo() ? 2 : 1); }

    static boolean stereo() { return Store.get("stereo", 1) != 0; }

    static boolean playing() { return out != null && !out.finished(); }

    static void stop() {
        AudioOut o = out;
        out = null;
        if (o != null) o.stop();
        stopJam();
    }

    static void start(int order, int row, int pattern) {
        stop();
        System.gc();
        int ch = stereo() ? 2 : 1;
        Replayer p = new Replayer(mod, rate(), ch);
        p.interp = Store.get("interp", 1) != 0;
        p.separation = Store.get("sep", 60);
        p.gain = Store.get("gain", 100);
        p.loop = Store.get("loop", 1) != 0;
        p.mute = mute;
        if (pattern >= 0) {
            p.patternOnly = true;
            p.reset(pattern, row);
            p.loop = true;
        } else p.reset(order, row);
        startOrd = pattern >= 0 ? 0 : order;
        play = p;
        out = new AudioOut(rate(), ch, Store.get("chunk", 1000), Store.get("fade", 40), p);
        out.setVolume(vol);
        out.start();
    }

    static void toggle() {
        if (playing()) stop();
        else start(0, 0, -1);
    }

    static void volume(int d) {
        vol = Math.max(0, Math.min(100, vol + d));
        Store.put("vol", vol);
        if (out != null) out.setVolume(vol);
        UI.toast("Volume " + vol);
    }

    static void setMute(long m) {
        mute = m;
        if (play != null) play.mute = m;
    }

    static int now() { return play == null || out == null ? -1 : play.eventAt(out.position()); }

    static void stopJam() {
        Player p = jam;
        jam = null;
        if (p == null) return;
        try {
            p.close();
        } catch (Exception e) {}
    }

    static void jam(int note, int ins) {
        if (note < 1 || note > 120 || mod.ins(ins) == null) return;
        try {
            Module t = Module.blank(1);
            t.linear = mod.linear;
            t.type = Module.XM;
            t.smp = mod.smp;
            t.ins = mod.ins;
            t.edit(0)[0] = (byte) note;
            t.pat[0][1] = (byte) ins;
            int r = AudioOut.rate(Math.min(16000, rate()), 1);
            Replayer p = new Replayer(t, r, 1);
            p.gain = 160;
            int n = r * 3 / 4;
            byte[] b = new byte[44 + n * 2];
            p.pcm(b, 44, n);
            // fade out
            for (int i = 0; i < 400; i++) {
                int o = 44 + (n - 1 - i) * 2, v = (short) (b[o] & 255 | b[o + 1] << 8) * i / 400;
                b[o] = (byte) v;
                b[o + 1] = (byte) (v >> 8);
            }
            stopJam();
            Player q = AudioOut.clip(b, r, n);
            q.start();
            jam = q;
        } catch (Throwable e) {}
    }

    static void open(final String p, final Act done) {
        stop();
        play = null;
        mod = Module.blank(4);
        times = null;
        System.gc();
        new Task("Loading", done, 0) {
            protected Object work() throws Exception {
                note = Str.name(p);
                RIn in = new RIn(p, 4096);
                try {
                    Module m = Loader.load(in, Store.get("heap", 2500) * 1024);
                    mod = m;
                    path = p;
                    changed = false;
                    mute = 0;
                    curIns = 1;
                    note = "Measuring";
                    pos = 80;
                    Replayer q = new Replayer(m, 8000, 1);
                    length = q.measure() / 8;
                    times = q.ordTime;
                    return m;
                } finally {
                    in.close();
                }
            }
        }.begin();
    }

    static String defName() {
        if (path != null) return Str.stem(path);
        String t = mod.title.trim();
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= '0' && c <= '9' || c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == ' ' || c == '-')
                sb.append(c);
        }
        return Files.home() + (sb.length() == 0 ? "song" : sb.toString());
    }

    static int seconds() {
        return play == null || out == null
                ? 0
                : (int) (out.position() / play.rate) + (times == null ? 0 : times[startOrd & 255] / 8000);
    }
}
