package ktracker;

import ktracker.lib.Props;

final class InsProps extends Props {
    private final Ins n;
    private final Smp s;
    private int a = 0, d = 20, su = 48, r = 30;

    InsProps(int i) {
        super("Instrument " + i);
        n = KTracker.mod.ins(i);
        Smp q = KTracker.mod.smp(n.map[48]);
        s = q == null ? new Smp() : q;
        add("Volume");
        add("Transpose");
        add("Fine tune");
        add("Panning");
        add("Loop");
        add("Envelope");
        add("Attack");
        add("Decay");
        add("Sustain");
        add("Release");
        add("Vibrato depth");
        add("Vibrato speed");
        add("Vibrato delay");
        if (n.vol.on && n.vol.n == 4 && n.vol.sus) {
            a = n.vol.x[1];
            d = n.vol.x[2] - a;
            su = n.vol.y[2];
            r = n.vol.x[3] - n.vol.x[2];
        }
    }

    protected String value(int i) {
        switch (i) {
            case 0: return "" + s.vol;
            case 1: return "" + s.rel;
            case 2: return "" + s.fine;
            case 3: return s.pan < 0 ? "Off" : "" + (s.pan - 128);
            case 4: return s.loop == 0 ? "Off" : s.loop == 1 ? "Forward" : "Ping-pong";
            case 5: return n.vol.on ? (n.vol.n == 4 && n.vol.sus ? "ADSR" : "Custom") : "Off";
            case 6: return "" + a;
            case 7: return "" + d;
            case 8: return "" + su;
            case 9: return "" + r;
            case 10: return "" + s.vibDepth;
            case 11: return "" + s.vibRate;
            default: return "" + s.vibSweep;
        }
    }

    protected void change(int i, int k) {
        KTracker.changed = true;
        switch (i) {
            case 0: s.vol = step(s.vol, k, 0, 64); break;
            case 1: s.rel = step(s.rel, k, -48, 48); break;
            case 2: s.fine = step(s.fine / 8, k, -16, 15) * 8; break;
            case 3:
                s.pan = s.pan < 0 ? 128 : step(s.pan / 16, k, -1, 16) * 16;
                if (s.pan < 0) s.pan = -1;
                else s.pan = Math.min(255, s.pan);
                break;
            case 4:
                s.loop = step(s.loop, k, 0, 2);
                if (s.loop != 0 && s.loopEnd - s.loopStart < 2) {
                    s.loopStart = 0;
                    s.loopEnd = s.len;
                }
                s.fix();
                break;
            case 5:
                n.vol.on = !n.vol.on;
                if (n.vol.on && n.vol.n == 0) adsr();
                return;
            case 6:
                a = step(a / 2, k, 0, 60) * 2;
                adsr();
                break;
            case 7:
                d = Math.max(1, step(d / 2, k, 0, 80) * 2);
                adsr();
                break;
            case 8:
                su = step(su / 4, k, 0, 16) * 4;
                adsr();
                break;
            case 9:
                r = Math.max(1, step(r / 2, k, 0, 100) * 2);
                adsr();
                break;
            case 10:
                s.vibDepth = step(s.vibDepth, k, 0, 15);
                if (s.vibRate == 0) s.vibRate = 24;
                break;
            case 11: s.vibRate = step(s.vibRate / 2, k, 0, 31) * 2; break;
            default: s.vibSweep = step(s.vibSweep / 8, k, 0, 31) * 8;
        }
        if (!KTracker.playing()) KTracker.jam(KTracker.octave * 12 + 1, KTracker.curIns);
    }

    private void adsr() {
        Env e = new Env();
        e.on = e.sus = true;
        e.n = 4;
        e.x[0] = 0;
        e.y[0] = a == 0 ? 64 : 0;
        e.x[1] = Math.max(1, a);
        e.y[1] = 64;
        e.x[2] = e.x[1] + d;
        e.y[2] = su;
        e.x[3] = e.x[2] + r;
        e.y[3] = 0;
        e.susB = e.susE = 2;
        n.vol = e;
        n.fade = 65536 / Math.max(1, r);
    }
}
