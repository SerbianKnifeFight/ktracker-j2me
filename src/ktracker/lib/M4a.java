package ktracker.lib;

import java.io.IOException;

public final class M4a {
    private final String path, tmp;
    private final ROut data;
    private final int rate;
    private final byte[] config;
    private int[] size = new int[256];
    private int n, total, max;

    // the index has to be in front of the data, so the packets wait in a temporary file
    public M4a(String path, int rate, byte[] config) throws IOException {
        this.path = path;
        this.rate = rate;
        this.config = config;
        tmp = path + ".tmp";
        data = new ROut(tmp);
    }

    public void add(byte[] b, int len) throws IOException {
        if (n == size.length) {
            int[] a = new int[n * 2];
            System.arraycopy(size, 0, a, 0, n);
            size = a;
        }
        size[n++] = len;
        total += len;
        max = Math.max(max, len);
        data.write(b, 0, len);
    }

    public void abort() {
        try {
            data.close();
        } catch (IOException e) {}
        Files.delete(tmp);
    }

    public void finish() throws IOException {
        data.close();
        ROut o = new ROut(path);
        try {
            byte[] f = ftyp(), m = moov(0);
            m = moov(f.length + m.length + 8);
            o.write(f);
            o.write(m);
            o.be32(total + 8);
            o.ascii("mdat");
            RIn in = new RIn(tmp, 512);
            byte[] b = new byte[16384];
            int k;
            while ((k = in.read(b, 0, b.length)) > 0) o.write(b, 0, k);
            in.close();
        } finally {
            o.close();
        }
        Files.delete(tmp);
    }

    private static byte[] box(String type, ROut body) throws IOException {
        byte[] b = body.toByteArray();
        ROut o = new ROut();
        o.be32(b.length + 8);
        o.ascii(type);
        o.write(b);
        return o.toByteArray();
    }

    private static ROut ints(int[] v) throws IOException {
        ROut o = new ROut();
        for (int i = 0; i < v.length; i++) o.be32(v[i]);
        return o;
    }

    private static byte[] ftyp() throws IOException {
        ROut o = new ROut();
        o.ascii("mp42");
        o.be32(0);
        o.ascii("mp423gp4isom");
        return box("ftyp", o);
    }

    private static void matrix(ROut o) throws IOException {
        o.write(ints(new int[] {65536, 0, 0, 0, 65536, 0, 0, 0, 1 << 30}).toByteArray());
    }

    private byte[] moov(int base) throws IOException {
        int ms = (int) (n * 1024000L / rate);
        ROut mvhd = ints(new int[] {0, 0, 0, 1000, ms, 0x10000, 0x1000000, 0, 0});
        matrix(mvhd);
        mvhd.write(new byte[24]);
        mvhd.be32(2);
        ROut tkhd = ints(new int[] {1, 0, 0, 1, 0, ms, 0, 0, 0, 0x1000000});
        matrix(tkhd);
        tkhd.write(new byte[8]);
        ROut hdlr = ints(new int[] {0, 0, 0x736f756e, 0, 0, 0});
        hdlr.ascii("KTracker");
        hdlr.write(0);
        ROut dref = ints(new int[] {0, 1, 12});
        dref.ascii("url ");
        dref.be32(1);
        ROut stsz = ints(new int[] {0, 0, n});
        for (int i = 0; i < n; i++) stsz.be32(size[i]);

        ROut stbl = new ROut();
        stbl.write(box("stsd", stsd()));
        stbl.write(box("stts", ints(new int[] {0, 1, n, 1024})));
        stbl.write(box("stsc", ints(new int[] {0, 1, 1, n, 1})));
        stbl.write(box("stsz", stsz));
        stbl.write(box("stco", ints(new int[] {0, 1, base})));
        ROut minf = new ROut();
        minf.write(box("smhd", ints(new int[2])));
        ROut dinf = new ROut();
        dinf.write(box("dref", dref));
        minf.write(box("dinf", dinf));
        minf.write(box("stbl", stbl));
        ROut mdia = new ROut();
        mdia.write(box("mdhd", ints(new int[] {0, 0, 0, rate, n * 1024, 0x55C40000})));
        mdia.write(box("hdlr", hdlr));
        mdia.write(box("minf", minf));
        ROut trak = new ROut();
        trak.write(box("tkhd", tkhd));
        trak.write(box("mdia", mdia));
        ROut moov = new ROut();
        moov.write(box("mvhd", mvhd));
        moov.write(box("trak", trak));
        return box("moov", moov);
    }

    private ROut stsd() throws IOException {
        ROut a = ints(new int[] {0, 1, 0, 0, 2 << 16 | 16, 0, rate << 16});
        a.write(box("esds", esds()));
        ROut o = ints(new int[] {0, 1});
        o.write(box("mp4a", a));
        return o;
    }

    private ROut esds() throws IOException {
        int bps = (int) (total * 8L * rate / (n * 1024L)), c = config.length;
        ROut o = ints(new int[] {0});
        o.write(3);
        len(o, 3 + 5 + 13 + 5 + c + 6);
        o.be16(1);
        o.write(0);
        o.write(4);
        len(o, 13 + 5 + c);
        o.write(0x40);
        o.write(0x15);
        o.write(max >> 16);
        o.be16(max);
        o.be32(bps * 2);
        o.be32(bps);
        o.write(5);
        len(o, c);
        o.write(config);
        o.write(6);
        len(o, 1);
        o.write(2);
        return o;
    }

    private static void len(ROut o, int n) throws IOException { o.be32(0x80808000 | n); }
}
