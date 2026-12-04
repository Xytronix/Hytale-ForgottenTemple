package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LabStationsTest {
    // Chapter1 lab box: the trigger volumes span x 4964..4984, y 161..168, z 5033..5055; the entrance teleporter is
    // outside the lab at 5085,169,4994.
    private static boolean inLab(PhaseCell c) {
        return c.x() >= 4960 && c.x() <= 4990 && c.y() >= 158 && c.y() <= 175 && c.z() >= 5030 && c.z() <= 5058;
    }

    private static boolean atEntrancePad(PhaseCell c) {
        return Math.abs(c.x() - 5085) <= 1 && c.y() >= 169 && c.y() <= 171 && Math.abs(c.z() - 4994) <= 1;
    }

    @Test
    void cellsUseOnlyStationKeysAndLevelOne() {
        List<PhaseCell> cells = LabStations.cells();
        long power =
                cells.stream().filter(c -> c.key().equals(LabStations.POWER)).count();
        long tele = cells.stream()
                .filter(c -> c.key().equals(LabStations.TELEPORTER))
                .count();
        // 93 trigger-volume cells + 27 generator footprint + 9 fence cells; 2 pads x 9 teleporter cells.
        assertEquals(93 + 27 + 9, power);
        assertEquals(18, tele);
        assertEquals(cells.size(), power + tele);
        assertTrue(cells.stream().allMatch(c -> c.minLevel() == 1));
    }

    @Test
    void noPositionHasConflictingLooks() {
        Map<String, PhaseCell> seen = new HashMap<>();
        for (PhaseCell c : LabStations.cells()) {
            String pos = c.x() + "," + c.y() + "," + c.z();
            PhaseCell prev = seen.putIfAbsent(pos, c);
            if (prev != null) {
                assertEquals(prev, c, "conflicting looks at " + pos);
            }
        }
    }

    @Test
    void everyCellIsInsideTheLabOrAtTheEntrancePad() {
        for (PhaseCell c : LabStations.cells()) {
            assertTrue(inLab(c) || atEntrancePad(c), "cell outside the lab: " + c);
            assertNotEquals(c.below(), c.reached(), "cell without a change: " + c);
        }
    }

    @Test
    void anchorsMatchThePrototypePositions() {
        Map<String, PhaseCell> byPos = new HashMap<>();
        for (PhaseCell c : LabStations.cells()) {
            byPos.putIfAbsent(c.x() + "," + c.y() + "," + c.z(), c);
        }
        PhaseCell generator = byPos.get("4971,163,5033");
        assertEquals("GoblinLab_Generator", generator.below().block());
        assertEquals("On", generator.reached().state());
        PhaseCell pipe = byPos.get("4971,166,5033");
        assertEquals("Metal_Goblin_Iron_Pipe_Large_Glowy_Corner", pipe.below().block());
        assertEquals("Off", pipe.below().state());
        assertNull(pipe.reached().state());
        assertTrue(byPos.get("4975,163,5036").reached().isEmpty());
        // fence fillers as measured in the world (ST1 dumpbox): 4974,163 = 31, 4974,164 = 1055, 4976,165 = 2049
        assertEquals(0, byPos.get("4975,163,5036").below().filler());
        assertEquals(31, byPos.get("4974,163,5036").below().filler());
        assertEquals(1055, byPos.get("4974,164,5036").below().filler());
        assertEquals(2049, byPos.get("4976,165,5036").below().filler());
        assertEquals("Active", byPos.get("4985,161,5041").reached().state());
    }

    @Test
    void fenceGateCoversTheRoomBehindTheFenceOnly() {
        assertTrue(FenceGate.shouldPush(4975.5, 163, 5037.0, 0));
        assertTrue(FenceGate.shouldPush(4975.5, 163, 5052.5, 0));
        assertFalse(FenceGate.shouldPush(4975.5, 163, 5052.5, 1));
        assertFalse(FenceGate.shouldPush(FenceGate.BACK_X, FenceGate.BACK_Y, FenceGate.BACK_Z, 0));
        assertFalse(FenceGate.inRoom(4972.5, 163, 5030.5));
    }

    @Test
    void padsMatchTheirVolumesAndPointAtEachOther() {
        assertSame(PadLink.LAB, PadLink.at(4986.0, 161.6, 5041.5));
        assertSame(PadLink.ENTRANCE, PadLink.at(5085.5, 169.6, 4994.85));
        assertNull(PadLink.at(4983.548, 161.0, 5041.572));
        assertNull(PadLink.at(5085.668, 169.0, 4992.54));
        assertNull(PadLink.at(4975.5, 163, 5040.5));
    }

    @Test
    void padMarkerOnlyWhilePhasingIsActiveNearAPad() {
        assertEquals(Boolean.TRUE, StationGateSystem.padMarker(true, true, false));
        assertNull(StationGateSystem.padMarker(true, true, true));
        assertEquals(Boolean.FALSE, StationGateSystem.padMarker(true, false, true));
        // phasing off: the marker goes at once, also for a player still standing near a pad (vanilla pads work again)
        assertEquals(Boolean.FALSE, StationGateSystem.padMarker(false, true, true));
        assertNull(StationGateSystem.padMarker(false, true, false));
    }

    @Test
    void strandedRejoinWithoutPowerLandsInFrontOfTheFence() {
        // TempleRejoinGuard.fragmentPortal(): 4975.5,161.5,5054.5, behind the fence
        assertTrue(FenceGate.landInFront(true, 4975.5, 161.5, 5054.5, 0));
        assertFalse(FenceGate.landInFront(true, 4975.5, 161.5, 5054.5, 1));
        assertFalse(FenceGate.landInFront(false, 4975.5, 161.5, 5054.5, 0));
        assertFalse(FenceGate.inRoom(FenceGate.BACK_X, FenceGate.BACK_Y, FenceGate.BACK_Z));
    }

    @Test
    void fenceSparkSoundIsOnlyTheFenceVolumeCentre() {
        assertTrue(FenceGate.isFenceSound(4975.5, 164.5, 5036.5));
        assertFalse(FenceGate.isFenceSound(4975.5, 163.5, 5036.5));
        assertFalse(FenceGate.isFenceSound(4966.5, 167.5, 5043.5));
    }
}
