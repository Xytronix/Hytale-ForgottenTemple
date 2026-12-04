package com.xytronix.forgottentemple.protection;

import com.hypixel.hytale.assetstore.AssetRegistry;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Set;
import java.util.UUID;

public class TempleProtectionManager {

    public static final String BYPASS_PERMISSION = "forgottentemple.bypass";

    private static final String TEMPLE_WORLD_NAME = "ForgottenTemple";

    private static final int LAND_MIN_X = 4881;
    private static final int LAND_MAX_X = 5113;
    private static final int LAND_MIN_Z = 4902;
    private static final int LAND_MAX_Z = 5086;

    /**
     * {@code /ft protect stations}: the temple's working stations. Runebinder's Lattice, the Goblin Lab tinkering bench,
     * generator and recipe-set benches, the lab teleporters, the fragment portal and the memory statue.
     */
    static final Set<String> STATION_BLOCK_TYPES = Set.of(
            "Bench_Abilities",
            "GoblinLab_Tinkering_Bench",
            "GoblinLab_Generator",
            "GoblinLab_Tinkering_Bench_Recipeset_A",
            "GoblinLab_Tinkering_Bench_Recipeset_B",
            "GoblinLab_Tinkering_Bench_Recipeset_C",
            "GoblinLab_Teleporter",
            "GoblinLab_Fragment_Portal",
            "Bench_Memories");
    /** {@code /ft protect portals} covers both temple portals and the placed Electrum teleporters. */
    static final Set<String> ELECTRUM_TELEPORTER_BLOCK_TYPES = Set.of("Teleporter");

    private static final String TEMPLE_PORTAL_ENTRY = "Forgotten_Temple_Portal_Enter";
    private static final String TEMPLE_PORTAL_EXIT = "Forgotten_Temple_Portal_Exit";

    private volatile boolean protectWorld = true;
    private volatile boolean protectSpawn = true;
    private volatile boolean protectStations = true;
    private volatile boolean protectPortals = true;
    private volatile boolean allowBreakPortals = false;

    public TempleProtectionManager() {}

    public void updateConfig(
            boolean protectWorld,
            boolean protectSpawn,
            boolean protectStations,
            boolean protectPortals,
            boolean allowBreakPortals) {
        this.protectWorld = protectWorld;
        this.protectSpawn = protectSpawn;
        this.protectStations = protectStations;
        this.protectPortals = protectPortals;
        this.allowBreakPortals = allowBreakPortals;
    }

    public boolean isTempleWorld(World world) {
        if (world == null) {
            return false;
        }
        return TEMPLE_WORLD_NAME.equalsIgnoreCase(world.getName());
    }

    public boolean shouldDenyBlockBreak(World world, int x, int y, int z, BlockType blockType) {
        boolean inTempleWorld = isTempleWorld(world);

        if (inTempleWorld && isLoreNote(blockType)) {
            return false;
        }
        String blockId = null;
        if (blockType != null) {
            String baseKey = blockType.getDefaultStateKey();
            blockId = baseKey != null ? baseKey : blockType.getId();
        }
        return shouldProtectBlock(x, y, z, blockId, inTempleWorld);
    }

    private boolean isLoreNote(BlockType blockType) {
        if (blockType == null || blockType.getData() == null) {
            return false;
        }
        int tagIndex = AssetRegistry.getTagIndex("Lore_Note");
        return tagIndex != AssetRegistry.TAG_NOT_FOUND
                && blockType.getData().getExpandedTagIndexes().contains(tagIndex);
    }

    public boolean shouldDenyBlockPlace(World world, int x, int y, int z, UUID playerUuid) {
        boolean inTempleWorld = isTempleWorld(world);

        if (protectWorld && inTempleWorld) {
            return true;
        }

        if (protectSpawn && inTempleWorld && isInProtectedLandArea(x, z)) {
            return true;
        }

        return false;
    }

    private boolean shouldProtectBlock(int x, int y, int z, String blockId, boolean inTempleWorld) {

        if (blockId == null) {
            return shouldProtectGenericBlock(x, z, inTempleWorld);
        }

        if (matchesBlockId(blockId, TEMPLE_PORTAL_ENTRY) || matchesBlockId(blockId, TEMPLE_PORTAL_EXIT)) {
            if (allowBreakPortals) {
                return false;
            }
            if (inTempleWorld) {
                return protectPortals;
            }
            return true;
        }

        if (inTempleWorld) {
            if (matchesAnyBlockId(blockId, ELECTRUM_TELEPORTER_BLOCK_TYPES)) {
                return protectPortals;
            }
            if (matchesAnyBlockId(blockId, STATION_BLOCK_TYPES)) {
                return protectStations;
            }
        }

        return shouldProtectGenericBlock(x, z, inTempleWorld);
    }

    private boolean shouldProtectGenericBlock(int x, int z, boolean inTempleWorld) {
        if (!inTempleWorld) {
            return false;
        }

        if (protectSpawn && isInProtectedLandArea(x, z)) {
            return true;
        }

        if (protectWorld) {
            return true;
        }

        return false;
    }

    private boolean matchesBlockId(String actualId, String expectedId) {
        if (actualId == null || expectedId == null) {
            return false;
        }
        if (actualId.equals(expectedId)) {
            return true;
        }
        if (actualId.endsWith(":" + expectedId)) {
            return true;
        }
        if (actualId.endsWith("/" + expectedId)) {
            return true;
        }
        String actualBaseName = actualId;
        int colonIndex = actualId.lastIndexOf(':');
        int slashIndex = actualId.lastIndexOf('/');
        int separatorIndex = Math.max(colonIndex, slashIndex);
        if (separatorIndex >= 0 && separatorIndex < actualId.length() - 1) {
            actualBaseName = actualId.substring(separatorIndex + 1);
        }
        return actualBaseName.equalsIgnoreCase(expectedId);
    }

    private boolean matchesAnyBlockId(String actualId, Set<String> expectedIds) {
        if (actualId == null || expectedIds == null || expectedIds.isEmpty()) {
            return false;
        }
        for (String expectedId : expectedIds) {
            if (matchesBlockId(actualId, expectedId)) {
                return true;
            }
        }
        return false;
    }

    public boolean isInProtectedLandArea(int x, int z) {
        return x >= LAND_MIN_X && x <= LAND_MAX_X && z >= LAND_MIN_Z && z <= LAND_MAX_Z;
    }

    /** Entity positions: the block column the entity stands in, so x 5113.5 is inside like block 5113. */
    public boolean isInProtectedLandArea(double x, double z) {
        return isInProtectedLandArea((int) Math.floor(x), (int) Math.floor(z));
    }

    /** Whether the entity's current position is inside the spawn area; false when it has no position. */
    public boolean isInProtectedLandArea(Store<EntityStore> store, Ref<EntityStore> ref) {
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        return transform != null && isInProtectedLandArea(transform.getPosition().x, transform.getPosition().z);
    }

    public boolean isProtectWorld() {
        return protectWorld;
    }

    public boolean isProtectSpawn() {
        return protectSpawn;
    }
}
