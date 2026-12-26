package ktracker;

import ktracker.lib.Act;
import ktracker.lib.Props;
import ktracker.lib.UI;

final class SongProps extends Props implements Act {
    SongProps() {
        super("Song settings");
        add("Title");
        add("Tempo (BPM)");
        add("Speed (ticks/row)");
        add("Channels");
        add("Slides");
        add("Global volume");
        add("Restart at");
        add("Order list");
    }

    protected String value(int i) {
        Module m = KTracker.mod;
        switch (i) {
            case 0: return m.title;
            case 1: return "" + m.bpm;
            case 2: return "" + m.speed;
            case 3: return "" + m.channels;
            case 4: return m.linear ? "Linear" : "Amiga";
            case 5: return "" + m.gvol;
            case 6: return "" + m.restart;
            default: return m.nOrders + " >";
        }
    }

    protected void change(int i, int d) {
        Module m = KTracker.mod;
        if (i > 0 && i < 7) KTracker.changed = true;
        switch (i) {
            case 0:
                if (d == 0) UI.input("Title", m.title, 20, this, 1);
                break;
            case 1: m.bpm = step(m.bpm, d, 32, 255); break;
            case 2: m.speed = step(m.speed, d, 1, 31); break;
            case 3:
                KTracker.stop();
                KTracker.play = null;
                if (m.type != Module.XM) m.toXM();
                m.setChannels(step(m.channels / 2, d, 1, 16) * 2);
                break;
            case 4: m.linear = !m.linear; break;
            case 5: m.gvol = step(m.gvol, d, 0, 64); break;
            case 6: m.restart = step(m.restart, d, 0, m.nOrders - 1); break;
            default:
                if (d >= 0) UI.push(new OrderView());
        }
    }

    public void act(int id, Object o) {
        KTracker.mod.title = (String) o;
        KTracker.changed = true;
    }
}
