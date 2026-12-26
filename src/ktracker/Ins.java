package ktracker;

final class Ins {
    String name = "";
    short[] map = new short[120];
    byte[] trans;
    Env vol = new Env(), pan = new Env(), pitch;
    int fade;
    int gvol = 128, defPan = -1;
    int nna, dct, dca;

    static Ins single(int smp, String name) {
        Ins i = new Ins();
        i.name = name;
        for (int k = 0; k < 120; k++) i.map[k] = (short) smp;
        return i;
    }
}
