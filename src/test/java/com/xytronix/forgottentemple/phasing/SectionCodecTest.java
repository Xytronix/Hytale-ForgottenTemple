package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import org.junit.jupiter.api.Test;

class SectionCodecTest {
    private static final int N = SectionCodec.SIZE;

    private static int[][] roundTrip(int[] blocks, int[] fillers, int[] rotations) {
        byte[] data = SectionCodec.encode(blocks, fillers, rotations);
        int[] b = new int[N];
        int[] f = new int[N];
        int[] r = new int[N];
        SectionCodec.decode(data, b, f, r);
        assertArrayEquals(blocks, b);
        assertArrayEquals(fillers, f);
        assertArrayEquals(rotations, r);
        // Encoding the decoded arrays again gives the same bytes.
        assertArrayEquals(data, SectionCodec.encode(b, f, r));
        return new int[][] {b, f, r};
    }

    private static int[] withIds(int distinct, long seed) {
        int[] values = new int[N];
        Random random = new Random(seed);
        for (int i = 0; i < N; i++) {
            values[i] = i < distinct ? 1000 + i * 7 : 1000 + random.nextInt(distinct) * 7;
        }
        return values;
    }

    @Test
    void emptySectionIsThreeEmptyPalettes() {
        byte[] data = SectionCodec.encode(new int[N], new int[N], new int[N]);
        assertArrayEquals(new byte[] {0, 0, 0}, data);
        roundTrip(new int[N], new int[N], new int[N]);
    }

    @Test
    void halfByteByteAndShortRoundTrip() {
        int[][] cases = {
            withIds(2, 1), withIds(15, 2), withIds(16, 3), withIds(255, 4), withIds(256, 5), withIds(3000, 6)
        };
        int[] types = {
            SectionCodec.HALF_BYTE,
            SectionCodec.HALF_BYTE,
            SectionCodec.BYTE,
            SectionCodec.BYTE,
            SectionCodec.SHORT,
            SectionCodec.SHORT
        };
        for (int c = 0; c < cases.length; c++) {
            byte[] data = SectionCodec.encode(cases[c], new int[N], new int[N]);
            assertEquals(types[c], data[0], "palette type for case " + c);
            roundTrip(cases[c], withIds(3, c), new int[N]);
        }
    }

    @Test
    void sixteenthIdPromotesHalfByteToByte() {
        int[] blocks = withIds(15, 9);
        assertEquals(SectionCodec.HALF_BYTE, SectionCodec.encode(blocks, new int[N], new int[N])[0]);
        blocks[N - 1] = 99_999;
        byte[] data = SectionCodec.encode(blocks, new int[N], new int[N]);
        assertEquals(SectionCodec.BYTE, data[0]);
        roundTrip(blocks, new int[N], new int[N]);
    }

    @Test
    void decodesServerOrderedPalettes() {
        // A HalfByte palette whose internal ids are listed out of order and with a gap (as a server palette after
        // removals): internal 3 -> 7, internal 0 -> 5.
        byte[] data = new byte[1 + 2 + 2 * 7 + N / 2 + 2];
        data[0] = SectionCodec.HALF_BYTE;
        data[1] = 2;
        data[3] = 3;
        data[4] = 7;
        data[10] = 0;
        data[11] = 5;
        int values = 17;
        data[values] = (byte) 0x30; // index 0 -> internal 3, index 1 -> internal 0
        for (int i = 1; i < N / 2; i++) {
            data[values + i] = 0x00;
        }
        int[] b = new int[N];
        SectionCodec.decode(data, b, new int[N], new int[N]);
        assertEquals(7, b[0]);
        assertEquals(5, b[1]);
        assertEquals(5, b[N - 1]);
    }

    @Test
    void indexMatchesServerLayout() {
        assertEquals((3 << 10) | (2 << 5) | 1, SectionCodec.index(33, 35, 34));
    }
}
