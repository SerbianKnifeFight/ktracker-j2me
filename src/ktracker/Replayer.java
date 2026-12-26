package ktracker;

import ktracker.lib.AudioOut;

final class Replayer implements AudioOut.Src {
    final Module m;
    final int rate, ch;
    boolean interp = true, loop;
    // every second frame is mixed, the ones in between are averaged
    private boolean half, two;
    private int lastL, lastR;
    int separation = 70, gain = 100;
    long mute;
    Chan[] c;
    private final Chan[] bg;

    int order, row, tick, speed, bpm, gvol, delayLeft;
    private int nextOrder = -1, nextRow, loopTo = -1;
    // in FT2 E60 also sets the row where the next pattern starts
    private int patRow;
    private boolean repeat, ended;
    boolean patternOnly;
    private byte[] seen;
    private int[] mix;
    private int mixFrames, left, tfrac, dcL, dcR, ramp;
    private final boolean mod, xm, s3m, it, st;
    private final long lin, amiga;

    static final int EV = 128;
    final long[] evT = new long[EV];
    final int[] evP = new int[EV], evTempo = new int[EV];
    int evN;
    long frames;
    int peak;

    Replayer(Module m, int rate, int ch) {
        this.m = m;
        this.rate = rate;
        this.ch = ch;
        mod = m.type == Module.MOD;
        xm = m.type == Module.XM;
        s3m = m.type == Module.S3M;
        it = m.type == Module.IT;
        st = s3m || it;
        lin = (8363L << 16) / Math.max(1, rate);
        amiga = 8363L * 1712 * 65536 / Math.max(1, rate);
        ramp = Math.max(16, rate / 500);
        bg = new Chan[it ? 12 : 0];
        for (int i = 0; i < bg.length; i++) bg[i] = new Chan();
        reset(0, 0);
    }

    void reset(int ord, int r) {
        c = new Chan[m.channels];
        for (int i = 0; i < c.length; i++) {
            c[i] = new Chan();
            c[i].pan = m.pan[i];
            c[i].chan = i;
            c[i].chv = m.chVol[i];
        }
        for (int i = 0; i < bg.length; i++) bg[i].on = false;
        speed = m.speed;
        bpm = m.bpm;
        gvol = m.gvol;
        order = ord;
        row = r;
        tick = 0;
        nextOrder = -1;
        delayLeft = 0;
        repeat = false;
        ended = false;
        left = 0;
        seen = new byte[256 * 32];
        dcL = dcR = 0;
    }

    int pattern() { return patternOnly ? order : m.orders[order]; }

    int period(int real, int fine) {
        int n = real * 64 + (fine >> 1);
        if (m.linear) return 7680 - n;
        int e = 3072 - n + 768 * 8;
        if (e < 0) e = 0;
        int o = e / 768 - 8;
        long v = 1712L * Tab.EXP[e % 768];
        int p = (int) (v + (1L << 21 - Math.min(o, 20)) >> 22 - o);
        return mod ? p + 2 >> 2 << 2 : p;
    }

    private int step(int p, int semis) {
        if (m.linear) {
            int e = 4608 - p + semis * 64 + 768 * 12;
            if (e < 0) return 1;
            int o = e / 768 - 12;
            if (o > 8) return 0x1000000;
            return (int) (lin * Tab.EXP[e % 768] >> 22 - o);
        }
        if (p <= 0) p = 1;
        long s = amiga / p;
        if (semis != 0) s = s * Tab.EXP[semis * 64 % 768] >> 22 - semis / 12;
        return s > 0x3000000 ? 0x3000000 : (int) s;
    }

    private int clamp(int p) {
        if (m.linear) return p < 1 ? 1 : p > 7680 + 768 ? 7680 + 768 : p;
        if (mod && m.amigaLimits) return p < 452 ? 452 : p > 3424 ? 3424 : p;
        return p < 16 ? 16 : p > 32767 * 2 ? 65534 : p;
    }

    private void cut(Chan k) {
        if (k.on && k.s != null && !k.s.empty() && k.pos >= 0 && k.pos < k.s.len) {
            int v = k.s.get(k.pos);
            dcL += v * k.curL;
            dcR += v * k.curR;
        }
        k.on = false;
        k.curL = k.curR = 0;
    }

    private void release(Chan k) {
        k.key = false;
        if (it) {
            if (k.ins == null || !k.ins.vol.on || k.ins.vol.loop) k.fading = true;
        } else {
            if (k.ins == null || !k.ins.vol.on) k.vol = 0;
            k.fading = true;
        }
    }

    private Chan slot() {
        Chan b = bg[0];
        int q = 0x7fffffff;
        for (int i = 0; i < bg.length; i++) {
            if (!bg[i].on) return bg[i];
            int l = bg[i].level();
            if (l < q) {
                q = l;
                b = bg[i];
            }
        }
        cut(b);
        return b;
    }

    private void nna(Chan k, Ins n, int smp, int note) {
        for (int i = -1; i < bg.length; i++) {
            Chan v = i < 0 ? k : bg[i];
            if (!v.on || i >= 0 && v.chan != k.chan || v.ins == null || n == null || v.ins != n || n.dct == 0)
                continue;
            boolean dup = n.dct == 1 ? v.note == note : n.dct == 2 ? v.smpNo == smp : true;
            if (dup) {
                if (n.dca == 0) cut(v);
                else if (n.dca == 1) release(v);
                else v.fading = true;
            }
        }
        if (!k.on || k.ins == null || k.ins.nna == 0) return;
        Chan b = slot();
        b.voice(k);
        if (k.ins.nna == 2) release(b);
        else if (k.ins.nna == 3) b.fading = true;
        k.on = false;
        k.curL = k.curR = 0;
    }

    private void envReset(Chan k) {
        k.venv = k.penv = k.tenv = 0;
        k.fade = 65536;
        k.fading = false;
        k.key = true;
        k.avPos = 0;
        k.avAmp = 0;
    }

    private void insDefaults(Chan k, Smp s) {
        if (s == null) return;
        k.vol = s.vol;
        if (xm && s.pan >= 0) k.pan = s.pan;
        if (it) {
            if (s.pan >= 0) k.pan = s.pan;
            else if (k.ins != null && k.ins.defPan >= 0) k.pan = k.ins.defPan;
        }
    }

    private int mapIdx(int note) {
        int i = note - 1 + (it ? 12 : 0);
        return i < 0 ? 0 : i > 119 ? 119 : i;
    }

    void trigger(Chan k, int note, int insNo, boolean porta) {
        if (note == Module.OFF) {
            if (k.on || xm) release(k);
            if (insNo > 0 && xm && k.ins != null && k.ins.vol.on) {
                Smp s = k.s;
                if (s != null) k.vol = s.vol;
            }
            return;
        }
        if (note == Module.CUT) {
            cut(k);
            k.vol = 0;
            return;
        }
        if (note == Module.FADE) {
            k.fading = true;
            return;
        }
        boolean newIns = insNo > 0;
        if (newIns) {
            Ins n = m.ins(insNo);
            k.insNo = insNo;
            if (note == 0) {
                if (n == null) return;
                Smp s = m.smp(n.map[mapIdx(k.note == 0 ? 49 : k.note)]);
                if (it && k.on && n != k.ins && s != null) {
                    note = k.note;
                    if (note == 0) return;
                } else {
                    if (k.s != null && !k.s.empty()) insDefaults(k, mod || s3m ? s : k.s);
                    if (xm || it) {
                        if (xm || !k.key) envReset(k);
                    }
                    return;
                }
            }
        }
        if (note < 1 || note > 120) return;
        Ins n = m.ins(k.insNo);
        if (n == null) {
            if (newIns) cut(k);
            return;
        }
        int sn = n.map[mapIdx(note)], play = note;
        if (n.trans != null) play = (n.trans[mapIdx(note)] & 255) - 11;
        Smp s = m.smp(sn);
        if (porta && k.on && k.s != null && (k.s == s || !it || s == null)) {
            k.real = play - 1 + k.s.rel;
            k.target = clamp(period(k.real, k.s.fine));
            if (newIns) {
                insDefaults(k, k.s);
                if (xm) envReset(k);
                else if (it) {
                    k.fading = false;
                    k.fade = 65536;
                    if (!k.key) envReset(k);
                }
            }
            k.note = note;
            return;
        }
        if (s == null || s.empty()) {
            cut(k);
            k.note = note;
            k.s = s;
            k.ins = n;
            return;
        }
        if (it) nna(k, n, sn, note);
        if (k.on) cut(k);
        k.s = s;
        k.ins = n;
        k.smpNo = sn;
        k.note = note;
        k.real = play - 1 + s.rel;
        if (xm && (k.real < 0 || k.real > 118)) return;
        k.period = k.target = clamp(period(k.real, s.fine));
        k.pos = k.frac = 0;
        k.dir = 1;
        k.on = true;
        k.curL = k.curR = 0;
        k.ramp = Math.max(4, ramp >> 2);
        if (newIns) insDefaults(k, s);
        if (newIns || st || mod) envReset(k);
        else {
            k.key = true;
            if (xm && k.fading) {
                k.fading = false;
                k.fade = 65536;
            }
        }
        if (k.vibWave < 4) k.vibPos = 0;
        if (k.treWave < 4) k.trePos = 0;
        k.retCnt = 0;
        k.tremCnt = 0;
    }

    private void offset(Chan k, int o) {
        if (k.s == null || !k.on) return;
        if (o >= k.s.len || k.s.loop != 0 && o >= k.s.loopEnd) {
            if (mod || it && m.itOldFx) {
                k.pos = k.s.loop != 0 ? k.s.loopStart : k.s.len - 1;
            } else if (xm || s3m && k.s.loop == 0) k.on = false;
            return;
        }
        k.pos = o;
        k.frac = 0;
    }

    boolean tick() {
        if (ended) return false;
        if (tick == 0) {
            if (!repeat) {
                if (!locate()) {
                    ended = true;
                    return false;
                }
                readRow();
            } else
                for (int i = 0; i < c.length; i++)
                    if (st) rowFx(c[i], true);
                    else tickFx(c[i]);
        } else
            for (int i = 0; i < c.length; i++) {
                Chan k = c[i];
                if (k.delay == tick) {
                    k.delay = -1;
                    startNote(k);
                }
                tickFx(k);
            }
        for (int i = 0; i < c.length; i++) update(c[i], (mute >> i & 1) != 0);
        for (int i = 0; i < bg.length; i++)
            if (bg[i].on) update(bg[i], (mute >> bg[i].chan & 1) != 0);
        if (++tick >= speed) {
            tick = 0;
            if (delayLeft > 0) {
                delayLeft--;
                repeat = true;
            } else {
                repeat = false;
                advance();
            }
        }
        return true;
    }

    private void advance() {
        if (loopTo >= 0) {
            // the rows of a pattern loop get played again, that isn't the end of the song
            for (int r = loopTo; r <= row; r++) {
                int i = (order & 255) << 8 | r;
                seen[i >> 3] &= ~(1 << (i & 7));
            }
            row = loopTo;
            loopTo = -1;
            nextOrder = -1;
            return;
        }
        if (nextOrder >= 0) {
            patRow = 0;
            if (!patternOnly) order = nextOrder;
            row = nextRow;
            nextOrder = -1;
            clearLoops();
            return;
        }
        if (++row >= m.rows(pattern())) {
            row = patRow;
            patRow = 0;
            if (!patternOnly) order++;
            clearLoops();
        }
    }

    private void clearLoops() {
        for (int i = 0; i < c.length; i++) {
            c[i].loopRow = 0;
            c[i].loopCnt = 0;
        }
    }

    private boolean locate() {
        if (patternOnly) return true;
        for (int guard = 0;; guard++) {
            if (guard > 600) return false;
            if (order >= m.nOrders || m.orders[order] == 255 && st) {
                if (!loop) return false;
                order = m.restart < m.nOrders ? m.restart : 0;
                row = 0;
                seen = new byte[256 * 32];
                continue;
            }
            if (m.orders[order] == 254 && st) {
                order++;
                continue;
            }
            break;
        }
        if (row >= m.rows(m.orders[order])) row = 0;
        int i = order << 8 | row;
        if ((seen[i >> 3] & 1 << (i & 7)) != 0) {
            if (!loop) return false;
            seen = new byte[256 * 32];
        }
        seen[i >> 3] |= 1 << (i & 7);
        return true;
    }

    private void readRow() {
        int e = evN % EV;
        evT[e] = frames;
        evP[e] = order << 16 | row;
        evTempo[e] = speed << 16 | bpm;
        evN++;
        byte[] d = m.pattern(pattern());
        int o = row * m.channels * 5;
        for (int i = 0; i < c.length; i++, o += 5) {
            Chan k = c[i];
            k.perAdd = k.volAdd = k.arp = 0;
            k.delay = -1;
            k.cutAt = -1;
            if (d == null || o + 4 >= d.length) {
                k.fx = k.prm = k.vc = k.dNote = k.dIns = 0;
                continue;
            }
            k.dNote = d[o] & 255;
            k.dIns = d[o + 1] & 255;
            k.vc = d[o + 2] & 255;
            k.fx = d[o + 3] & 255;
            k.prm = d[o + 4] & 255;
            int f = k.fx, x = k.prm;
            if (f == 14 && x >> 4 == 13 && (x & 15) > 0
                    || f == 'S' && (x >> 4 == 13 || x == 0 && k.mSh >> 4 == 13)) {
                int t = (x == 0 ? k.mSh : x) & 15;
                if (t == 0) t = 1;
                if (f == 'S' && x != 0) k.mSh = x;
                k.delay = t;
                continue;
            }
            startNote(k);
        }
        for (int i = 0; i < c.length; i++) rowFx(c[i], false);
    }

    private static boolean isPorta(Chan k) {
        return k.fx == 3 || k.fx == 5 || k.fx == 'G' || k.fx == 'L' || k.vc >= 0xF0;
    }

    private void startNote(Chan k) {
        if (k.dNote != 0 || k.dIns != 0) {
            // FT2: K00 on the same row cancels the note
            if (k.fx == 20 && k.prm == 0 && xm) {
                if (k.dIns > 0) k.insNo = k.dIns;
            } else trigger(k, k.dNote, k.dIns, isPorta(k));
        }
        int v = k.vc, x = v & 15;
        if (v >= 0x10 && v <= 0x50) k.vol = v - 16;
        else switch (v >> 4) {
                case 8: k.vol = Math.max(0, k.vol - x); break;
                case 9: k.vol = Math.min(64, k.vol + x); break;
                case 10:
                    if (x != 0) k.vibSpd = x;
                    break;
                case 11:
                    if (x != 0) k.vibDep = x;
                    break;
                case 12: k.pan = x * 17; break;
                case 15:
                    if (x != 0) k.mTone = x << 4;
                    break;
            }
    }

    private void jump(int o, int r) {
        nextOrder = Math.max(0, Math.min(255, o));
        nextRow = r;
    }

    private void rowFx(Chan k, boolean again) {
        int f = k.fx, x = k.prm, hi = x >> 4, lo = x & 15;
        if (f == 0 && x == 0) return;
        switch (f) {
            case 0: break;
            case 1:
                if (x != 0) k.mUp = x;
                break;
            case 2:
                if (x != 0) k.mDn = x;
                break;
            case 3:
                if (x != 0) k.mTone = x;
                break;
            case 4:
                if (hi != 0) k.vibSpd = hi;
                if (lo != 0) k.vibDep = lo;
                k.fineVib = false;
                break;
            case 5:
            case 6:
            case 10:
                if (x != 0) k.mVol = x;
                else if (mod) k.mVol = 0;
                break;
            case 7:
                if (hi != 0) k.treSpd = hi;
                if (lo != 0) k.treDep = lo;
                break;
            case 8: k.pan = x; break;
            case 9:
                if (x != 0) k.mOff = x;
                if (k.dNote > 0 && k.dNote <= 120 && k.delay < 0 && !isPorta(k)) offset(k, k.mOff << 8);
                break;
            case 11: jump(x, 0); break;
            case 12: k.vol = Math.min(64, x); break;
            case 13:
                jump(nextOrder >= 0 && nextRow == 0 ? nextOrder : order + 1, Math.min(255, hi * 10 + lo));
                break;
            case 14: ext(k, hi, lo); break;
            case 15:
                if (x == 0) {
                    if (mod) break;
                } else if (x < 32) speed = x;
                else bpm = x;
                break;
            case 16: gvol = Math.min(64, x); break;
            case 17:
                if (x != 0) k.mGvs = x;
                break;
            case 20:
                if (x == 0) release(k);
                else k.cutAt = -1;
                break;
            case 21: k.venv = k.penv = x; break;
            case 25:
                if (x != 0) k.mPanS = x;
                break;
            case 27:
                if (hi != 0) k.mRet = k.mRet & 15 | x & 0xF0;
                if (lo != 0) k.mRet = k.mRet & 0xF0 | lo;
                retrig(k, false);
                break;
            case 29:
                if (x != 0) k.mTrem = x;
                break;
            case 33:
                if (hi == 1) {
                    if (lo != 0) k.mXf = k.mXf & 15 | lo << 4;
                    k.period = clamp(k.period - (k.mXf >> 4));
                } else if (hi == 2) {
                    if (lo != 0) k.mXf = k.mXf & 0xF0 | lo;
                    k.period = clamp(k.period + (k.mXf & 15));
                }
                break;
            default:
                if (f >= 65 && f <= 90) rowS3(k, f, x);
        }
    }

    private void ext(Chan k, int hi, int lo) {
        switch (hi) {
            case 1:
                if (lo != 0) k.mFUp = lo;
                k.period = clamp(k.period - (mod ? lo : k.mFUp) * 4);
                break;
            case 2:
                if (lo != 0) k.mFDn = lo;
                k.period = clamp(k.period + (mod ? lo : k.mFDn) * 4);
                break;
            case 3: k.gliss = lo; break;
            case 4: k.vibWave = lo; break;
            case 5:
                if (k.dNote > 0 && k.dNote <= 120 && k.s != null && k.on && !isPorta(k))
                    k.period = clamp(period(k.real, mod ? (lo > 7 ? lo - 16 : lo) * 16 : (lo - 8) * 16));
                break;
            case 6:
                if (lo == 0) {
                    k.loopRow = row;
                    if (xm) patRow = row;
                } else if (k.loopCnt == 0) {
                    k.loopCnt = lo;
                    loopTo = k.loopRow;
                } else if (--k.loopCnt > 0) loopTo = k.loopRow;
                break;
            case 7: k.treWave = lo; break;
            case 8: k.pan = lo * 17; break;
            case 9: k.retCnt = 0; break;
            case 10:
                if (lo != 0) k.mVUp = lo;
                k.vol = Math.min(64, k.vol + (mod ? lo : k.mVUp));
                break;
            case 11:
                if (lo != 0) k.mVDn = lo;
                k.vol = Math.max(0, k.vol - (mod ? lo : k.mVDn));
                break;
            case 12:
                if (lo == 0) k.vol = 0;
                else k.cutAt = lo;
                break;
            case 14:
                if (!repeat) delayLeft = lo;
                break;
        }
    }

    private int mem(Chan k, int f, int x) {
        // ST3 has one memory for most effects, IT has separate ones
        if (s3m) {
            if (x != 0) k.mSh = x;
            return x != 0 ? x : k.mSh;
        }
        return x;
    }

    private void rowS3(Chan k, int f, int x) {
        int hi, lo;
        switch (f) {
            case 'A':
                if (x != 0) speed = x;
                break;
            case 'B': jump(x, 0); break;
            case 'C':
                jump(nextOrder >= 0 && nextRow == 0 ? nextOrder : order + 1,
                        s3m ? (x >> 4) * 10 + (x & 15) : x);
                break;
            case 'D':
            case 'K':
            case 'L':
                x = mem(k, f, x);
                if (x != 0) k.mVol = x;
                hi = k.mVol >> 4;
                lo = k.mVol & 15;
                if (f != 'D' && s3m) break;
                if (lo == 15 && hi != 0) k.vol = Math.min(64, k.vol + hi);
                else if (hi == 15 && lo != 0) k.vol = Math.max(0, k.vol - lo);
                else if (m.fastSlides && s3m) volSlide(k);
                break;
            case 'E':
            case 'F':
                x = mem(k, f, x);
                if (x != 0) k.mUp = x;
                x = k.mUp;
                if (x >= 0xE0) {
                    int d = x >= 0xF0 ? (x & 15) * 4 : x & 15;
                    k.period = clamp(k.period + (f == 'E' ? d : -d));
                }
                break;
            case 'G':
                if (it && !m.itCompatG) {
                    if (x != 0) k.mUp = x;
                    k.mTone = k.mUp;
                } else if (x != 0) k.mTone = x;
                break;
            case 'H':
            case 'U':
                if (x >> 4 != 0) k.vibSpd = x >> 4;
                if ((x & 15) != 0) k.vibDep = x & 15;
                k.fineVib = f == 'U';
                break;
            case 'I':
                x = mem(k, f, x);
                if (x != 0) k.mTrem = x;
                tremor(k);
                break;
            case 'J':
                x = mem(k, f, x);
                if (x != 0) k.mArp = x;
                break;
            case 'M':
                if (x <= 64) k.chv = x;
                break;
            case 'N':
                if (x != 0) k.mChv = x;
                hi = k.mChv >> 4;
                lo = k.mChv & 15;
                if (lo == 15 && hi != 0) k.chv = Math.min(64, k.chv + hi);
                else if (hi == 15 && lo != 0) k.chv = Math.max(0, k.chv - lo);
                break;
            case 'O':
                if (x != 0) k.mOff = x;
                if (k.dNote > 0 && k.dNote <= 120 && k.delay < 0 && !isPorta(k)) offset(k, k.mOff << 8);
                break;
            case 'P':
                if (x != 0) k.mPanS = x;
                hi = k.mPanS >> 4;
                lo = k.mPanS & 15;
                if (lo == 15 && hi != 0) k.pan = Math.max(0, k.pan - hi * 4);
                else if (hi == 15 && lo != 0) k.pan = Math.min(255, k.pan + lo * 4);
                break;
            case 'Q':
                x = mem(k, f, x);
                if (x != 0) k.mRet = x;
                retrig(k, false);
                break;
            case 'R':
                x = mem(k, f, x);
                if (x >> 4 != 0) k.treSpd = x >> 4;
                if ((x & 15) != 0) k.treDep = x & 15;
                break;
            case 'S':
                if (x != 0) k.mSh = x;
                special(k, k.mSh >> 4, k.mSh & 15);
                break;
            case 'T':
                if (x >= 32) bpm = x;
                else if (x != 0) k.mTempo = x;
                break;
            case 'V':
                if (x <= (it ? 128 : 64)) gvol = x;
                break;
            case 'W':
                if (x != 0) k.mGvs = x;
                hi = k.mGvs >> 4;
                lo = k.mGvs & 15;
                if (lo == 15 && hi != 0) gvol = Math.min(128, gvol + hi);
                else if (hi == 15 && lo != 0) gvol = Math.max(0, gvol - lo);
                break;
            case 'X': k.pan = s3m ? Math.min(255, x * 2) : x; break;
            case 'Y':
                if (x >> 4 != 0) k.pbSpd = x >> 4;
                if ((x & 15) != 0) k.pbDep = x & 15;
                break;
        }
    }

    private void special(Chan k, int hi, int lo) {
        switch (hi) {
            case 1: k.gliss = lo; break;
            case 2:
                if (k.dNote > 0 && k.dNote <= 120)
                    k.period = clamp(period(k.note - 1, (lo > 7 ? lo - 16 : lo) * 16));
                break;
            case 3: k.vibWave = lo & 3; break;
            case 4: k.treWave = lo & 3; break;
            case 5: k.pbWave = lo & 3; break;
            case 7:
                for (int i = 0; i < bg.length; i++)
                    if (bg[i].on && bg[i].chan == k.chan) {
                        if (lo == 0) cut(bg[i]);
                        else if (lo == 1) release(bg[i]);
                        else if (lo == 2) bg[i].fading = true;
                    }
                break;
            case 8: k.pan = lo * 17; break;
            case 9:
                if (lo == 1) k.pan = 128;
                break;
            case 10:
                if (s3m) k.pan = (lo < 8 ? lo + 8 : lo - 8) * 17;
                break;
            case 11:
                if (lo == 0) k.loopRow = row;
                else if (k.loopCnt == 0) {
                    k.loopCnt = lo;
                    loopTo = k.loopRow;
                } else if (--k.loopCnt > 0) loopTo = k.loopRow;
                else k.loopRow = row + 1;
                break;
            case 12: k.cutAt = lo == 0 ? 1 : lo; break;
            case 14:
                if (!repeat) delayLeft = lo;
                break;
        }
    }

    private void volSlide(Chan k) {
        int hi = k.mVol >> 4, lo = k.mVol & 15;
        if (st && (hi == 15 && lo != 0 || lo == 15 && hi != 0) && !(s3m && k.fx != 'D')) return;
        if (st && lo != 0 && hi != 0 && it) return;
        if (s3m ? lo == 0 : hi != 0) k.vol = Math.min(64, k.vol + hi);
        else k.vol = Math.max(0, k.vol - lo);
    }

    private void tone(Chan k, int spd) {
        if (!k.on || k.target == 0) return;
        spd *= 4;
        if (k.period < k.target) k.period = Math.min(k.target, k.period + spd);
        else k.period = Math.max(k.target, k.period - spd);
    }

    private void vibrato(Chan k, boolean move) {
        int v = Tab.wave(k.vibWave, k.vibPos) * k.vibDep;
        int sh = 5;
        if (k.fineVib) sh += 2;
        if (it && !m.itOldFx) sh++;
        k.perAdd = v >> sh;
        if (it && !m.itOldFx) k.perAdd = -k.perAdd;
        if (move) k.vibPos = k.vibPos + k.vibSpd & 63;
    }

    private void tremor(Chan k) {
        int a = (k.mTrem >> 4) + (it && !m.itOldFx ? 0 : 1), b = (k.mTrem & 15) + (it && !m.itOldFx ? 0 : 1);
        if (a == 0) a = 1;
        if (b == 0) b = 1;
        if (k.tremCnt % (a + b) >= a) k.volAdd = -64;
        k.tremCnt++;
    }

    private void retrig(Chan k, boolean count) {
        int n = k.mRet & 15, v = k.mRet >> 4;
        if (n == 0) return;
        if (++k.retCnt < n || !k.on && k.s == null) return;
        k.retCnt = 0;
        if (k.dNote == 0 || count) {
            if (k.on) cut(k);
            if (k.s == null || k.s.empty()) return;
            k.on = true;
            k.pos = k.frac = 0;
            k.dir = 1;
            k.ramp = 8;
            switch (v) {
                case 1:
                case 2:
                case 3:
                case 4:
                case 5: k.vol -= 1 << v - 1; break;
                case 6: k.vol = k.vol * 2 / 3; break;
                case 7: k.vol >>= 1; break;
                case 9:
                case 10:
                case 11:
                case 12:
                case 13: k.vol += 1 << v - 9; break;
                case 14: k.vol = k.vol * 3 / 2; break;
                case 15: k.vol *= 2; break;
            }
            k.vol = Math.max(0, Math.min(64, k.vol));
        }
    }

    private void tickFx(Chan k) {
        int f = k.fx, x = k.prm, v = k.vc;
        k.perAdd = k.volAdd = 0;
        if (v >= 0x60) {
            int y = v & 15;
            switch (v >> 4) {
                case 6: k.vol = Math.max(0, k.vol - y); break;
                case 7: k.vol = Math.min(64, k.vol + y); break;
                case 11: vibrato(k, true); break;
                case 13: k.pan = Math.max(0, k.pan - y); break;
                case 14: k.pan = Math.min(255, k.pan + y); break;
                case 15: tone(k, k.mTone); break;
            }
        }
        if (f == 0 && x == 0) return;
        int hi = x >> 4, lo = x & 15, t;
        switch (f) {
            case 0: arp(k, x); break;
            case 1: k.period = clamp(k.period - (mod ? x : k.mUp) * 4); break;
            case 2: k.period = clamp(k.period + (mod ? x : k.mDn) * 4); break;
            case 3: tone(k, k.mTone); break;
            case 4: vibrato(k, true); break;
            case 5:
                tone(k, k.mTone);
                volSlide(k);
                break;
            case 6:
                vibrato(k, true);
                volSlide(k);
                break;
            case 7:
                k.volAdd = Tab.wave(k.treWave, k.trePos) * k.treDep >> 6;
                k.trePos = k.trePos + k.treSpd & 63;
                break;
            case 10: volSlide(k); break;
            case 14:
                if (hi == 9 && lo != 0 && tick % lo == 0) {
                    k.mRet = lo;
                    k.retCnt = lo;
                    retrig(k, true);
                }
                break;
            case 17:
                gvol = (k.mGvs >> 4) != 0 ? Math.min(64, gvol + (k.mGvs >> 4))
                                          : Math.max(0, gvol - (k.mGvs & 15));
                break;
            case 20:
                if (tick == x) release(k);
                break;
            case 25:
                k.pan = (k.mPanS >> 4) != 0 ? Math.min(255, k.pan + (k.mPanS >> 4))
                                            : Math.max(0, k.pan - (k.mPanS & 15));
                break;
            case 27: retrig(k, true); break;
            case 29: tremor(k); break;
            case 'D': volSlide(k); break;
            case 'E':
            case 'F':
                if (k.mUp < 0xE0) k.period = clamp(k.period + (f == 'E' ? k.mUp : -k.mUp) * 4);
                break;
            case 'G': tone(k, k.mTone); break;
            case 'H':
            case 'U': vibrato(k, true); break;
            case 'I': tremor(k); break;
            case 'J': arp(k, k.mArp); break;
            case 'K':
                vibrato(k, true);
                volSlide(k);
                break;
            case 'L':
                tone(k, k.mTone);
                volSlide(k);
                break;
            case 'N':
                hi = k.mChv >> 4;
                lo = k.mChv & 15;
                if (lo == 0) k.chv = Math.min(64, k.chv + hi);
                else if (hi == 0) k.chv = Math.max(0, k.chv - lo);
                break;
            case 'P':
                hi = k.mPanS >> 4;
                lo = k.mPanS & 15;
                if (lo == 0) k.pan = Math.max(0, k.pan - hi * 4);
                else if (hi == 0) k.pan = Math.min(255, k.pan + lo * 4);
                break;
            case 'Q': retrig(k, true); break;
            case 'R':
                k.volAdd = Tab.wave(k.treWave, k.trePos) * k.treDep >> 6;
                k.trePos = k.trePos + k.treSpd & 63;
                break;
            case 'T':
                if (x < 32) {
                    t = k.mTempo;
                    bpm = t < 16 ? Math.max(32, bpm - t) : Math.min(255, bpm + (t & 15));
                }
                break;
            case 'W':
                hi = k.mGvs >> 4;
                lo = k.mGvs & 15;
                if (lo == 0) gvol = Math.min(128, gvol + hi);
                else if (hi == 0) gvol = Math.max(0, gvol - lo);
                break;
            case 'Y': k.pbPos = k.pbPos + k.pbSpd & 63; break;
        }
        if (k.cutAt == tick) {
            if (st) cut(k);
            k.vol = 0;
        }
    }

    private void arp(Chan k, int x) {
        // FT2 counts down
        int t = xm ? (speed - tick) % 3 : tick % 3;
        k.arp = t == 0 ? 0 : t == 1 ? x >> 4 : x & 15;
    }

    private void update(Chan k, boolean muted) {
        Smp s = k.s;
        if (!k.on || s == null) {
            k.newL = k.newR = 0;
            return;
        }
        Ins n = k.ins;
        int env = 64, pan = k.pan, per = k.period + k.perAdd;
        if (n != null) {
            Env e = n.vol;
            if (e.on) {
                env = e.value(k.venv);
                int q = e.step(k.venv, k.key, !it);
                if (it && e.done(q)) {
                    if (env == 0) {
                        cut(k);
                        return;
                    }
                    k.fading = true;
                    q = e.x[e.n - 1];
                }
                if (!it && q > e.x[e.n - 1]) q = e.x[e.n - 1];
                k.venv = q;
            }
            e = n.pan;
            if (e.on) {
                int pv = e.value(k.penv) - 32;
                pan += pv * (128 - Math.abs(pan - 128)) >> 5;
                k.penv = Math.min(e.step(k.penv, k.key, !it), e.x[e.n - 1]);
            }
            e = n.pitch;
            if (e != null && e.on) {
                int pv = e.value(k.tenv) - 32;
                per -= m.linear ? pv * 32 : (int) ((long) per * pv * 32 / 1108);
                k.tenv = Math.min(e.step(k.tenv, k.key, false), e.x[e.n - 1]);
            }
            if (k.fading) {
                k.fade -= n.fade;
                if (k.fade <= 0) {
                    k.fade = 0;
                    if (it) {
                        cut(k);
                        return;
                    }
                }
            }
        } else if (k.fading) k.fade = 0;
        if (s.vibDepth > 0) {
            if (it) {
                k.avAmp = Math.min(s.vibDepth << 8, k.avAmp + s.vibSweep);
                k.avPos = k.avPos + s.vibRate & 255;
                per += Tab.wave(s.vibType > 3 ? 0 : s.vibType, k.avPos >> 2) * (k.avAmp >> 4) >> 12;
            } else {
                if (s.vibSweep == 0) k.avAmp = s.vibDepth << 8;
                else if (k.key) k.avAmp = Math.min(s.vibDepth << 8, k.avAmp + (s.vibDepth << 8) / s.vibSweep);
                k.avPos = k.avPos + s.vibRate & 255;
                int w = s.vibType == 1 ? 2 : s.vibType == 0 ? 0 : 1;
                int q = Tab.wave(w, k.avPos >> 2);
                if (s.vibType == 2) q = -q;
                per += (q >> 2) * k.avAmp >> 14;
            }
        }
        if (k.pbDep != 0 && k.fx == 'Y') pan += Tab.wave(k.pbWave, k.pbPos) * k.pbDep >> 5;
        if (k.gliss != 0 && k.fx == 3 && m.linear) per = (per + 32) / 64 * 64;
        k.step = step(per, k.arp);
        int v = Math.max(0, Math.min(64, k.vol + k.volAdd));
        int a = v * env * (k.fade >> 8);
        if (it) {
            a = (a >> 10) * gvol >> 7;
            a = a * s.gvol * k.chv >> 12;
            if (n != null) a = a * n.gvol >> 7;
            a >>= 1;
        } else a = (a >> 10) * gvol >> 7;
        if (muted) a = 0;
        if (ch == 1) {
            k.newL = a >> 1;
            k.newR = 0;
            return;
        }
        pan = 128 + (pan - 128) * separation / 100;
        if (pan < 0) pan = 0;
        else if (pan > 254) pan = 256;
        if (xm) {
            k.newL = a * Tab.SQRT[256 - pan] >> 8;
            k.newR = a * Tab.SQRT[pan] >> 8;
        } else {
            k.newL = a * (256 - pan) >> 8;
            k.newR = a * pan >> 8;
        }
    }

    private void mixVoice(Chan k, int[] out, int o, int n) {
        Smp s = k.s;
        while (n > 0 && k.on) {
            int step = two ? k.step << 1 : k.step, st = k.dir > 0 ? step : -step;
            long dist;
            if (k.dir > 0) dist = ((long) ((s.loop != 0 ? s.loopEnd : s.len) - k.pos) << 16) - k.frac;
            else dist = ((long) (k.pos - s.loopStart) << 16) + k.frac + 1;
            if (dist <= 0) {
                if (!wrap(k)) return;
                continue;
            }
            if (step <= 0) return;
            int run = dist >= (long) step * n ? n : (int) ((dist + step - 1) / step);
            // p must not overflow
            int lim = 0x7ffe0000 / step;
            if (run > lim) run = Math.max(1, lim);
            int vl = k.curL, vr = k.curR;
            boolean rmp = vl != k.newL || vr != k.newR;
            if (rmp) {
                if (k.ramp <= 0) k.ramp = ramp;
                run = Math.min(run, 8);
                int q = Math.max(1, k.ramp >> 3);
                vl += (k.newL - vl) / q;
                vr += (k.newR - vr) / q;
                if (q == 1) {
                    vl = k.newL;
                    vr = k.newR;
                }
                k.ramp -= run;
                k.curL = vl;
                k.curR = vr;
            }
            int b = k.pos, p = k.frac, e = o + run * ch;
            if (vl != 0 || vr != 0) {
                byte[] d = s.d8;
                short[] w = s.d16;
                if (ch == 2) {
                    if (d != null) {
                        if (interp)
                            for (int i = o; i < e; i += 2) {
                                int q = b + (p >> 16), a = d[q],
                                    v = (a << 8) + (d[q + 1] - a) * (p >> 8 & 255);
                                out[i] += v * vl;
                                out[i + 1] += v * vr;
                                p += st;
                            }
                        else
                            for (int i = o; i < e; i += 2) {
                                int v = d[b + (p >> 16)] << 8;
                                out[i] += v * vl;
                                out[i + 1] += v * vr;
                                p += st;
                            }
                    } else if (interp)
                        for (int i = o; i < e; i += 2) {
                            int q = b + (p >> 16), a = w[q],
                                v = a + ((w[q + 1] - a) * (p >> 1 & 32767) >> 15);
                            out[i] += v * vl;
                            out[i + 1] += v * vr;
                            p += st;
                        }
                    else
                        for (int i = o; i < e; i += 2) {
                            int v = w[b + (p >> 16)];
                            out[i] += v * vl;
                            out[i + 1] += v * vr;
                            p += st;
                        }
                } else if (d != null) {
                    if (interp)
                        for (int i = o; i < e; i++) {
                            int q = b + (p >> 16), a = d[q];
                            out[i] += ((a << 8) + (d[q + 1] - a) * (p >> 8 & 255)) * vl;
                            p += st;
                        }
                    else
                        for (int i = o; i < e; i++) {
                            out[i] += (d[b + (p >> 16)] << 8) * vl;
                            p += st;
                        }
                } else if (interp)
                    for (int i = o; i < e; i++) {
                        int q = b + (p >> 16), a = w[q];
                        out[i] += (a + ((w[q + 1] - a) * (p >> 1 & 32767) >> 15)) * vl;
                        p += st;
                    }
                else
                    for (int i = o; i < e; i++) {
                        out[i] += w[b + (p >> 16)] * vl;
                        p += st;
                    }
            } else p += st * run;
            k.pos = b + (p >> 16);
            k.frac = p & 65535;
            o = e;
            n -= run;
            if (k.dir > 0 ? k.pos >= (s.loop != 0 ? s.loopEnd : s.len) : k.pos < s.loopStart)
                if (!wrap(k)) return;
        }
    }

    private boolean wrap(Chan k) {
        Smp s = k.s;
        if (s.loop == 0) {
            k.on = false;
            k.curL = k.curR = 0;
            return false;
        }
        int l = s.loopEnd - s.loopStart;
        if (s.loop == 1) {
            k.pos = s.loopStart + (k.pos - s.loopStart) % l;
            return true;
        }
        if (k.dir > 0) {
            long over = ((long) (k.pos - s.loopEnd) << 16) + k.frac;
            over %= (long) l << 16;
            long p = ((long) s.loopEnd << 16) - 1 - over;
            k.pos = (int) (p >> 16);
            k.frac = (int) p & 65535;
            k.dir = -1;
        } else {
            long under = ((long) (s.loopStart - k.pos) << 16) - k.frac;
            under %= (long) l << 16;
            if (under < 0) under = 0;
            long p = ((long) s.loopStart << 16) + under;
            k.pos = (int) (p >> 16);
            k.frac = (int) p & 65535;
            k.dir = 1;
        }
        return true;
    }

    private int tickLen() {
        int t = rate * 5 + tfrac, d = Math.max(32, bpm) * 2;
        int l = t / d;
        if (half) l &= ~1;
        tfrac = t - l * d;
        return l;
    }

    public synchronized boolean slower() {
        if (interp) interp = false;
        else if (!half) half = true;
        else return false;
        return true;
    }

    public synchronized int pcm(byte[] b, int off, int n) {
        int done = 0;
        if (mix == null) {
            mixFrames = 512;
            mix = new int[mixFrames * ch];
        }
        while (done < n) {
            if (left == 0) {
                if (!tick()) break;
                left = tickLen();
            }
            int k = Math.min(Math.min(left, n - done), mixFrames);
            two = half && k > 1;
            if (two) k &= ~1;
            int kk = two ? k >> 1 : k, w = kk * ch;
            for (int i = 0; i < w; i++) mix[i] = 0;
            for (int i = 0; i < c.length; i++)
                if (c[i].on) mixVoice(c[i], mix, 0, kk);
            for (int i = 0; i < bg.length; i++)
                if (bg[i].on) mixVoice(bg[i], mix, 0, kk);
            if ((dcL | dcR) != 0) {
                for (int i = 0; i < w; i += ch) {
                    mix[i] += dcL;
                    if (ch == 2) mix[i + 1] += dcR;
                    dcL -= dcL >> 5;
                    dcR -= dcR >> 5;
                }
                if (Math.abs(dcL) < 4096) dcL = 0;
                if (Math.abs(dcR) < 4096) dcR = 0;
            }
            int g = gain, pk = 0;
            if (!two)
                for (int i = 0; i < w; i++) {
                    int v = (mix[i] >> 8) * g >> 8, a = v < 0 ? -v : v;
                    if (a > pk) pk = a;
                    if (v > 32767) v = 32767;
                    else if (v < -32768) v = -32768;
                    b[off++] = (byte) v;
                    b[off++] = (byte) (v >> 8);
                }
            else
                for (int q = 0; q < ch; q++) {
                    int l = q == 0 ? lastL : lastR, o = off + q * 2, s2 = ch * 2;
                    for (int i = q; i < w; i += ch) {
                        int v = (mix[i] >> 8) * g >> 8, a = v < 0 ? -v : v;
                        if (a > pk) pk = a;
                        if (v > 32767) v = 32767;
                        else if (v < -32768) v = -32768;
                        l = l + v >> 1;
                        b[o] = (byte) l;
                        b[o + 1] = (byte) (l >> 8);
                        o += s2;
                        b[o] = (byte) v;
                        b[o + 1] = (byte) (v >> 8);
                        o += s2;
                        l = v;
                    }
                    if (q == 0) lastL = l;
                    else lastR = l;
                }
            if (two) off += k * ch * 2;
            // too loud, turn it down and leave it there
            if (pk > 32767) gain = Math.max(8, g - 1 - g * (pk - 32767) / pk / 2);
            if (pk > peak) peak = pk;
            left -= k;
            done += k;
            frames += k;
        }
        return done;
    }

    final int[] ordTime = new int[256];

    long measure() {
        long t = 0;
        boolean l = loop;
        loop = false;
        reset(0, 0);
        tfrac = 0;
        int last = -1;
        while (tick()) {
            int o = evP[(evN - 1) % EV] >> 16;
            if (o > last && o < 256) {
                ordTime[o] = (int) t;
                last = o;
            }
            int f = tickLen();
            t += f;
            for (int i = 0; i < c.length; i++)
                if (c[i].on && c[i].s != null && c[i].s.loop == 0) {
                    Chan k = c[i];
                    long p = ((long) k.pos << 16) + k.frac + (long) k.step * f;
                    k.pos = (int) (p >> 16);
                    k.frac = (int) p & 65535;
                    if (k.pos >= k.s.len) k.on = false;
                }
            if (t > rate * 7200L) break;
        }
        reset(0, 0);
        tfrac = 0;
        frames = 0;
        evN = 0;
        loop = l;
        return t;
    }

    int eventAt(long f) {
        for (int i = evN - 1; i >= 0 && i > evN - EV; i--)
            if (evT[i % EV] <= f) return i % EV;
        return -1;
    }
}
