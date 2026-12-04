package com.xytronix.forgottentemple.phasing;

import java.util.Arrays;
import javax.annotation.Nonnull;

/**
 * Decodes and re-encodes the {@code data} of a {@code SetChunk} packet: three palettes (block id, filler, rotation),
 * each {@code [type byte][palette]} with type Empty/HalfByte/Byte/Short, palette = {@code short n; n x (internal id,
 * int external id, short count); values}, little endian; HalfByte packs two values per byte, even index in the high
 * nibble. Mirrors {@code BlockSection.serializeForPacket} (0.7.7 b258 :769-800) and the
 * {@code *SectionPalette.serializeForPacket} methods (HalfByte :370-389, Byte :365-384, Short :335-354), identical on
 * 0.8.0-pre.7 b297. The encoder picks the palette type like {@code AbstractSectionPalette.from} (b258 :161-165, b297
 * :234): Empty when the only id is 0, HalfByte below 16 ids, Byte below 256, else Short.
 */
final class SectionCodec {
    static final int SIZE = 32 * 32 * 32;
    static final int EMPTY = 0;
    static final int HALF_BYTE = 1;
    static final int BYTE = 2;
    static final int SHORT = 3;
    private static final int HALF_BYTE_MAX = 16;
    private static final int BYTE_MAX = 256;
    private static final int SHORT_MAX = 65536;

    private SectionCodec() {}

    static int index(int x, int y, int z) {
        return (y & 31) << 10 | (z & 31) << 5 | (x & 31);
    }

    /** Fills the three arrays ({@link #SIZE} each) from {@code data}; throws on malformed data. */
    static void decode(@Nonnull byte[] data, @Nonnull int[] blocks, @Nonnull int[] fillers, @Nonnull int[] rotations) {
        int offset = readPalette(data, 0, blocks);
        offset = readPalette(data, offset, fillers);
        offset = readPalette(data, offset, rotations);
        if (offset != data.length) {
            throw new IllegalArgumentException("trailing bytes in section data: " + (data.length - offset));
        }
    }

    @Nonnull
    static byte[] encode(@Nonnull int[] blocks, @Nonnull int[] fillers, @Nonnull int[] rotations) {
        Palette b = Palette.of(blocks);
        Palette f = Palette.of(fillers);
        Palette r = Palette.of(rotations);
        byte[] out = new byte[b.size() + f.size() + r.size()];
        int offset = b.write(out, 0, blocks);
        offset = f.write(out, offset, fillers);
        r.write(out, offset, rotations);
        return out;
    }

    private static int readPalette(byte[] in, int offset, int[] values) {
        int type = in[offset++];
        if (type == EMPTY) {
            Arrays.fill(values, 0);
            return offset;
        }
        if (type != HALF_BYTE && type != BYTE && type != SHORT) {
            throw new IllegalArgumentException("unknown palette type " + type);
        }
        int entries = u16(in, offset);
        offset += 2;
        int keyBytes = type == SHORT ? 2 : 1;
        int entryBytes = keyBytes + 4 + 2;
        // Internal -> external lookup sized from the largest internal id in this palette.
        int maxInternal = -1;
        for (int i = 0, at = offset; i < entries; i++, at += entryBytes) {
            maxInternal = Math.max(maxInternal, keyBytes == 2 ? u16(in, at) : in[at] & 0xFF);
        }
        int[] external = new int[maxInternal + 1];
        for (int i = 0; i < entries; i++, offset += entryBytes) {
            int internal = keyBytes == 2 ? u16(in, offset) : in[offset] & 0xFF;
            external[internal] = i32(in, offset + keyBytes);
        }
        switch (type) {
            case HALF_BYTE -> {
                for (int i = 0; i < SIZE; i += 2) {
                    int packed = in[offset++] & 0xFF;
                    values[i] = external[packed >>> 4];
                    values[i + 1] = external[packed & 0xF];
                }
            }
            case BYTE -> {
                for (int i = 0; i < SIZE; i++) {
                    values[i] = external[in[offset++] & 0xFF];
                }
            }
            default -> {
                for (int i = 0; i < SIZE; i++, offset += 2) {
                    values[i] = external[u16(in, offset)];
                }
            }
        }
        return offset;
    }

    private static int u16(byte[] in, int at) {
        return (in[at] & 0xFF) | (in[at + 1] & 0xFF) << 8;
    }

    private static int i32(byte[] in, int at) {
        return (in[at] & 0xFF) | (in[at + 1] & 0xFF) << 8 | (in[at + 2] & 0xFF) << 16 | (in[at + 3] & 0xFF) << 24;
    }

    private static void put16(byte[] out, int at, int v) {
        out[at] = (byte) v;
        out[at + 1] = (byte) (v >>> 8);
    }

    private static void put32(byte[] out, int at, int v) {
        out[at] = (byte) v;
        out[at + 1] = (byte) (v >>> 8);
        out[at + 2] = (byte) (v >>> 16);
        out[at + 3] = (byte) (v >>> 24);
    }

    /** The distinct values of one array in first-seen order, their counts and the internal id of every value. */
    private static final class Palette {
        final IntIntMap internalOf = new IntIntMap(16);
        int[] distinct = new int[16];
        int[] counts = new int[16];
        int n;
        final int type;

        private Palette(int[] values) {
            int previous = 0;
            int previousInternal = -1;
            for (int i = 0; i < SIZE; i++) {
                int v = values[i];
                int internal = previousInternal >= 0 && v == previous ? previousInternal : internalOf.get(v);
                if (internal < 0) {
                    internal = n;
                    if (n == distinct.length) {
                        distinct = Arrays.copyOf(distinct, n * 2);
                        counts = Arrays.copyOf(counts, n * 2);
                    }
                    distinct[n++] = v;
                    internalOf.put(v, internal);
                }
                counts[internal]++;
                previous = v;
                previousInternal = internal;
            }
            type = type(n, distinct[0]);
        }

        static Palette of(int[] values) {
            return new Palette(values);
        }

        static int type(int ids, int onlyId) {
            if (ids == 1 && onlyId == 0) {
                return EMPTY;
            }
            if (ids < HALF_BYTE_MAX) {
                return HALF_BYTE;
            }
            if (ids < BYTE_MAX) {
                return BYTE;
            }
            if (ids < SHORT_MAX) {
                return SHORT;
            }
            throw new IllegalArgumentException("too many ids for a palette: " + ids);
        }

        int size() {
            return switch (type) {
                case EMPTY -> 1;
                case HALF_BYTE -> 1 + 2 + n * 7 + SIZE / 2;
                case BYTE -> 1 + 2 + n * 7 + SIZE;
                default -> 1 + 2 + n * 8 + SIZE * 2;
            };
        }

        int write(byte[] out, int offset, int[] values) {
            out[offset++] = (byte) type;
            if (type == EMPTY) {
                return offset;
            }
            put16(out, offset, n);
            offset += 2;
            for (int i = 0; i < n; i++) {
                if (type == SHORT) {
                    put16(out, offset, i);
                    offset += 2;
                } else {
                    out[offset++] = (byte) i;
                }
                put32(out, offset, distinct[i]);
                put16(out, offset + 4, counts[i]);
                offset += 6;
            }
            int previous = 0;
            int previousInternal = -1;
            for (int i = 0; i < SIZE; i++) {
                int v = values[i];
                int internal = previousInternal >= 0 && v == previous ? previousInternal : internalOf.get(v);
                previous = v;
                previousInternal = internal;
                switch (type) {
                    case HALF_BYTE -> {
                        if ((i & 1) == 0) {
                            out[offset] = (byte) (internal << 4);
                        } else {
                            out[offset++] |= (byte) internal;
                        }
                    }
                    case BYTE -> out[offset++] = (byte) internal;
                    default -> {
                        put16(out, offset, internal);
                        offset += 2;
                    }
                }
            }
            return offset;
        }
    }

    /** Open-addressing int to non-negative int map; {@link #get} returns -1 when absent. */
    static final class IntIntMap {
        private int[] keys;
        private int[] values;
        private int size;

        IntIntMap(int expected) {
            int capacity = Integer.highestOneBit(Math.max(4, expected) * 2 - 1) << 1;
            keys = new int[capacity];
            values = new int[capacity];
            Arrays.fill(values, -1);
        }

        int get(int key) {
            int mask = keys.length - 1;
            for (int i = mix(key) & mask; ; i = (i + 1) & mask) {
                int v = values[i];
                if (v < 0 || keys[i] == key) {
                    return v;
                }
            }
        }

        void put(int key, int value) {
            if ((size + 1) * 2 > keys.length) {
                grow();
            }
            int mask = keys.length - 1;
            for (int i = mix(key) & mask; ; i = (i + 1) & mask) {
                if (values[i] < 0) {
                    keys[i] = key;
                    values[i] = value;
                    size++;
                    return;
                }
                if (keys[i] == key) {
                    values[i] = value;
                    return;
                }
            }
        }

        private void grow() {
            int[] oldKeys = keys;
            int[] oldValues = values;
            keys = new int[oldKeys.length * 2];
            values = new int[oldKeys.length * 2];
            Arrays.fill(values, -1);
            size = 0;
            for (int i = 0; i < oldKeys.length; i++) {
                if (oldValues[i] >= 0) {
                    put(oldKeys[i], oldValues[i]);
                }
            }
        }

        private static int mix(int key) {
            int h = key * 0x9E3779B9;
            return h ^ (h >>> 16);
        }
    }
}
