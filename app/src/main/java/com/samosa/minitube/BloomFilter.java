package com.samosa.minitube;

import android.content.res.AssetManager;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Compact Bloom filter over blocked hostnames.
 * Binary layout: magic int, bit count int, hash count int, domain count int, bitset bytes.
 * Must stay in sync with tools/gen_bloom.py.
 */
final class BloomFilter {

    private static final int MAGIC = 0x4D544246; // "MTBF"

    private final long bits;
    private final int hashes;
    private final byte[] data;

    private BloomFilter(long bits, int hashes, byte[] data) {
        this.bits = bits;
        this.hashes = hashes;
        this.data = data;
    }

    static BloomFilter load(AssetManager assets, String name) throws IOException {
        try (InputStream raw = assets.open(name);
             DataInputStream in = new DataInputStream(raw)) {
            if (in.readInt() != MAGIC) {
                throw new IOException("bad blocklist magic");
            }
            long bits = in.readInt() & 0xFFFFFFFFL;
            int hashes = in.readInt();
            in.readInt(); // domain count, informational
            int bytes = (int) ((bits + 7) / 8);
            byte[] data = new byte[bytes];
            in.readFully(data);
            if (bits <= 0 || hashes <= 0) {
                throw new IOException("bad blocklist header");
            }
            return new BloomFilter(bits, hashes, data);
        }
    }

    boolean mightContain(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        long h1 = fnv1a(bytes);
        long h2 = djb2(bytes);
        if (h2 == 0) {
            h2 = 1;
        }
        for (int i = 0; i < hashes; i++) {
            long index = (h1 + (long) i * h2) % bits;
            int byteIndex = (int) (index >>> 3);
            int bit = 1 << (index & 7);
            if ((data[byteIndex] & bit) == 0) {
                return false;
            }
        }
        return true;
    }

    private static long fnv1a(byte[] bytes) {
        long h = 0x811c9dc5L;
        for (byte b : bytes) {
            h ^= (b & 0xFF);
            h = (h * 0x01000193L) & 0xFFFFFFFFL;
        }
        return h;
    }

    private static long djb2(byte[] bytes) {
        long h = 5381;
        for (byte b : bytes) {
            h = ((h * 33) + (b & 0xFF)) & 0xFFFFFFFFL;
        }
        return h;
    }
}
