package ktracker.lib;

import javax.microedition.lcdui.Graphics;

public abstract class Task extends View implements Runnable {
    public volatile int pos, max = 100;
    public volatile String note = "";
    public volatile boolean cancel;
    private final String title;
    private final Act act;
    private final int id;
    private long t0;
    private boolean done;

    public Task(String title, Act a, int id) {
        this.title = title;
        act = a;
        this.id = id;
        popup = true;
        left = null;
        right = "Cancel";
    }

    protected abstract Object work() throws Exception;

    public final void begin() {
        t0 = System.currentTimeMillis();
        UI.push(this);
        new Thread(this).start();
    }

    public final void run() {
        Object r = null;
        try {
            r = work();
        } catch (OutOfMemoryError e) {
            System.gc();
            r = new Exception("Out of memory");
        } catch (Exception e) {
            r = e;
        } catch (Throwable e) {
            r = new Exception(e.toString());
        }
        done = true;
        UI.remove(this);
        final Object res = r;
        if (act != null && !(cancel && !(r instanceof Exception) && r == null)) {
            UI.later(new Runnable() {
                public void run() {
                    try {
                        act.act(id, res);
                    } catch (Throwable e) {
                        UI.crash(e);
                    }
                }
            });
        }
    }

    public int delay() { return 250; }

    public void tick() { dirty(); }

    public void softRight() {
        if (!done) {
            cancel = true;
            note = "Stopping...";
            dirty();
        }
    }

    public void paint(Graphics g, int w, int h) {
        int fh = UI.font.getHeight(), mh = fh * 3 + 30, y = (h - mh) / 2;
        UI.panel(g, 6, y, w - 12, mh);
        g.setFont(UI.bold);
        g.setColor(UI.accent);
        g.drawString(UI.fit(title, UI.bold, w - 28), 14, y + 5, 20);
        g.setFont(UI.font);
        g.setColor(UI.FG);
        g.drawString(UI.fit(note, UI.font, w - 28), 14, y + fh + 9, 20);
        int bw = w - 28, by = y + fh * 2 + 14, m = Math.max(1, max), p = Math.min(m, Math.max(0, pos));
        g.setColor(UI.LINE);
        g.fillRect(14, by, bw, 8);
        g.setColor(UI.accent);
        g.fillRect(14, by, (int) ((long) bw * p / m), 8);
        int el = (int) (System.currentTimeMillis() - t0);
        String s = (int) (100L * p / m) + "%";
        if (p > 0 && el > 3000) s += "   " + Str.time((int) ((long) el * (m - p) / p / 1000)) + " left";
        g.setColor(UI.DIM);
        g.drawString(s, 14, by + 10, 20);
    }
}
