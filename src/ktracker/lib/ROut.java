package ktracker.lib;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;

public final class ROut extends OutputStream {
    private OutputStream out;
    private byte[] buf = new byte[4096];
    private int n;
    private long count;
    private ByteArrayOutputStream mem;

    public ROut(String path) throws IOException { out = Files.out(path); }

    public ROut() { out = mem = new ByteArrayOutputStream(); }

    public long count() { return count; }

    public void write(int b) throws IOException {
        if (n == buf.length) flushBuf();
        buf[n++] = (byte) b;
        count++;
    }

    public void write(byte[] b) throws IOException { write(b, 0, b.length); }

    public void write(byte[] b, int off, int len) throws IOException {
        count += len;
        if (len >= buf.length) {
            flushBuf();
            out.write(b, off, len);
            return;
        }
        if (n + len > buf.length) flushBuf();
        System.arraycopy(b, off, buf, n, len);
        n += len;
    }

    private void flushBuf() throws IOException {
        if (n > 0) {
            out.write(buf, 0, n);
            n = 0;
        }
    }

    public void le16(int v) throws IOException {
        write(v);
        write(v >> 8);
    }

    public void le32(int v) throws IOException {
        le16(v);
        le16(v >> 16);
    }

    public void be16(int v) throws IOException {
        write(v >> 8);
        write(v);
    }

    public void be32(int v) throws IOException {
        be16(v >> 16);
        be16(v);
    }

    public void str(String s, int len) throws IOException {
        for (int i = 0; i < len; i++) write(i < s.length() ? s.charAt(i) : 0);
    }

    public void ascii(String s) throws IOException { str(s, s.length()); }

    public byte[] toByteArray() throws IOException {
        flushBuf();
        return mem.toByteArray();
    }

    public void close() throws IOException {
        try {
            flushBuf();
        } finally {
            out.close();
        }
    }
}
