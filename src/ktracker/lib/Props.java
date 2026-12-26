package ktracker.lib;

public abstract class Props extends ListView {
    public Props(String title) {
        super(title, null, 0);
        mid = "Change";
    }

    public final void add(String name) { items.addElement(name); }

    protected abstract String value(int i);

    protected abstract void change(int i, int dir);

    public void key(int k, boolean rep) {
        if (items.size() == 0) return;
        if (k == UI.K_LEFT) change(sel, -1);
        else if (k == UI.K_RIGHT) change(sel, 1);
        else if (k == UI.K_FIRE) {
            if (!rep) change(sel, 0);
        } else {
            super.key(k, rep);
            return;
        }
        dirty();
    }

    public static int step(int v, int dir, int lo, int hi) {
        v += dir == 0 ? 1 : dir;
        return v > hi ? lo : v < lo ? hi : v;
    }

    public static int next(int[] t, int v, int dir) {
        int k = 0;
        for (int i = 0; i < t.length; i++)
            if (t[i] == v) k = i;
        return t[step(k, dir, 0, t.length - 1)];
    }
}
