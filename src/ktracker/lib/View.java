package ktracker.lib;

import javax.microedition.lcdui.Graphics;

public abstract class View {
    public String left = "Menu", mid, right = "Back";
    public boolean popup;

    public abstract void paint(Graphics g, int w, int h);

    public void live(Graphics g, int w, int h) { paint(g, w, h); }

    public int liveTop() { return 0; }

    public void key(int k, boolean rep) {}

    public void keyUp(int k) {}

    public boolean tap(int x, int y) { return false; }

    public int delay() { return 0; }

    public void tick() {}

    public Menu menu() { return null; }

    public void softLeft() {
        Menu m = menu();
        if (m != null) UI.push(m);
    }

    public void softRight() { UI.pop(); }

    public void closed() {}

    public void shown() {}

    public final void dirty() { UI.dirty(); }
}
