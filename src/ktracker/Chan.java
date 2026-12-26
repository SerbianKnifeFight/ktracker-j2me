package ktracker;

final class Chan {
    Smp s;
    Ins ins;
    int insNo, smpNo;
    boolean on, key, fading;
    int pos, frac, dir = 1, step;
    int vol, pan = 128, fade = 65536, venv, penv, tenv;
    int curL, curR, newL, newR, ramp;
    int avPos, avAmp;
    int note, real, period, target;
    int chan;

    int fx, prm, vc, delay, dNote, dIns;
    int perAdd, volAdd, arp;
    int cutAt;

    int mUp, mDn, mTone, mVol, mOff, mPanS, mRet, mTrem, mSh, mFUp, mFDn, mVUp, mVDn, mGvs, mXf, mChv, mArp,
            mTempo;
    int vibPos, vibSpd, vibDep, vibWave, trePos, treSpd, treDep, treWave, pbPos, pbSpd, pbDep, pbWave;
    int retCnt, tremCnt, loopRow, loopCnt, gliss;
    boolean fineVib;
    int chv = 64;

    int level() { return newL + newR; }

    void voice(Chan o) {
        s = o.s;
        ins = o.ins;
        insNo = o.insNo;
        smpNo = o.smpNo;
        on = o.on;
        key = o.key;
        fading = o.fading;
        pos = o.pos;
        frac = o.frac;
        dir = o.dir;
        step = o.step;
        vol = o.vol;
        pan = o.pan;
        fade = o.fade;
        venv = o.venv;
        penv = o.penv;
        tenv = o.tenv;
        curL = o.curL;
        curR = o.curR;
        newL = o.newL;
        newR = o.newR;
        ramp = o.ramp;
        avPos = o.avPos;
        avAmp = o.avAmp;
        note = o.note;
        real = o.real;
        period = o.period;
        chv = o.chv;
        chan = o.chan;
        perAdd = volAdd = arp = 0;
    }
}
