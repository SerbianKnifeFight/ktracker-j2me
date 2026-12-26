package ktracker.lib;

import javax.microedition.lcdui.Canvas;

public final class Keys {
    public static final int UP = -1, DOWN = -2, LEFT = -3, RIGHT = -4, FIRE = -5, SOFT1 = -6, SOFT2 = -7,
                            CLEAR = -8, BACK = -11, VOLUP = -36, VOLDOWN = -37;
    // from, to. Everything gets the codes of Sony Ericsson
    private static final int[] SAME = {-21, SOFT1, -22, SOFT2, 21, SOFT1, 22, SOFT2, -202, SOFT1, -203, SOFT2,
            -204, CLEAR, -12, CLEAR, 8, CLEAR, 127, CLEAR, -13, VOLUP, -14, VOLDOWN};
    private static final int[] from = new int[24], to = new int[24];
    private static int known;

    private Keys() {}

    public static int of(Canvas c, int k) {
        if (k >= '0' && k <= '9' || k == '*' || k == '#') return k;
        for (int i = 0; i < known; i++)
            if (from[i] == k) return to[i];
        int r = find(c, k);
        if (known < from.length) {
            from[known] = k;
            to[known++] = r;
        }
        return r;
    }

    private static int find(Canvas c, int k) {
        int up = 0;
        try {
            up = c.getKeyCode(Canvas.UP);
        } catch (Exception e) {}
        // Siemens
        if (up == -59) {
            if (k == -1) return SOFT1;
            if (k == -4) return SOFT2;
        }
        try {
            // first, because on Motorola -6 is down
            switch (c.getGameAction(k)) {
                case Canvas.UP: return UP;
                case Canvas.DOWN: return DOWN;
                case Canvas.LEFT: return LEFT;
                case Canvas.RIGHT: return RIGHT;
                case Canvas.FIRE: return FIRE;
            }
        } catch (Exception e) {}
        String n = null;
        try {
            n = c.getKeyName(k);
        } catch (Exception e) {}
        if (n != null) {
            n = n.toUpperCase();
            if (n.indexOf("SOFT") >= 0) {
                if (n.indexOf("LEFT") >= 0 || n.indexOf('1') >= 0) return SOFT1;
                if (n.indexOf("RIGHT") >= 0 || n.indexOf('2') >= 0) return SOFT2;
            }
            if (n.indexOf("CLEAR") >= 0 || n.indexOf("DELETE") >= 0 || n.indexOf("BACKSPACE") >= 0)
                return CLEAR;
        }
        String p = System.getProperty("microedition.platform");
        if (p != null) {
            p = p.toUpperCase();
            if (p.indexOf("SAGEM") >= 0 && (k == SOFT1 || k == SOFT2)) return k == SOFT1 ? SOFT2 : SOFT1;
            if (p.indexOf("A1000") >= 0 || p.indexOf("A920") >= 0) {
                if (k == -10) return SOFT1;
                if (k == -11) return SOFT2;
            }
        }
        for (int i = 0; i < SAME.length; i += 2)
            if (SAME[i] == k) return SAME[i + 1];
        return k;
    }
}
