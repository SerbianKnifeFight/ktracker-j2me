package ktracker.lib;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Vector;

import javax.microedition.rms.RecordStore;
import javax.microedition.rms.RecordStoreException;

// for phones without JSR-75: every file is a record store, record 1 is the length
final class AppDisk extends Disk {
    static final String ROOT = "file:///App/";
    private static final int PART = 8192;

    private static String key(String path) {
        String s = "=" + Str.name(path);
        if (s.length() <= 32) return s;
        // names can't be longer than 32
        String e = "." + Str.ext(s);
        return s.substring(0, 32 - e.length()) + e;
    }

    private static IOException wrap(RecordStoreException e) {
        return new IOException("Phone storage: " + e.getMessage());
    }

    Vector roots() {
        Vector v = new Vector();
        v.addElement(ROOT);
        return v;
    }

    Vector names(String dir) {
        Vector v = new Vector();
        String[] s = RecordStore.listRecordStores();
        for (int i = 0; s != null && i < s.length; i++)
            if (s[i].startsWith("=")) v.addElement(s[i].substring(1));
        return v;
    }

    boolean exists(String path) {
        if (path.endsWith("/")) return path.equals(ROOT);
        String k = key(path);
        String[] s = RecordStore.listRecordStores();
        for (int i = 0; s != null && i < s.length; i++)
            if (s[i].equals(k)) return true;
        return false;
    }

    long size(String path) throws IOException {
        try {
            RecordStore r = RecordStore.openRecordStore(key(path), false);
            try {
                return len(r);
            } finally {
                r.closeRecordStore();
            }
        } catch (RecordStoreException e) {
            throw wrap(e);
        }
    }

    private static int len(RecordStore r) throws RecordStoreException {
        byte[] b = r.getRecord(1);
        return (b[0] & 255) << 24 | (b[1] & 255) << 16 | (b[2] & 255) << 8 | b[3] & 255;
    }

    void delete(String path) throws IOException {
        try {
            if (exists(path)) RecordStore.deleteRecordStore(key(path));
        } catch (RecordStoreException e) {
            throw wrap(e);
        }
    }

    void rename(String path, String name) throws IOException {
        InputStream i = in(path);
        OutputStream o = out(ROOT + name);
        byte[] b = new byte[PART];
        int k;
        while ((k = i.read(b)) > 0) o.write(b, 0, k);
        i.close();
        o.close();
        delete(path);
    }

    void mkdir(String path) {}

    InputStream in(String path) throws IOException { return new In(key(path)); }

    OutputStream out(String path) throws IOException {
        delete(path);
        return new Out(key(path));
    }

    private static final class In extends InputStream {
        private RecordStore r;
        private final byte[] b = new byte[PART];
        private int part = 1, p, n;
        private final int parts;

        In(String k) throws IOException {
            try {
                r = RecordStore.openRecordStore(k, false);
                parts = r.getNumRecords();
            } catch (RecordStoreException e) {
                throw wrap(e);
            }
        }

        private boolean fill() throws IOException {
            if (part >= parts) return false;
            try {
                n = r.getRecord(++part, b, 0);
            } catch (RecordStoreException e) {
                throw wrap(e);
            }
            p = 0;
            return n > 0;
        }

        public int read() throws IOException { return p < n || fill() ? b[p++] & 255 : -1; }

        public int read(byte[] d, int o, int c) throws IOException {
            if (p >= n && !fill()) return -1;
            c = Math.min(c, n - p);
            System.arraycopy(b, p, d, o, c);
            p += c;
            return c;
        }

        public long skip(long c) throws IOException {
            if (p >= n && !fill()) return 0;
            int k = (int) Math.min(c, n - p);
            p += k;
            return k;
        }

        public void close() throws IOException {
            try {
                if (r != null) r.closeRecordStore();
            } catch (RecordStoreException e) {}
            r = null;
        }
    }

    private static final class Out extends OutputStream {
        private RecordStore r;
        private final byte[] b = new byte[PART];
        private int n, total;

        Out(String k) throws IOException {
            try {
                r = RecordStore.openRecordStore(k, true);
                r.addRecord(new byte[4], 0, 4);
            } catch (RecordStoreException e) {
                throw wrap(e);
            }
        }

        private void part() throws IOException {
            if (n == 0) return;
            try {
                r.addRecord(b, 0, n);
            } catch (RecordStoreException e) {
                throw wrap(e);
            }
            total += n;
            n = 0;
        }

        public void write(int v) throws IOException {
            if (n == PART) part();
            b[n++] = (byte) v;
        }

        public void write(byte[] d, int o, int c) throws IOException {
            while (c > 0) {
                if (n == PART) part();
                int k = Math.min(c, PART - n);
                System.arraycopy(d, o, b, n, k);
                n += k;
                o += k;
                c -= k;
            }
        }

        public void close() throws IOException {
            if (r == null) return;
            try {
                part();
                r.setRecord(1,
                        new byte[] {(byte) (total >> 24), (byte) (total >> 16), (byte) (total >> 8),
                                (byte) total},
                        0, 4);
            } catch (RecordStoreException e) {
                throw wrap(e);
            } finally {
                try {
                    r.closeRecordStore();
                } catch (RecordStoreException e) {}
                r = null;
            }
        }
    }
}
