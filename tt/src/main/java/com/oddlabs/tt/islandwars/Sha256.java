package com.oddlabs.tt.islandwars;

import org.jspecify.annotations.NonNull;


/**
 * SHA-256 and HMAC-SHA-256 in plain Java (no java.security, which the Unity client doesn't have), for signing the home
 * island file.
 */
public final class Sha256 {
    private static final int[] K = {0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5, 0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174, 0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da, 0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967, 0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85, 0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070, 0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3, 0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2};

    private Sha256() {
    }

    private static int rotr(int x, int n) {
        return (x >>> n) | (x << (32 - n));
    }

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    /** UTF-8 by hand (the Unity client has no charsets). */
    public static byte @NonNull [] utf8(@NonNull String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            int c = s.charAt(i);
            n += c < 0x80 ? 1 : c < 0x800 ? 2 : 3;
        }
        byte[] out = new byte[n];
        int k = 0;
        for (int i = 0; i < s.length(); i++) {
            int c = s.charAt(i);
            if (c < 0x80)
                out[k++] = (byte) c;
            else if (c < 0x800) {
                out[k++] = (byte) (0xc0 | c >> 6);
                out[k++] = (byte) (0x80 | c & 0x3f);
            } else {
                out[k++] = (byte) (0xe0 | c >> 12);
                out[k++] = (byte) (0x80 | c >> 6 & 0x3f);
                out[k++] = (byte) (0x80 | c & 0x3f);
            }
        }
        return out;
    }

    public static @NonNull String fromUtf8(byte @NonNull [] b) {
        StringBuilder sb = new StringBuilder(b.length);
        for (int i = 0; i < b.length; i++) {
            int c = b[i] & 0xff;
            if (c < 0x80)
                sb.append((char) c);
            else if (c < 0xe0 && i + 1 < b.length)
                sb.append((char) ((c & 0x1f) << 6 | b[++i] & 0x3f));
            else if (i + 2 < b.length) {
                int c2 = b[++i] & 0x3f, c3 = b[++i] & 0x3f;
                sb.append((char) ((c & 0x0f) << 12 | c2 << 6 | c3));
            }
        }
        return sb.toString();
    }

    public static byte @NonNull [] hash(byte @NonNull [] msg) {
        int[] h = {0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19};
        long bits = (long) msg.length * 8;
        int padded = ((msg.length + 9 + 63) / 64) * 64;
        byte[] m = new byte[padded];
        System.arraycopy(msg, 0, m, 0, msg.length);
        m[msg.length] = (byte) 0x80;
        for (int i = 0; i < 8; i++)
            m[padded - 1 - i] = (byte) (bits >>> (8 * i));
        int[] w = new int[64];
        for (int off = 0; off < padded; off += 64) {
            for (int i = 0; i < 16; i++)
                w[i] = (m[off + 4 * i] & 0xff) << 24 | (m[off + 4 * i + 1] & 0xff) << 16 | (m[off + 4 * i + 2] & 0xff) << 8 | (m[off + 4 * i + 3] & 0xff);
            for (int i = 16; i < 64; i++) {
                int s0 = rotr(w[i - 15], 7) ^ rotr(w[i - 15], 18) ^ (w[i - 15] >>> 3);
                int s1 = rotr(w[i - 2], 17) ^ rotr(w[i - 2], 19) ^ (w[i - 2] >>> 10);
                w[i] = w[i - 16] + s0 + w[i - 7] + s1;
            }
            int a = h[0], b = h[1], c = h[2], d = h[3], e = h[4], f = h[5], g = h[6], hh = h[7];
            for (int i = 0; i < 64; i++) {
                int s1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
                int ch = (e & f) ^ (~e & g);
                int t1 = hh + s1 + ch + K[i] + w[i];
                int s0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
                int maj = (a & b) ^ (a & c) ^ (b & c);
                int t2 = s0 + maj;
                hh = g;
                g = f;
                f = e;
                e = d + t1;
                d = c;
                c = b;
                b = a;
                a = t1 + t2;
            }
            h[0] += a;
            h[1] += b;
            h[2] += c;
            h[3] += d;
            h[4] += e;
            h[5] += f;
            h[6] += g;
            h[7] += hh;
        }
        byte[] out = new byte[32];
        for (int i = 0; i < 8; i++)
            for (int j = 0; j < 4; j++)
                out[4 * i + j] = (byte) (h[i] >>> (24 - 8 * j));
        return out;
    }

    public static @NonNull String hmacHex(@NonNull String key, @NonNull String msg) {
        byte[] k = utf8(key);
        if (k.length > 64)
            k = hash(k);
        byte[] ipad = new byte[64], opad = new byte[64];
        for (int i = 0; i < 64; i++) {
            byte b = i < k.length ? k[i] : 0;
            ipad[i] = (byte) (b ^ 0x36);
            opad[i] = (byte) (b ^ 0x5c);
        }
        byte[] m = utf8(msg);
        byte[] inner = new byte[64 + m.length];
        System.arraycopy(ipad, 0, inner, 0, 64);
        System.arraycopy(m, 0, inner, 64, m.length);
        byte[] ih = hash(inner);
        byte[] outer = new byte[96];
        System.arraycopy(opad, 0, outer, 0, 64);
        System.arraycopy(ih, 0, outer, 64, 32);
        return hex(hash(outer));
    }

    public static @NonNull String hex(byte @NonNull [] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) {
            sb.append(HEX[(x >> 4) & 0xf]);
            sb.append(HEX[x & 0xf]);
        }
        return sb.toString();
    }
}
