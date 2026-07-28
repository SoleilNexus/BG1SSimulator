package com.capa.bg1ssimulator;

import java.util.Arrays;

public class XXTEA {
    private static final int[] FIXED_KEY = {
            0x7A, 0xA4, 0xA4, 0xF6, 0x82, 0xFD, 0xC6, 0x85,
            0x9B, 0xA7, 0xD3, 0x5B, 0xB5, 0x1F, 0x9D, 0x29
    };

    public static byte[] encrypt(byte[] data, byte[] key) {
        return xxtea(data, key, true);
    }

    public static byte[] decrypt(byte[] data, byte[] key) {
        return xxtea(data, key, false);
    }

    private static byte[] xxtea(byte[] data, byte[] key, boolean encrypt) {
        if (data.length < 8) return null;
        int n = data.length / 4;
        int[] v = bytesToInts(data, n);
        int[] k = bytesToInts(key, 4);
        int delta = 0x9E3779B9;
        int sum = encrypt ? 0 : (delta * (6 + 52 / n));
        int rounds = 6 + 52 / n;
        int y=0, z, p, e;
        if (encrypt) {
            for (int round = 0; round < rounds; round++) {
                sum += delta;
                e = (sum >>> 2) & 3;
                for (p = 0; p < n - 1; p++) {
                    y = v[p + 1];
                    z = v[p] + ((((v[p] >>> 5) ^ (y << 2)) + ((y >>> 3) ^ (v[p] << 4))) ^ ((sum ^ y) + (k[(p & 3) ^ e] ^ v[p])));
                    v[p] = z;
                }
                y = v[0];
                z = v[n - 1] + ((((v[n - 1] >>> 5) ^ (y << 2)) + ((y >>> 3) ^ (v[n - 1] << 4))) ^ ((sum ^ y) + (k[(p & 3) ^ e] ^ v[n - 1])));
                v[n - 1] = z;
            }
        } else {
            for (int round = 0; round < rounds; round++) {
                e = (sum >>> 2) & 3;
                for (p = n - 1; p > 0; p--) {
                    z = v[p - 1];
                    y = v[p] - ((((v[p - 1] >>> 5) ^ (v[p] << 2)) + ((v[p] >>> 3) ^ (v[p - 1] << 4))) ^ ((sum ^ v[p]) + (k[(p & 3) ^ e] ^ v[p - 1])));
                    v[p] = y;
                }
                z = v[n - 1];
                y = v[0] - ((((v[n - 1] >>> 5) ^ (y << 2)) + ((y >>> 3) ^ (v[n - 1] << 4))) ^ ((sum ^ v[0]) + (k[(p & 3) ^ e] ^ v[n - 1])));
                v[0] = y;
                sum -= delta;
            }
        }
        return intsToBytes(v);
    }

    private static int[] bytesToInts(byte[] data, int n) {
        int[] v = new int[n];
        for (int i = 0; i < n; i++) {
            v[i] = (data[i * 4] & 0xFF) |
                    ((data[i * 4 + 1] & 0xFF) << 8) |
                    ((data[i * 4 + 2] & 0xFF) << 16) |
                    ((data[i * 4 + 3] & 0xFF) << 24);
        }
        return v;
    }

    private static byte[] intsToBytes(int[] v) {
        byte[] data = new byte[v.length * 4];
        for (int i = 0; i < v.length; i++) {
            data[i * 4] = (byte) (v[i] & 0xFF);
            data[i * 4 + 1] = (byte) ((v[i] >> 8) & 0xFF);
            data[i * 4 + 2] = (byte) ((v[i] >> 16) & 0xFF);
            data[i * 4 + 3] = (byte) ((v[i] >> 24) & 0xFF);
        }
        return data;
    }

    public static byte[] fixedKey() {
        byte[] key = new byte[16];
        for (int i = 0; i < 16; i++) key[i] = (byte) FIXED_KEY[i];
        return key;
    }
}