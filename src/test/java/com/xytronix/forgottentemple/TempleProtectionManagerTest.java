package com.xytronix.forgottentemple;

import static org.junit.jupiter.api.Assertions.*;

import com.hypixel.hytale.assetstore.AssetExtraInfo;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.world.World;
import com.xytronix.forgottentemple.protection.TempleProtectionManager;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TempleProtectionManagerTest {
    private final TempleProtectionManager temple = new TempleProtectionManager() {
        @Override
        public boolean isTempleWorld(World world) {
            return true;
        }
    };

    @Test
    void loreNoteExceptionUsesNativeExpandedTagsNotBlockNames() {
        assertFalse(denied(new TaggedBlock("AnAuthoredReadableNote", "Lore_Note")));
        assertTrue(denied(new TaggedBlock("Lore_Note_NotActuallyTagged", "Dungeon_Breakable")));
        assertTrue(denied(new BlockType("PlainStone")));
        assertTrue(denied(null));
    }

    @Test
    void loreTagDoesNotDisableGlobalPortalProtectionOutsideTemple() {
        var protection = new TempleProtectionManager();
        var portal = new TaggedBlock("Forgotten_Temple_Portal_Enter", "Lore_Note");
        assertTrue(protection.shouldDenyBlockBreak(null, 5095, 169, 4983, portal));
    }

    private static final List<String> STATIONS = List.of(
            "Bench_Abilities",
            "GoblinLab_Tinkering_Bench",
            "GoblinLab_Generator",
            "GoblinLab_Tinkering_Bench_Recipeset_A",
            "GoblinLab_Tinkering_Bench_Recipeset_B",
            "GoblinLab_Tinkering_Bench_Recipeset_C",
            "GoblinLab_Teleporter",
            "GoblinLab_Fragment_Portal",
            "Bench_Memories");
    private static final List<String> PORTALS =
            List.of("Forgotten_Temple_Portal_Enter", "Forgotten_Temple_Portal_Exit", "Teleporter");
    /** Decorative seats, generic blocks, and lab look-alikes that no option covers on its own. */
    private static final List<String> NOT_COVERED = List.of(
            "Furniture_Castle_Bench",
            "Furniture_Temple_Light_Bench",
            "Bench_WorkBench",
            "Goblin_Painting_Portal",
            "GoblinLab_Teleporter_Travel",
            "Rock_Stone");

    /** Building on, spawn blocks off: only the block options decide. */
    private void blockOptions(boolean stations, boolean portals, boolean breakPortals) {
        temple.updateConfig(false, false, stations, portals, breakPortals);
    }

    @Test
    void stationsCoversEveryStationInEveryStateAndNothingElse() {
        blockOptions(false, true, false);
        for (String id : STATIONS) {
            assertFalse(denied(new BlockType(id)), id);
            assertFalse(denied(new BlockType("hytale:" + id)), id);
            assertFalse(denied(new StateBlock(id, "Active")), id);
        }
        for (String id : PORTALS) {
            assertTrue(denied(new BlockType(id)), id + " belongs to portals");
        }
        blockOptions(true, true, false);
        for (String id : STATIONS) {
            assertTrue(denied(new BlockType(id)), id);
            assertTrue(denied(new StateBlock(id, "Active")), id);
        }
        for (String id : NOT_COVERED) {
            assertFalse(denied(new BlockType(id)), id + " follows building only");
        }
    }

    @Test
    void fragmentPortalIsAStationInEveryState() {
        for (String state : List.of("Active", "Fixed", "Spawning", "ScientistPortal")) {
            blockOptions(true, false, false);
            assertTrue(denied(new StateBlock("GoblinLab_Fragment_Portal", state)), state);
            blockOptions(false, true, false);
            assertFalse(denied(new StateBlock("GoblinLab_Fragment_Portal", state)), state);
        }
    }

    @Test
    void portalsCoversEntryExitAndElectrumTeleportersAndNoStation() {
        blockOptions(true, false, false);
        for (String id : PORTALS) {
            assertFalse(denied(new BlockType(id)), id);
            assertFalse(denied(new StateBlock(id, "Active")), id);
        }
        for (String id : STATIONS) {
            assertTrue(denied(new BlockType(id)), id + " belongs to stations");
        }
        blockOptions(true, true, false);
        for (String id : PORTALS) {
            assertTrue(denied(new BlockType(id)), id);
        }
    }

    @Test
    void breakPortalsFreesBothTemplePortalsInEveryWorldButNotElectrumTeleporters() {
        var otherWorld = new TempleProtectionManager();
        for (String id : List.of("Forgotten_Temple_Portal_Enter", "Forgotten_Temple_Portal_Exit")) {
            assertTrue(otherWorld.shouldDenyBlockBreak(null, 0, 64, 0, new BlockType(id)), id);
        }
        otherWorld.updateConfig(true, true, true, true, true);
        blockOptions(true, true, true);
        for (String id : List.of("Forgotten_Temple_Portal_Enter", "Forgotten_Temple_Portal_Exit")) {
            assertFalse(otherWorld.shouldDenyBlockBreak(null, 0, 64, 0, new BlockType(id)), id);
            assertFalse(denied(new BlockType(id)), id + " in the temple");
        }
        assertTrue(denied(new BlockType("Teleporter")));
    }

    @Test
    void stationsAndPortalsAreProtectedByDefaultEvenWithBuildingAndSpawnBlocksOff() {
        var defaults = new TempleProtectionManager() {
            @Override
            public boolean isTempleWorld(World world) {
                return true;
            }
        };
        for (String id : STATIONS) {
            assertTrue(defaults.shouldDenyBlockBreak(null, 5200, 160, 5200, new BlockType(id)), id);
        }
        defaults.updateConfig(false, false, true, true, false);
        for (String id : STATIONS) {
            assertTrue(defaults.shouldDenyBlockBreak(null, 5000, 158, 4963, new BlockType(id)), id);
        }
        for (String id : PORTALS) {
            assertTrue(defaults.shouldDenyBlockBreak(null, 5000, 158, 4963, new BlockType(id)), id);
        }
        assertFalse(defaults.shouldDenyBlockBreak(null, 5000, 158, 4963, new BlockType("Rock_Stone")));
    }

    @Test
    void seatsHaveNoOptionAndFollowSpawnBlocksAndBuilding() {
        for (String seat : List.of("Furniture_Castle_Bench", "Furniture_Temple_Light_Bench")) {
            temple.updateConfig(false, true, false, false, false);
            assertTrue(temple.shouldDenyBlockBreak(null, 5017, 158, 4963, new BlockType(seat)), seat + " in spawn");
            assertFalse(temple.shouldDenyBlockBreak(null, 5200, 160, 5200, new BlockType(seat)), seat + " outside");
            temple.updateConfig(true, false, false, false, false);
            assertTrue(temple.shouldDenyBlockBreak(null, 5200, 160, 5200, new BlockType(seat)), seat + " build off");
            temple.updateConfig(false, false, true, true, false);
            assertFalse(temple.shouldDenyBlockBreak(null, 5017, 158, 4963, new BlockType(seat)), seat + " all off");
        }
    }

    @Test
    void spawnAndWholeTempleBlockProtectionScopes() {
        BlockType stone = new BlockType("Rock_Stone");
        // {ProtectWorld, ProtectSpawn, denied inside spawn area, denied outside}
        boolean[][] table = {
            {true, true, true, true},
            {true, false, true, true},
            {false, true, true, false},
            {false, false, false, false},
        };
        for (boolean[] row : table) {
            temple.updateConfig(row[0], row[1], true, true, false);
            String scope = "world=" + row[0] + " spawn=" + row[1];
            assertEquals(row[2], temple.shouldDenyBlockBreak(null, 5000, 160, 5000, stone), scope);
            assertEquals(row[3], temple.shouldDenyBlockBreak(null, 5200, 160, 5200, stone), scope);
            assertEquals(row[2], temple.shouldDenyBlockPlace(null, 5000, 160, 5000, null), scope);
            assertEquals(row[3], temple.shouldDenyBlockPlace(null, 5200, 160, 5200, null), scope);
        }
    }

    @Test
    void entityOnTheLastSpawnBlockColumnIsInsideTheSpawnArea() {
        var area = new TempleProtectionManager();
        assertTrue(area.isInProtectedLandArea(5113, 5086));
        assertTrue(area.isInProtectedLandArea(5113.5, 5086.9));
        assertTrue(area.isInProtectedLandArea(4881.0, 4902.0));
        assertFalse(area.isInProtectedLandArea(4880.99, 5000.0));
        assertFalse(area.isInProtectedLandArea(5114.0, 5000.0));
    }

    private boolean denied(BlockType block) {
        return temple.shouldDenyBlockBreak(null, 5095, 169, 4983, block);
    }

    private static final class TaggedBlock extends BlockType {
        TaggedBlock(String id, String family) {
            super(id);
            data = new AssetExtraInfo.Data(BlockType.class, id, null);
            data.putTags(Map.of("Family", new String[] {family}));
        }
    }

    private static final class StateBlock extends BlockType {
        StateBlock(String baseId, String state) {
            super("*" + baseId + "_State_Definitions_" + state);
            data = new AssetExtraInfo.Data(
                    new AssetExtraInfo.Data(BlockType.class, baseId, null), BlockType.class, getId(), null, true);
        }
    }
}
