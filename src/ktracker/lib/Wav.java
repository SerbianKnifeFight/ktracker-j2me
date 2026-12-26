package ktracker.lib;

import java.io.IOException;

public final class Wav {
    public int rate, ch, bits, frames;
    public byte[] d8;
    public short[] d16;
    public int loopStart, loopEnd;

    public static void header(byte[] b, int rate, int ch, int bits, int dataLen) {
        Str.put(b, 0, "RIFF", 4);
        le(b, 4, 36 + dataLen, 4);
        Str.put(b, 8, "WAVEfmt ", 8);
        le(b, 16, 16, 4);
        le(b, 20, 1, 2);
        le(b, 22, ch, 2);
        le(b, 24, rate, 4);
        le(b, 28, rate * ch * bits / 8, 4);
        le(b, 32, ch * bits / 8, 2);
        le(b, 34, bits, 2);
        Str.put(b, 36, "data", 4);
        le(b, 40, dataLen, 4);
    }

    private static void le(byte[] b, int o, int v, int n) {
        for (int i = 0; i < n; i++) {
            b[o + i] = (byte) v;
            v >>= 8;
        }
    }

    public static Wav read(RIn in, int maxFrames) throws IOException {
        if (in.be32() != 0x52494646) throw new IOException("Not a WAV file");
        in.le32();
        in.be32();
        Wav w = new Wav();
        int fmt = 0;
        while (!in.eof()) {
            int id = in.be32(), len = in.le32();
            long next = in.pos() + len + (len & 1);
            if (id == 0x666d7420) {
                fmt = in.le16();
                w.ch = in.le16();
                w.rate = in.le32();
                in.skip(6);
                w.bits = in.le16();
                if (fmt == 0xFFFE && len >= 26) {
                    in.skip(8);
                    fmt = in.le16();
                }
            } else if (id == 0x64617461) {
                if (fmt != 1 || w.bits < 8 || w.bits > 32)
                    throw new IOException("Only PCM WAV files can be loaded");
                int bs = w.bits / 8, fr = Math.min(maxFrames, len / bs / w.ch);
                w.frames = fr;
                if (bs == 1) w.d8 = new byte[fr];
                else w.d16 = new short[fr];
                for (int i = 0; i < fr; i++) {
                    int s = 0;
                    for (int c = 0; c < w.ch; c++) {
                        int v = 0;
                        if (bs == 1) v = in.u8() - 128 << 8;
                        else {
                            for (int k = 2; k < bs; k++) in.u8();
                            v = (short) in.le16();
                        }
                        s += v;
                    }
                    s /= w.ch;
                    if (w.d8 != null) w.d8[i] = (byte) (s >> 8);
                    else w.d16[i] = (short) s;
                }
            } else if (id == 0x736d706c && len >= 60) {
                in.skip(44);
                w.loopStart = in.le32();
                w.loopEnd = in.le32() + 1;
            }
            in.seek(next);
        }
        if (w.d8 == null && w.d16 == null) throw new IOException("No audio data");
        if (w.loopEnd > w.frames) w.loopEnd = w.loopStart = 0;
        return w;
    }

    // IMA ADPCM
    private static final int[] STEP = {7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37,
            41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279,
            307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552,
            1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132,
            7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086,
            29794, 32767};
    private static final byte[] IDX = {-1, -1, -1, -1, 2, 4, 6, 8};

    public static int adpcmFrames(int block, int ch) { return (block - 4 * ch) * 2 / ch + 1; }

    public static void adpcmHeader(ROut o, int rate, int ch, int block, int blocks, int frames)
            throws IOException {
        int data = block * blocks;
        o.ascii("RIFF");
        o.le32(52 + data);
        o.ascii("WAVEfmt ");
        o.le32(20);
        o.le16(0x11);
        o.le16(ch);
        o.le32(rate);
        o.le32((int) ((long) rate * block / adpcmFrames(block, ch)));
        o.le16(block);
        o.le16(4);
        o.le16(2);
        o.le16(adpcmFrames(block, ch));
        o.ascii("fact");
        o.le32(4);
        o.le32(frames);
        o.ascii("data");
        o.le32(data);
    }

    private static int decode(int nib, int[] st) {
        int step = STEP[st[1]], d = step >> 3;
        if ((nib & 1) != 0) d += step >> 2;
        if ((nib & 2) != 0) d += step >> 1;
        if ((nib & 4) != 0) d += step;
        int p = st[0] + ((nib & 8) != 0 ? -d : d);
        if (p > 32767) p = 32767;
        else if (p < -32768) p = -32768;
        st[0] = p;
        int i = st[1] + IDX[nib & 7];
        st[1] = i < 0 ? 0 : i > 88 ? 88 : i;
        return p;
    }

    private static int encode(int s, int[] st) {
        int step = STEP[st[1]], d = s - st[0], n = 0;
        if (d < 0) {
            n = 8;
            d = -d;
        }
        if (d >= step) {
            n |= 4;
            d -= step;
        }
        step >>= 1;
        if (d >= step) {
            n |= 2;
            d -= step;
        }
        step >>= 1;
        if (d >= step) n |= 1;
        decode(n, st);
        return n;
    }

    public static void adpcmBlock(byte[] pcm, int ch, byte[] out, int block, int[] idx) {
        int n = adpcmFrames(block, ch);
        for (int c = 0; c < ch; c++) {
            int[] st = {(short) (pcm[c * 2] & 255 | pcm[c * 2 + 1] << 8), idx[c]};
            out[c * 4] = (byte) st[0];
            out[c * 4 + 1] = (byte) (st[0] >> 8);
            out[c * 4 + 2] = (byte) st[1];
            out[c * 4 + 3] = 0;
            for (int i = 1; i < n; i++) {
                int p = (i * ch + c) * 2, k = i - 1;
                int e = encode((short) (pcm[p] & 255 | pcm[p + 1] << 8), st);
                int at = 4 * ch + (k >> 3) * 4 * ch + c * 4 + ((k & 7) >> 1);
                if ((k & 1) == 0) out[at] = (byte) e;
                else out[at] |= e << 4;
            }
            idx[c] = st[1];
        }
    }
}
