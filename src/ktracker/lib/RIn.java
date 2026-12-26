package ktracker.lib;

import java.io.IOException;
import java.io.InputStream;

public final class RIn {
    private final String path;
    private InputStream in;
    private byte[] buf;
    private long bufPos, streamPos, size;
    private int p, n;

    public RIn(String path) throws IOException { this(path, 8192); }

    public RIn(String path, int bufSize) throws IOException {
        this.path = path;
        in = Files.in(path);
        size = Files.size(path);
        buf = new byte[bufSize];
    }

    public long size() { return size; }

    public long pos() { return bufPos + p; }

    public boolean eof() { return pos() >= size; }

    public void seek(long to) throws IOException {
        if (to < 0) to = 0;
        if (to >= bufPos && to <= bufPos + n) {
            p = (int) (to - bufPos);
            return;
        }
        // JSR-75 streams can't go back, so open the file again
        if (to < streamPos) {
            in.close();
            in = Files.in(path);
            streamPos = 0;
        }
        while (streamPos < to) {
            long k = in.skip(to - streamPos);
            if (k <= 0) {
                if (in.read() < 0) break;
                k = 1;
            }
            streamPos += k;
        }
        bufPos = streamPos;
        p = n = 0;
    }

    public void skip(long k) throws IOException { seek(pos() + k); }

    private boolean fill() throws IOException {
        bufPos += n;
        p = n = 0;
        int k = in.read(buf, 0, buf.length);
        if (k <= 0) return false;
        streamPos += k;
        n = k;
        return true;
    }

    public int read() throws IOException {
        if (p >= n && !fill()) return -1;
        return buf[p++] & 255;
    }

    public int u8() throws IOException {
        if (p >= n && !fill()) throw new IOException("Unexpected end of file");
        return buf[p++] & 255;
    }

    public int read(byte[] d, int off, int len) throws IOException {
        int done = 0;
        while (done < len) {
            if (p >= n) {
                if (len - done >= buf.length) {
                    bufPos += n;
                    p = n = 0;
                    int k = in.read(d, off + done, len - done);
                    if (k <= 0) break;
                    streamPos += k;
                    bufPos += k;
                    done += k;
                    continue;
                }
                if (!fill()) break;
            }
            int k = Math.min(n - p, len - done);
            System.arraycopy(buf, p, d, off + done, k);
            p += k;
            done += k;
        }
        return done;
    }

    public void full(byte[] d, int off, int len) throws IOException {
        if (read(d, off, len) != len) throw new IOException("Unexpected end of file");
    }

    public byte[] bytes(int len) throws IOException {
        byte[] d = new byte[len];
        full(d, 0, len);
        return d;
    }

    public int le16() throws IOException {
        int a = u8();
        return a | u8() << 8;
    }

    public int le32() throws IOException {
        int a = le16();
        return a | le16() << 16;
    }

    public int be16() throws IOException {
        int a = u8();
        return a << 8 | u8();
    }

    public int be32() throws IOException {
        int a = be16();
        return a << 16 | be16();
    }

    public String str(int len) throws IOException { return Str.ascii(bytes(len), 0, len); }

    public void close() {
        try {
            if (in != null) in.close();
        } catch (Exception e) {}
        in = null;
    }
}
