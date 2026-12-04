package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ViewRulesTest {
    private static final Map<String, Integer> IDS =
            Map.of("Gen", 10, "Gen[On]", 11, "Con[T1]", 20, "Con[T2]", 21, "Con[T3]", 22, "Fence", 30, "Stone", 40);

    private static int id(String block, String state) {
        Integer id = IDS.get(state == null ? block : block + "[" + state + "]");
        return id == null ? -1 : id;
    }

    private static final PhaseCell GEN =
            new PhaseCell(40, 40, 40, "power", 1, PhaseCell.Look.of("Gen", null), PhaseCell.Look.of("Gen", "On"));
    private static final PhaseCell FENCE =
            new PhaseCell(41, 40, 40, "power", 1, PhaseCell.Look.of("Fence", null), PhaseCell.Look.empty());
    private static final PhaseCell CON2 =
            new PhaseCell(42, 40, 40, "console", 2, PhaseCell.Look.of("Con", "T1"), PhaseCell.Look.of("Con", "T2"));
    private static final PhaseCell CON3 =
            new PhaseCell(42, 40, 40, "console", 3, PhaseCell.Look.of("Con", "T1"), PhaseCell.Look.of("Con", "T3"));

    private static ViewRules rules() {
        return ViewRules.build(List.of(GEN, FENCE, CON3, CON2), ViewRulesTest::id);
    }

    private static int[][] section() {
        int[][] s = new int[3][SectionCodec.SIZE];
        s[0][SectionCodec.index(40, 40, 40)] = 10;
        s[0][SectionCodec.index(41, 40, 40)] = 30;
        s[1][SectionCodec.index(41, 40, 40)] = 5;
        s[2][SectionCodec.index(41, 40, 40)] = 2;
        s[0][SectionCodec.index(42, 40, 40)] = 22;
        return s;
    }

    private static long sig(ViewRules.Section section, int power, int console) {
        return section.signature(key -> key.equals("power") ? power : console);
    }

    @Test
    void sectionsWithoutCellsAreNull() {
        ViewRules rules = rules();
        assertTrue(rules.complete);
        assertNotNull(rules.section(1, 1, 1));
        assertNull(rules.section(2, 1, 1));
        assertNull(rules.section(-5, 1, 1));
    }

    @Test
    void reachedOfHighestSatisfiedElseBelowOfLowest() {
        ViewRules.Section section = rules().section(1, 1, 1);
        int[][] s = section();
        assertTrue(section.apply(sig(section, 0, 0), s[0], s[1], s[2]));
        assertEquals(10, s[0][SectionCodec.index(40, 40, 40)]);
        assertEquals(30, s[0][SectionCodec.index(41, 40, 40)]);
        // world holds T3, a player below every console level sees T1 (bidirectional)
        assertEquals(20, s[0][SectionCodec.index(42, 40, 40)]);

        s = section();
        section.apply(sig(section, 1, 2), s[0], s[1], s[2]);
        assertEquals(11, s[0][SectionCodec.index(40, 40, 40)]);
        assertEquals(0, s[0][SectionCodec.index(41, 40, 40)]);
        assertEquals(0, s[1][SectionCodec.index(41, 40, 40)]);
        assertEquals(0, s[2][SectionCodec.index(41, 40, 40)]);
        assertEquals(21, s[0][SectionCodec.index(42, 40, 40)]);

        s = section();
        section.apply(sig(section, 5, 9), s[0], s[1], s[2]);
        assertEquals(22, s[0][SectionCodec.index(42, 40, 40)]);
    }

    @Test
    void keepsWorldFillerForKeepLooksAndNeverTouchesUnknownBlocks() {
        ViewRules.Section section = rules().section(1, 1, 1);
        int[][] s = section();
        s[0][SectionCodec.index(40, 40, 40)] = 40; // a builder placed stone at the generator
        assertFalse(section.apply(sig(section, 0, 3), s[0], s[1], s[2]));
        assertEquals(40, s[0][SectionCodec.index(40, 40, 40)]);
        assertEquals(5, s[1][SectionCodec.index(41, 40, 40)]);
    }

    @Test
    void signatureGroupsEquivalentLevels() {
        ViewRules.Section section = rules().section(1, 1, 1);
        assertEquals(sig(section, 1, 0), sig(section, 7, 1));
        assertEquals(sig(section, 0, 3), sig(section, 0, 40));
        assertNotEquals(sig(section, 0, 2), sig(section, 0, 3));
        assertNotEquals(sig(section, 1, 0), sig(section, 0, 0));
    }

    @Test
    void missingIdsLeaveCellsOutWithoutFailing() {
        PhaseCell missing =
                new PhaseCell(40, 41, 40, "power", 1, PhaseCell.Look.of("Nope", null), PhaseCell.Look.empty());
        ViewRules rules = ViewRules.build(List.of(GEN, missing), ViewRulesTest::id);
        assertFalse(rules.complete);
        assertEquals(1, rules.cellCount);
        assertNull(rules.section(1, 1, 1).at(SectionCodec.index(40, 41, 40)));
    }

    @Test
    void airKeepsTheWorldsFillerAndRotationUnlessTheLookSetsThem() {
        PhaseCell keep = new PhaseCell(
                40, 41, 40, "power", 1, PhaseCell.Look.of("Fence", null), PhaseCell.Look.of("Empty", null));
        ViewRules.Section section =
                ViewRules.build(List.of(GEN, FENCE, keep), ViewRulesTest::id).section(1, 1, 1);
        int[][] s = section();
        int i = SectionCodec.index(40, 41, 40);
        s[0][i] = 0;
        s[1][i] = 7;
        s[2][i] = 3;
        section.apply(sig(section, 1, 0), s[0], s[1], s[2]);
        // Look.of("Empty", null): air, world filler/rotation kept
        assertEquals(0, s[0][i]);
        assertEquals(7, s[1][i]);
        assertEquals(3, s[2][i]);
        // Look.empty(): air with filler 0, rotation 0
        int f = SectionCodec.index(41, 40, 40);
        assertEquals(0, s[0][f]);
        assertEquals(0, s[1][f]);
        assertEquals(0, s[2][f]);
    }
}
