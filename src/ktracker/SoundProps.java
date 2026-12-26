package ktracker;

import ktracker.lib.AudioOut;
import ktracker.lib.Props;
import ktracker.lib.Store;

final class SoundProps extends Props {
    private static final int[] CHUNK = {400, 700, 1000, 1500, 2000, 3000}, FADE = {0, 10, 20, 40, 60, 100},
                               GAIN = {40, 60, 80, 100, 130, 170, 220}, HEAP = {800, 1500, 2500, 3500, 4500};

    SoundProps() {
        super("Sound settings");
        add("Sample rate");
        add("Channels");
        add("Interpolation");
        add("Stereo width");
        add("Amplify");
        add("Loop song");
        add("Buffer");
        add("Crossfade");
        add("Start lead");
        add("Sample memory");
    }

    protected String value(int i) {
        switch (i) {
            case 0: return KTracker.rate() + " Hz";
            case 1: return KTracker.stereo() ? "Stereo" : "Mono";
            case 2: return Store.get("interp", 1) != 0 ? "Linear" : "Off (Amiga)";
            case 3: return Store.get("sep", 60) + "%";
            case 4: return Store.get("gain", 100) + "%";
            case 5: return Store.get("loop", 1) != 0 ? "On" : "Off";
            case 6: return Store.get("chunk", 1000) + " ms";
            case 7: return Store.get("fade", 40) + " ms";
            case 8: return Store.get("lead", 15) + " ms";
            default: return Store.get("heap", 2500) + " KB";
        }
    }

    protected void change(int i, int d) {
        switch (i) {
            case 0: Store.put("rate", next(KTracker.RATES, KTracker.rate(), d)); break;
            case 1: Store.put("stereo", KTracker.stereo() ? 0 : 1); break;
            case 2: Store.put("interp", 1 - Store.get("interp", 1)); break;
            case 3: Store.put("sep", step(Store.get("sep", 60) / 10, d, 0, 10) * 10); break;
            case 4: Store.put("gain", next(GAIN, Store.get("gain", 100), d)); break;
            case 5: Store.put("loop", 1 - Store.get("loop", 1)); break;
            case 6: Store.put("chunk", next(CHUNK, Store.get("chunk", 1000), d)); break;
            case 7: Store.put("fade", next(FADE, Store.get("fade", 40), d)); break;
            case 8:
                Store.put("lead", step(Store.get("lead", 15) / 5, d, -4, 20) * 5);
                AudioOut.lead = Store.get("lead", 15);
                break;
            default: Store.put("heap", next(HEAP, Store.get("heap", 2500), d));
        }
    }

    public void closed() {
        if (KTracker.playing()) {
            int e = KTracker.now();
            KTracker.start(e < 0 || KTracker.play.patternOnly ? 0 : KTracker.play.evP[e] >> 16, 0, -1);
        }
    }
}
