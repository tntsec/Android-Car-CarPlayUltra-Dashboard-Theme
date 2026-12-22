package com.xlsyn.pillmask;

import android.graphics.Bitmap;
import android.graphics.Color;

/**
 * 极简二维码生成器（纯 Java，无第三方库）：
 * Byte 模式 + 纠错等级 L + 自动版本 1~5（单块）+ 固定掩码 0。
 */
public final class QrCodec {

    // L 级：{总码字, 数据码字}（单块版本）
    private static final int[][] VERSION_L = {
            {26, 19}, {44, 34}, {70, 55}, {100, 80}, {134, 108}   // v1..v5
    };
    private static final int[] ALIGN_POS = {0, 18, 22, 26, 30}; // v1 无 alignment（占位 0）
    private static final int EC_LEVEL_BITS = 0x01; // L
    private static final int MASK = 0;

    private QrCodec() {
    }

    /** 生成黑白二维码 Bitmap（含 4 模块静区），size 为输出像素边长 */
    public static Bitmap encode(String text, int size) {
        boolean[][] m = buildMatrix(text);
        if (m == null) {
            return null;
        }
        int n = m.length;
        int quiet = 4;
        int total = n + quiet * 2;
        Bitmap out = Bitmap.createBitmap(total, total, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < total; y++) {
            for (int x = 0; x < total; x++) {
                boolean dark;
                int qx = x - quiet, qy = y - quiet;
                if (qx < 0 || qy < 0 || qx >= n || qy >= n) {
                    dark = false;
                } else {
                    dark = m[qy][qx];
                }
                out.setPixel(x, y, dark ? Color.BLACK : Color.WHITE);
            }
        }
        if (size != total) {
            Bitmap scaled = Bitmap.createScaledBitmap(out, size, size, false);
            out.recycle();
            return scaled;
        }
        return out;
    }

    private static boolean[][] buildMatrix(String text) {
        byte[] data = latin1(text);
        // 选版本
        int ver = -1;
        for (int v = 1; v <= 5; v++) {
            if (data.length <= VERSION_L[v - 1][1]) {
                ver = v;
                break;
            }
        }
        if (ver < 0) {
            return null;
        }
        int total = VERSION_L[ver - 1][0];
        int dataLen = VERSION_L[ver - 1][1];
        int ecLen = total - dataLen;
        int size = ver * 4 + 17;

        // ---- 比特流：mode(4b) + count(8b) + data + terminator + pad ----
        java.util.BitSet bits = new java.util.BitSet();
        int bp = 0;
        put(bits, 0b0100, 4, bp); bp += 4;
        put(bits, data.length, 8, bp); bp += 8;
        for (byte b : data) {
            put(bits, b & 0xFF, 8, bp); bp += 8;
        }
        int capBits = dataLen * 8;
        int term = Math.min(4, capBits - bp);
        put(bits, 0, term, bp); bp += term;
        while (bp % 8 != 0) { bp++; }
        int padToggle = 0;
        while (bp < capBits) {
            put(bits, (padToggle++ % 2 == 0) ? 0xEC : 0x11, 8, bp); bp += 8;
        }
        byte[] dblocks = new byte[dataLen];
        for (int i = 0; i < dataLen; i++) {
            dblocks[i] = (byte) get(bits, i * 8, 8);
        }
        // ---- RS 纠错 ----
        byte[] ec = reedSolomon(dblocks, ecLen);
        // ---- 交织（单块无需交织，直接拼接）----
        byte[] codewords = new byte[total];
        System.arraycopy(dblocks, 0, codewords, 0, dataLen);
        System.arraycopy(ec, 0, codewords, dataLen, ecLen);

        // ---- 矩阵 ----
        boolean[][] m = new boolean[size][size]; // true = dark
        boolean[][] reserved = new boolean[size][size];
        placeFinder(m, reserved, 0, 0);
        placeFinder(m, reserved, size - 7, 0);
        placeFinder(m, reserved, 0, size - 7);
        placeAlignment(m, reserved, ver);
        placeTiming(m, reserved);
        reserveFormat(m, reserved);
        // dark module
        m[size - 8][8] = true; reserved[size - 8][8] = true;

        // 数据放置
        int bitIdx = 0;
        boolean up = true;
        for (int col = size - 1; col > 0; col -= 2) {
            if (col == 6) { col = 5; } // 跳过垂直 timing 列
            for (int step = 0; step < size; step++) {
                int row = up ? size - 1 - step : step;
                for (int c = col; c >= col - 1; c--) {
                    if (!reserved[row][c]) {
                        if (bitIdx >= codewords.length * 8) {
                            continue;
                        }
                        boolean bit = bitAt(codewords, bitIdx);
                        bitIdx++;
                        boolean maskDark = ((row + c) % 2) == 0; // mask 0
                        m[row][c] = bit ^ maskDark;
                    }
                }
            }
            up = !up;
        }
        placeFormat(m, ver, MASK);
        return m;
    }

    private static boolean bitAt(byte[] bytes, int index) {
        return ((bytes[index / 8] >> (7 - (index % 8))) & 1) != 0;
    }

    private static void put(java.util.BitSet bits, int val, int len, int bp) {
        for (int i = 0; i < len; i++) {
            if ((val >> (len - 1 - i) & 1) == 1) {
                bits.set(bp + i);
            }
        }
    }

    private static int get(java.util.BitSet bits, int bp, int len) {
        int v = 0;
        for (int i = 0; i < len; i++) {
            v = (v << 1) | (bits.get(bp + i) ? 1 : 0);
        }
        return v;
    }

    private static void placeFinder(boolean[][] m, boolean[][] res, int r, int c) {
        int n = m.length;
        for (int dy = -1; dy <= 7; dy++) {
            for (int dx = -1; dx <= 7; dx++) {
                int y = r + dy, x = c + dx;
                if (y < 0 || y >= n || x < 0 || x >= n) {
                    continue;
                }
                boolean dark;
                if (dy >= 0 && dy <= 6 && dx >= 0 && dx <= 6) {
                    int d = Math.max(Math.abs(dy - 3), Math.abs(dx - 3));
                    dark = d != 2 && d != 4;
                } else {
                    dark = false; // 分隔符
                }
                m[y][x] = dark;
                res[y][x] = true;
            }
        }
    }

    private static void placeAlignment(boolean[][] m, boolean[][] res, int ver) {
        if (ver < 2) {
            return;
        }
        int p = ALIGN_POS[ver - 1];
        int n = m.length;
        int c = p;
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                int y = p + dy, x = c + dx;
                if (y < 0 || y >= n || x < 0 || x >= n) {
                    continue;
                }
                int d = Math.max(Math.abs(dy), Math.abs(dx));
                m[y][x] = d != 1;
                res[y][x] = true;
            }
        }
    }

    private static void placeTiming(boolean[][] m, boolean[][] res) {
        int n = m.length;
        for (int i = 8; i < n - 8; i++) {
            boolean dark = (i % 2) == 0;
            if (!res[6][i]) { m[6][i] = dark; res[6][i] = true; }
            if (!res[i][6]) { m[i][6] = dark; res[i][6] = true; }
        }
    }

    private static void reserveFormat(boolean[][] m, boolean[][] res) {
        int n = m.length;
        for (int i = 0; i < 9; i++) {
            if (i != 6) { res[8][i] = true; res[i][8] = true; }
        }
        for (int i = 0; i < 8; i++) {
            res[8][n - 1 - i] = true;
            res[n - 1 - i][8] = true;
        }
    }

    private static void placeFormat(boolean[][] m, int ver, int mask) {
        int n = m.length;
        int data = (EC_LEVEL_BITS << 3) | mask;
        int rem = data;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ ((rem & 0x200) != 0 ? 0x537 : 0);
        }
        int fmt = ((data << 10) | rem) ^ 0x5412;
        // 位序：按规范放置（15 位）
        int[] bits = new int[15];
        for (int i = 0; i < 15; i++) {
            bits[i] = (fmt >> (14 - i)) & 1;
        }
        // 围绕左上
        int[][] first = {{8,0},{8,1},{8,2},{8,3},{8,4},{8,5},{8,7},{8,8},{7,8},{5,8},{4,8},{3,8},{2,8},{1,8},{0,8}};
        int[][] second = {{n-1,8},{n-2,8},{n-3,8},{n-4,8},{n-5,8},{n-6,8},{n-7,8},{8,n-8},{8,n-7},{8,n-6},{8,n-5},{8,n-4},{8,n-3},{8,n-2},{8,n-1}};
        for (int i = 0; i < 15; i++) {
            boolean dark = bits[i] == 1;
            m[first[i][0]][first[i][1]] = dark;
            m[second[i][0]][second[i][1]] = dark;
        }
    }

    // ---- GF(256) Reed-Solomon ----
    private static int[] gexp = null;
    private static int[] glog = null;

    private static void initGf() {
        gexp = new int[512];
        glog = new int[256];
        int x = 1;
        for (int i = 0; i < 255; i++) {
            gexp[i] = x;
            glog[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) { x ^= 0x11D; }
        }
        for (int i = 255; i < 512; i++) { gexp[i] = gexp[i - 255]; }
    }

    private static int gmul(int a, int b) {
        if (a == 0 || b == 0) { return 0; }
        return gexp[glog[a] + glog[b]];
    }

    private static byte[] reedSolomon(byte[] data, int ecLen) {
        if (gexp == null) { initGf(); }
        // 生成多项式
        int[] gen = new int[]{1};
        for (int i = 0; i < ecLen; i++) {
            int[] ng = new int[gen.length + 1];
            for (int j = 0; j < ng.length; j++) {
                int coef = j < gen.length ? gen[j] : 0;
                int prev = j > 0 ? gen[j - 1] : 0;
                ng[j] = coef ^ gmul(prev, gexp[i]);
            }
            gen = ng;
        }
        byte[] ec = new byte[ecLen];
        for (byte b : data) {
            int factor = (b & 0xFF) ^ (ec[0] & 0xFF);
            System.arraycopy(ec, 1, ec, 0, ecLen - 1);
            ec[ecLen - 1] = 0;
            for (int j = 0; j < ecLen; j++) {
                ec[j] = (byte) ((ec[j] & 0xFF) ^ gmul(gen[j + 1] & 0xFF, factor & 0xFF));
            }
        }
        return ec;
    }

    private static byte[] latin1(String s) {
        byte[] out = new byte[s.length()];
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            out[i] = (byte) (c <= 0xFF ? c : '?');
        }
        return out;
    }
}
