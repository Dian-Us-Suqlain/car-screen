package com.carscreen.launcher.core;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * A small QR code encoder for the car's remote address ("http://172.20.10.5:8080"), so the phone can
 * open it with the camera. Byte mode, error correction level M, versions 1–6 (up to 106 bytes),
 * which covers any address the hotspot hands out. Follows ISO/IEC 18004 the way Nayuki's reference
 * encoder does; checked against matrices made by the segno library (tests/vectors/qr.json).
 */
public final class QrCode {

    /** Most bytes it encodes (version 6-M). */
    public static final int MAX_BYTES = 106;

    private static final int[] ECC_PER_BLOCK = {0, 10, 16, 26, 18, 24, 16};
    private static final int[] BLOCKS = {0, 1, 1, 1, 2, 2, 4};
    private static final int[] ALIGN = {0, 0, 18, 22, 26, 30, 34}; // the second alignment centre; the first is 6

    private final int size;
    private final boolean[][] dark;
    private final boolean[][] fixed;

    private QrCode(int version) {
        size = version * 4 + 17;
        dark = new boolean[size][size];
        fixed = new boolean[size][size];
    }

    /** The modules, [row][column], true = dark; null when the text is empty or too long. Best mask. */
    public static boolean[][] encode(String text) {
        return encode(text, -1);
    }

    /** As {@link #encode(String)} with a chosen mask 0–7, or -1 for the one with the lowest penalty. */
    public static boolean[][] encode(String text, int mask) {
        if (text == null || text.isEmpty() || mask < -1 || mask > 7) {
            return null;
        }
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        int version = 1;
        while (version <= 6 && dataCodewords(version) < 2 + data.length) {
            version++;
        }
        if (version > 6) {
            return null;
        }
        QrCode q = new QrCode(version);
        q.drawFunctionPatterns(version);
        q.drawCodewords(addEccAndInterleave(version, dataBits(version, data)));
        if (mask == -1) {
            int best = Integer.MAX_VALUE;
            for (int m = 0; m < 8; m++) {
                q.applyMask(m);
                q.clearFormatBits();
                int p = q.penalty();
                if (p < best) {
                    best = p;
                    mask = m;
                }
                q.applyMask(m); // XOR again to undo
            }
        }
        q.applyMask(mask);
        q.drawFormatBits(mask);
        boolean[][] out = new boolean[q.size][];
        for (int y = 0; y < q.size; y++) {
            out[y] = q.dark[y].clone();
        }
        return out;
    }

    // ---- data ----

    private static int rawDataModules(int ver) {
        int result = (16 * ver + 128) * ver + 64;
        if (ver >= 2) {
            int numAlign = ver / 7 + 2;
            result -= (25 * numAlign - 10) * numAlign - 55;
        }
        return result;
    }

    private static int dataCodewords(int ver) {
        return rawDataModules(ver) / 8 - ECC_PER_BLOCK[ver] * BLOCKS[ver];
    }

    /** Mode, length, bytes, terminator and padding, as codewords. */
    private static byte[] dataBits(int ver, byte[] data) {
        int capacity = dataCodewords(ver) * 8;
        BitBuffer bb = new BitBuffer(capacity);
        bb.append(0x4, 4);
        bb.append(data.length, 8);
        for (byte b : data) {
            bb.append(b & 0xFF, 8);
        }
        bb.append(0, Math.min(4, capacity - bb.length));
        bb.append(0, (8 - bb.length % 8) % 8);
        for (int pad = 0xEC; bb.length < capacity; pad ^= 0xEC ^ 0x11) {
            bb.append(pad, 8);
        }
        return bb.bytes;
    }

    private static final class BitBuffer {
        final byte[] bytes;
        int length;

        BitBuffer(int bits) {
            bytes = new byte[bits / 8];
        }

        void append(int value, int bits) {
            for (int i = bits - 1; i >= 0; i--, length++) {
                if (((value >>> i) & 1) != 0) {
                    bytes[length >>> 3] |= (byte) (0x80 >>> (length & 7));
                }
            }
        }
    }

    private static byte[] addEccAndInterleave(int ver, byte[] data) {
        int numBlocks = BLOCKS[ver];
        int eccLen = ECC_PER_BLOCK[ver];
        int raw = rawDataModules(ver) / 8;
        int numShort = numBlocks - raw % numBlocks;
        int shortLen = raw / numBlocks;
        byte[][] blocks = new byte[numBlocks][];
        byte[] divisor = rsDivisor(eccLen);
        for (int i = 0, k = 0; i < numBlocks; i++) {
            byte[] dat = Arrays.copyOfRange(data, k, k + shortLen - eccLen + (i < numShort ? 0 : 1));
            k += dat.length;
            byte[] block = Arrays.copyOf(dat, shortLen + 1);
            byte[] ecc = rsRemainder(dat, divisor);
            System.arraycopy(ecc, 0, block, block.length - eccLen, ecc.length);
            blocks[i] = block;
        }
        byte[] result = new byte[raw];
        for (int i = 0, k = 0; i < blocks[0].length; i++) {
            for (int j = 0; j < blocks.length; j++) {
                if (i != shortLen - eccLen || j >= numShort) {
                    result[k++] = blocks[j][i];
                }
            }
        }
        return result;
    }

    private static byte[] rsDivisor(int degree) {
        byte[] result = new byte[degree];
        result[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < result.length; j++) {
                result[j] = (byte) gfMul(result[j] & 0xFF, root);
                if (j + 1 < result.length) {
                    result[j] ^= result[j + 1];
                }
            }
            root = gfMul(root, 0x02);
        }
        return result;
    }

    private static byte[] rsRemainder(byte[] data, byte[] divisor) {
        byte[] result = new byte[divisor.length];
        for (byte b : data) {
            int factor = (b ^ result[0]) & 0xFF;
            System.arraycopy(result, 1, result, 0, result.length - 1);
            result[result.length - 1] = 0;
            for (int i = 0; i < result.length; i++) {
                result[i] ^= (byte) gfMul(divisor[i] & 0xFF, factor);
            }
        }
        return result;
    }

    private static int gfMul(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z & 0xFF;
    }

    // ---- drawing ----

    private void set(int x, int y, boolean isDark) {
        dark[y][x] = isDark;
        fixed[y][x] = true;
    }

    private void drawFunctionPatterns(int ver) {
        for (int i = 0; i < size; i++) {
            set(6, i, i % 2 == 0);
            set(i, 6, i % 2 == 0);
        }
        finder(3, 3);
        finder(size - 4, 3);
        finder(3, size - 4);
        if (ver >= 2) {
            alignment(ALIGN[ver], ALIGN[ver]); // one alignment pattern up to version 6
        }
        drawFormatBits(0); // reserves the format areas; redrawn with the real mask
    }

    private void finder(int x, int y) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int dist = Math.max(Math.abs(dx), Math.abs(dy));
                int xx = x + dx;
                int yy = y + dy;
                if (xx >= 0 && xx < size && yy >= 0 && yy < size) {
                    set(xx, yy, dist != 2 && dist != 4);
                }
            }
        }
    }

    private void alignment(int x, int y) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                set(x + dx, y + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            }
        }
    }

    private void drawFormatBits(int mask) {
        int data = mask; // level M's format bits are 00
        int rem = data;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        }
        placeFormat(((data << 10) | rem) ^ 0x5412, true);
    }

    /**
     * Lights the format areas and the dark module. Masks are scored this way, as segno and ZXing
     * score them, before the chosen mask's format bits are drawn.
     */
    private void clearFormatBits() {
        placeFormat(0, false);
    }

    private void placeFormat(int bits, boolean darkModule) {
        for (int i = 0; i <= 5; i++) {
            set(8, i, bit(bits, i));
        }
        set(8, 7, bit(bits, 6));
        set(8, 8, bit(bits, 7));
        set(7, 8, bit(bits, 8));
        for (int i = 9; i < 15; i++) {
            set(14 - i, 8, bit(bits, i));
        }
        for (int i = 0; i < 8; i++) {
            set(size - 1 - i, 8, bit(bits, i));
        }
        for (int i = 8; i < 15; i++) {
            set(8, size - 15 + i, bit(bits, i));
        }
        set(8, size - 8, darkModule);
    }

    private static boolean bit(int x, int i) {
        return ((x >>> i) & 1) != 0;
    }

    private void drawCodewords(byte[] data) {
        int i = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) {
                right = 5;
            }
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!fixed[y][x] && i < data.length * 8) {
                        dark[y][x] = bit(data[i >>> 3], 7 - (i & 7));
                        i++;
                    }
                }
            }
        }
    }

    private void applyMask(int mask) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean invert;
                switch (mask) {
                    case 0: invert = (x + y) % 2 == 0; break;
                    case 1: invert = y % 2 == 0; break;
                    case 2: invert = x % 3 == 0; break;
                    case 3: invert = (x + y) % 3 == 0; break;
                    case 4: invert = (x / 3 + y / 2) % 2 == 0; break;
                    case 5: invert = x * y % 2 + x * y % 3 == 0; break;
                    case 6: invert = (x * y % 2 + x * y % 3) % 2 == 0; break;
                    default: invert = ((x + y) % 2 + x * y % 3) % 2 == 0; break;
                }
                dark[y][x] ^= invert & !fixed[y][x];
            }
        }
    }

    // ---- mask penalty (ISO/IEC 18004 7.8.3, scored as segno and ZXing do) ----

    private static final boolean[] FINDER_LIKE = {true, false, true, true, true, false, true};

    private int penalty() {
        int result = 0;
        boolean[] line = new boolean[size];
        for (int pass = 0; pass < 2; pass++) {
            for (int a = 0; a < size; a++) {
                for (int b = 0; b < size; b++) {
                    line[b] = pass == 0 ? dark[a][b] : dark[b][a];
                }
                // N1: five or more in a row of one colour, 3 points plus 1 for each beyond five.
                int run = 1;
                for (int b = 1; b <= size; b++) {
                    if (b < size && line[b] == line[b - 1]) {
                        run++;
                    } else {
                        if (run >= 5) {
                            result += run - 2;
                        }
                        run = 1;
                    }
                }
                result += finderLike(line) * 40; // N3
            }
        }
        // N2: every 2x2 block of one colour.
        for (int y = 0; y < size - 1; y++) {
            for (int x = 0; x < size - 1; x++) {
                boolean c = dark[y][x];
                if (c == dark[y][x + 1] && c == dark[y + 1][x] && c == dark[y + 1][x + 1]) {
                    result += 3;
                }
            }
        }
        // N4: 10 points for each full 5% the dark share is away from half.
        int darkCount = 0;
        for (boolean[] row : dark) {
            for (boolean c : row) {
                if (c) {
                    darkCount++;
                }
            }
        }
        int total = size * size;
        return result + Math.abs(darkCount * 20 - total * 10) / total * 10;
    }

    /** N3: dark-light-dark-dark-dark-light-dark with four light modules (or the edge) on one side. */
    private int finderLike(boolean[] line) {
        int count = 0;
        int i = 0;
        while (i <= size - 7) {
            boolean match = true;
            for (int k = 0; k < 7 && match; k++) {
                match = line[i + k] == FINDER_LIKE[k];
            }
            if (!match) {
                i++;
                continue;
            }
            if (i == 0 || i == size - 7 || allLight(line, i - 4, i) || allLight(line, i + 7, i + 11)) {
                count++;
                i += 7;
            } else {
                i += 4; // the next possible start: the pattern's own last three modules
            }
        }
        return count;
    }

    private boolean allLight(boolean[] line, int from, int to) {
        for (int k = Math.max(from, 0); k < Math.min(to, size); k++) {
            if (line[k]) {
                return false;
            }
        }
        return true;
    }
}
