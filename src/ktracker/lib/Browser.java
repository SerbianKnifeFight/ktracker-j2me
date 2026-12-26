package ktracker.lib;

import java.util.Vector;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.TextField;

public final class Browser extends ListView implements Act {
    private String dir;
    private final String exts, key;
    private boolean busy;
    public Browser(String title, String exts, String key, Act a, int id) {
        super(title, a, id);
        this.exts = exts;
        this.key = key;
        left = "Menu";
        right = "Cancel";
        String d = Store.get("dir." + key, null);
        if (d == null || !Files.card()) d = Files.home();
        go(d, null);
    }

    private void go(final String d, final String focus) {
        busy = true;
        new Thread() {
            public void run() {
                Vector v;
                String cur = d;
                try {
                    v = d == null ? Files.roots() : Files.list(d, exts);
                } catch (Exception e) {
                    cur = null;
                    v = Files.roots();
                }
                dir = cur;
                if (cur != null) v.insertElementAt("..", 0);
                items = v;
                top = sel = 0;
                if (cur != null && v.size() > 1) sel = 1;
                if (focus != null)
                    for (int i = 0; i < v.size(); i++)
                        if (v.elementAt(i).equals(focus)) sel = i;
                if (cur != null) Store.put("dir." + key, cur);
                busy = false;
                dirty();
            }
        }.start();
    }

    protected String label(int i) {
        String s = (String) items.elementAt(i);
        return s.startsWith("file:///") ? s.substring(8) : s;
    }

    protected int color(int i) {
        String s = (String) items.elementAt(i);
        return s.endsWith("/") || s.equals("..") ? UI.accent : UI.FG;
    }

    public void paint(Graphics g, int w, int h) {
        super.paint(g, w, h);
        g.setFont(UI.font);
        String d = dir == null ? "Memory" : dir.substring(8);
        int mx = Math.max(8, (w - UI.bold.stringWidth(title) - 20) / 4);
        if (d.length() > mx) d = ".." + d.substring(d.length() - mx + 2);
        BFont.TINY.draw(g, d, w - 4 - 4 * d.length(), 7, UI.DIM);
        if (busy) {
            g.setColor(UI.DIM);
            g.drawString("Reading...", w / 2, h / 2, 17);
        }
    }

    private void up() {
        if (dir == null || !Files.card()) {
            UI.pop();
            return;
        }
        String p = Str.dir(dir);
        go(p.length() <= 8 ? null : p, Str.name(dir) + "/");
    }

    public void key(int k, boolean rep) {
        if (busy) return;
        if (k == UI.K_LEFT) up();
        else if (k == UI.K_RIGHT) {
            String s = cur();
            if (s != null && s.endsWith("/")) choose();
        } else super.key(k, rep);
    }

    private String cur() { return items.size() == 0 ? null : (String) items.elementAt(sel); }

    protected void choose() {
        String s = cur();
        if (s == null) return;
        if (s.equals("..")) up();
        else if (dir == null) go(s, null);
        else if (s.endsWith("/")) go(dir + s, null);
        else {
            UI.pop();
            act.act(id, dir + s);
        }
    }

    public Menu menu() {
        Menu m = new Menu("Files", this);
        String s = cur();
        if (dir != null) {
            if (Files.card()) m.add("New folder", 1);
            if (s != null && !s.equals("..")) m.add("Rename", 2).add("Delete", 3);
        }
        if (dir != null) m.add("Get from the web", 6);
        return Files.card() ? m.add("Go to KTracker folder", 5) : m;
    }

    public void act(int i, Object o) {
        if (i == 5) go(Files.home(), null);
        else if (i == 6) UI.input("Web address", Store.get("url", "http://"), 200, TextField.URL, this, 14);
        else if (i == 14) {
            final String u = (String) o;
            Store.put("url", u);
            int q = u.indexOf('?');
            String n = Str.name(q < 0 ? u : u.substring(0, q));
            final String f = n.length() == 0 ? "download" : n;
            new Task("Downloading", this, 15) {
                protected Object work() throws Exception {
                    return Files.download(u, dir + f, this) > 0 ? f : null;
                }
            }.begin();
        } else if (i == 15) {
            if (o instanceof Exception) UI.error((Exception) o);
            else go(dir, (String) o);
        } else if (i == 1) UI.input("Folder name", "New", 40, this, 11);
        else if (i == 2) UI.input("New name", Str.name(cur()), 60, this, 12);
        else if (i == 3) UI.ask("Delete?", cur(), this, 13);
        else if (i == 11) {
            Files.mkdir(dir + o);
            go(dir, o + "/");
        } else if (i == 12) {
            try {
                Files.rename(dir + cur(), (String) o);
            } catch (Exception e) {
                UI.error(e);
            }
            go(dir, (String) o);
        } else if (i == 13) {
            Files.delete(dir + cur());
            go(dir, null);
        }
    }
}
