package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.component.system.ISystem;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Per-player lab stations of the Chapter1 temple: the generator ({@code goblin_lab_power}) with every pipe, light,
 * brazier and display its power changes, the electric fence, and the teleporter pads ({@code goblin_lab_teleporter}).
 *
 * <p>The power cells are derived from the lab's trigger volumes
 * ({@code Server/Instances/Forgotten_Temple_Goblins/resources/TriggerVolumeData.json}, identical in 0.7.7 and
 * 0.8.0-pre.7): every {@code RequiresPower} volume places its powered block on the power/sync signal (entry 0 and 2)
 * and its unpowered block on the Off signal (entry 1), at {@code floor(volume position + offset)}. The template is
 * copied unshifted into the FT temple world (generator at 4971,163,5033 in both). Generator script and its output:
 * {@code notes/stations/gen_cells.py} in the phasing build notes.
 */
public final class LabStations {
    static final String POWER = "goblin_lab_power";
    static final String TELEPORTER = "goblin_lab_teleporter";
    static final String GENERATOR = "GoblinLab_Generator";
    static final String FENCE = "Spawn_Temple_Goblin_Fence";
    static final String TELEPORTER_BLOCK = "GoblinLab_Teleporter";

    /** Generator block (Chapter1 template, unshifted). */
    static final int[] GENERATOR_POS = {4971, 163, 5033};
    /** Fence block: volume tv_p7toek (4975.5,164.5,5036.5) + PlaceBlock offset (0,-1,0). */
    static final int[] FENCE_POS = {4975, 163, 5036};
    /** World teleporter blocks: the pad volumes' BlockTypeCondition positions (WorldAbsolute). */
    static final int[] TELEPORTER_LAB_POS = {4985, 161, 5041};

    static final int[] TELEPORTER_ENTRANCE_POS = {5085, 169, 4994};

    static final AtomicInteger FENCE_PUSHES = new AtomicInteger();
    static final AtomicInteger PAD_TELEPORTS = new AtomicInteger();

    private static final List<PhaseCell> CELLS = build();

    private LabStations() {}

    @SuppressWarnings("unchecked")
    static void register(@Nonnull JavaPlugin plugin) {
        plugin.getCodecRegistry(Interaction.CODEC)
                .register(SharedLabCondition.ID, SharedLabCondition.class, SharedLabCondition.CODEC);
        StationGateSystem gate = new StationGateSystem();
        plugin.getEntityStoreRegistry().registerSystem((ISystem<EntityStore>) gate);
        plugin.getEventRegistry().registerGlobal(PlayerDisconnectEvent.class, event -> {
            gate.forget(event.getPlayerRef().getUuid());
            PhasedUpgradeInteraction.forget(event.getPlayerRef().getUuid());
        });
    }

    @Nonnull
    static List<PhaseCell> cells() {
        return CELLS;
    }

    /** Probe/diagnostic counters. */
    @Nonnull
    static String counters() {
        return "fencePushes=" + FENCE_PUSHES.get() + " padTeleports=" + PAD_TELEPORTS.get();
    }

    private static List<PhaseCell> build() {
        List<PhaseCell> out = new ArrayList<>();
        powerCells(out);
        // Generator: hitbox GoblinLab_Generator (boxes 0..1 and -0.5..1.5 x 1..3 x -0.5..1.5) = 3x3x3 footprint
        // (measured live: 4970..4972 x 163..165 x 5032..5034, all GoblinLab_Generator with fillers). The view only
        // swaps positions holding one of a cell's known looks, so anything else there is never touched.
        footprint(out, GENERATOR_POS, -1, 1, 0, 2, -1, 1, POWER, GENERATOR, null, GENERATOR, "On");
        // Electric fence: hitbox GoblinLab_Fence (-1..2 x 0..3 x 0.25..0.75) = 3x3 cells in the x line at z=5036. The
        // below look carries each cell's own filler (measured live: base 0, the 8 others FillerBlockUtil.pack(dx,dy,0),
        // rotation 0), so a player without power is shown a whole fence also where the world has already opened it.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                out.add(new PhaseCell(
                        FENCE_POS[0] + dx,
                        FENCE_POS[1] + dy,
                        FENCE_POS[2],
                        POWER,
                        1,
                        new PhaseCell.Look(FENCE, null, fillerOffset(dx, dy, 0), 0),
                        PhaseCell.Look.empty()));
            }
        }
        // Teleporters: hitbox Teleporter (-0.6..1.6 x 0..3 x 0..1) = 3 wide, 3 high, 1 deep, rotated per pad. Measured
        // live: lab pad (rotation 3) x=4985, y 161..163, z 5040..5042; entrance pad (rotation 2) x 5084..5086,
        // y 169..171, z=4994.
        footprint(
                out,
                TELEPORTER_LAB_POS,
                0,
                0,
                0,
                2,
                -1,
                1,
                TELEPORTER,
                TELEPORTER_BLOCK,
                null,
                TELEPORTER_BLOCK,
                "Active");
        footprint(
                out,
                TELEPORTER_ENTRANCE_POS,
                -1,
                1,
                0,
                2,
                0,
                0,
                TELEPORTER,
                TELEPORTER_BLOCK,
                null,
                TELEPORTER_BLOCK,
                "Active");
        return List.copyOf(out);
    }

    /** {@code FillerBlockUtil.pack} (5 bits per axis; x | z<<5 | y<<10), release and pre.7 identical. */
    static int fillerOffset(int dx, int dy, int dz) {
        return (dx & 31) | ((dz & 31) << 5) | ((dy & 31) << 10);
    }

    private static void footprint(
            List<PhaseCell> out,
            int[] base,
            int x0,
            int x1,
            int y0,
            int y1,
            int z0,
            int z1,
            String key,
            String belowBlock,
            @Nullable String belowState,
            String reachedBlock,
            @Nullable String reachedState) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    out.add(new PhaseCell(
                            base[0] + x,
                            base[1] + y,
                            base[2] + z,
                            key,
                            1,
                            PhaseCell.Look.of(belowBlock, belowState),
                            PhaseCell.Look.of(reachedBlock, reachedState)));
                }
            }
        }
    }

    /** Generated by gen_cells.py from TriggerVolumeData.json (93 cells; the fence is added above). */
    @SuppressWarnings("MethodLength")
    private static void powerCells(List<PhaseCell> out) {
        Table t = new Table(out);
        t.power(
                4971,
                166,
                5033,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                null); // pipe start
        t.power(
                4971,
                166,
                5034,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe start (2)
        t.power(
                4971,
                166,
                5035,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe start (3)
        t.power(
                4971,
                166,
                5036,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe start (4)
        t.power(
                4971,
                166,
                5037,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe start (5)
        t.power(4964, 163, 5038, "Metal_Goblin_Iron", null, "Build_Lightsource_Yellow", null); // displaylight (11)
        t.power(
                4966,
                166,
                5038,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                null); // pipe2 (6)
        t.power(
                4967,
                166,
                5038,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe2 (5)
        t.power(
                4968,
                166,
                5038,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe2 (4)
        t.power(
                4969,
                166,
                5038,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe2 (3)
        t.power(
                4970,
                166,
                5038,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe2 (2)
        t.power(
                4971,
                166,
                5038,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                null); // pipe2
        t.power(
                4966,
                166,
                5039,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe2 (7)
        t.power(4964, 163, 5040, "Metal_Goblin_Iron", null, "Build_Lightsource_Yellow", null); // displaylight (10)
        t.power(
                4966,
                166,
                5040,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe2 (8)
        t.power(
                4966,
                166,
                5041,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe2 (9)
        t.power(4964, 163, 5042, "Metal_Goblin_Iron", null, "Build_Lightsource_Yellow", null); // displaylight (9)
        t.power(
                4966,
                166,
                5042,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                null); // pipe2 (10)
        t.power(
                4966,
                167,
                5042,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                null); // pipe2 (11)
        t.power(
                4966,
                167,
                5043,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe2 (12)
        t.power(
                4966,
                164,
                5044,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe2 (15)
        t.power(
                4966,
                165,
                5044,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe2 (14)
        t.power(
                4966,
                166,
                5044,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe2 (13)
        t.power(4967, 162, 5044, "Furniture_Goblin_Brazier", "Off", "Furniture_Goblin_Brazier", null); // light
        t.power(4965, 162, 5045, "Metal_Goblin_Iron", null, "Build_Lightsource_White", null); // displaylight
        t.power(4965, 168, 5045, "Metal_Goblin_Iron", null, "Build_Lightsource_White", null); // displaylight (12)
        t.power(
                4966,
                167,
                5045,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe2 (20)
        t.power(4982, 162, 5045, "Furniture_Goblin_Brazier", "Off", "Furniture_Goblin_Brazier", null); // light (5)
        t.power(
                4984,
                163,
                5045,
                "Metal_Goblin_Iron_Pipe_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Glowy",
                null); // pipe3 (29)
        t.power(
                4984,
                164,
                5045,
                "Metal_Goblin_Iron_Pipe_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Glowy",
                null); // pipe3 (28)
        t.power(
                4984,
                165,
                5045,
                "Metal_Goblin_Iron_Pipe_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Glowy",
                null); // pipe3 (27)
        t.power(4965, 162, 5046, "Metal_Goblin_Iron", null, "Build_Lightsource_White", null); // displaylight (2)
        t.power(4965, 168, 5046, "Metal_Goblin_Iron", null, "Build_Lightsource_White", null); // displaylight (5)
        t.power(
                4966,
                167,
                5046,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe2 (21)
        t.power(4965, 162, 5047, "Metal_Goblin_Iron", null, "Build_Lightsource_White", null); // displaylight (3)
        t.power(4965, 168, 5047, "Metal_Goblin_Iron", null, "Build_Lightsource_White", null); // displaylight (6)
        t.power(
                4966,
                167,
                5047,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe2 (22)
        t.power(4965, 162, 5048, "Metal_Goblin_Iron", null, "Build_Lightsource_White", null); // displaylight (4)
        t.power(4965, 168, 5048, "Metal_Goblin_Iron", null, "Build_Lightsource_White", null); // displaylight (7)
        t.power(
                4966,
                167,
                5048,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe2 (23)
        t.power(
                4983,
                162,
                5048,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe3 (26)
        t.power(
                4983,
                163,
                5048,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (25)
        t.power(
                4983,
                164,
                5048,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (24)
        t.power(
                4983,
                165,
                5048,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe3 (23)
        t.power(
                4966,
                164,
                5049,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe2 (16)
        t.power(
                4966,
                165,
                5049,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe2 (18)
        t.power(
                4966,
                166,
                5049,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe2 (17)
        t.power(4968, 162, 5049, "Furniture_Goblin_Brazier", "Off", "Furniture_Goblin_Brazier", null); // light (2)
        t.power(
                4983,
                166,
                5049,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (21)
        t.power(
                4966,
                167,
                5050,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe3
        t.power(
                4983,
                166,
                5050,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (20)
        t.power(
                4966,
                166,
                5051,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                null); // pipe2 (24)
        t.power(
                4966,
                167,
                5051,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                null); // pipe2 (19)
        t.power(4971, 161, 5051, "Furniture_Goblin_Brazier", "Off", "Furniture_Goblin_Brazier", null); // light (3)
        t.power(4978, 161, 5051, "Furniture_Goblin_Brazier", "Off", "Furniture_Goblin_Brazier", null); // light (4)
        t.power(
                4983,
                166,
                5051,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (19)
        t.power(
                4966,
                166,
                5052,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (4)
        t.power(
                4983,
                166,
                5052,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (18)
        t.power(
                4966,
                166,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                null); // pipe2 (26)
        t.power(
                4967,
                166,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (5)
        t.power(
                4968,
                166,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (6)
        t.power(
                4969,
                166,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (7)
        t.power(
                4970,
                162,
                5053,
                "Metal_Goblin_Iron_Pipe_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Glowy",
                null); // pipe3 (10)
        t.power(
                4970,
                163,
                5053,
                "Metal_Goblin_Iron_Pipe_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Glowy",
                null); // pipe3 (8)
        t.power(
                4970,
                164,
                5053,
                "Metal_Goblin_Iron_Pipe_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Glowy",
                null); // pipe3 (2)
        t.power(
                4970,
                166,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe3 (9)
        t.power(
                4971,
                167,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                null); // portalpipe
        t.power(4972, 163, 5053, "Empty", null, "Build_Lightsource_Green", null); // portallight (5)
        t.power(4972, 164, 5053, "Empty", null, "Build_Lightsource_Green", null); // portallight (7)
        t.power(4972, 165, 5053, "Empty", null, "Build_Lightsource_Green", null); // portallight (8)
        t.power(
                4972,
                167,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // portalpipe (2)
        t.power(
                4973,
                167,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // portalpipe (3)
        t.power(
                4974,
                167,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // portalpipe (4)
        t.power(4975, 166, 5053, "Empty", null, "Rock_Crystal_Green_Large", null); // tv_utv7ev (2)
        t.power(
                4975,
                167,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // portalpipe (5)
        t.power(
                4976,
                167,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // portalpipe (6)
        t.power(
                4977,
                167,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // portalpipe (7)
        t.power(4978, 163, 5053, "Empty", null, "Build_Lightsource_Green", null); // portallight (6)
        t.power(4978, 164, 5053, "Empty", null, "Build_Lightsource_Green", null); // portallight (9)
        t.power(4978, 165, 5053, "Empty", null, "Build_Lightsource_Green", null); // portallight (10)
        t.power(
                4978,
                167,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // portalpipe (8)
        t.power(
                4979,
                167,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                null); // pipe2 (27)
        t.power(
                4980,
                162,
                5053,
                "Metal_Goblin_Iron_Pipe_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Glowy",
                null); // pipe3 (13)
        t.power(
                4980,
                163,
                5053,
                "Metal_Goblin_Iron_Pipe_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Glowy",
                null); // pipe3 (12)
        t.power(
                4980,
                164,
                5053,
                "Metal_Goblin_Iron_Pipe_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Glowy",
                null); // pipe3 (11)
        t.power(
                4980,
                166,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Mouthpiece",
                null); // pipe3 (15)
        t.power(
                4981,
                166,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (16)
        t.power(
                4982,
                166,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy",
                null); // pipe3 (17)
        t.power(
                4983,
                166,
                5053,
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                "Off",
                "Metal_Goblin_Iron_Pipe_Large_Glowy_Corner",
                null); // pipe2 (31)
        t.power(4972, 166, 5055, "Metal_Goblin_Iron", null, "Build_Lightsource_Orange", null); // portallight
        t.power(4972, 167, 5055, "Metal_Goblin_Iron", null, "Build_Lightsource_Orange", null); // portallight (2)
        t.power(4978, 166, 5055, "Metal_Goblin_Iron", null, "Build_Lightsource_Orange", null); // portallight (4)
        t.power(4978, 167, 5055, "Metal_Goblin_Iron", null, "Build_Lightsource_Orange", null); // portallight (3)
    }

    private record Table(List<PhaseCell> out) {
        void power(
                int x,
                int y,
                int z,
                String offBlock,
                @Nullable String offState,
                String onBlock,
                @Nullable String onState) {
            out.add(new PhaseCell(x, y, z, POWER, 1, look(offBlock, offState), look(onBlock, onState)));
        }

        /**
         * Air keeps the world's filler/rotation: the crystal volume places with Pitch OneEighty, so the world's air there
         * carries a rotation (integration cmpsec rotDiff=1 at 4975,166,5053); forcing 0 would differ from the world for
         * players below power.
         */
        private static PhaseCell.Look look(String block, @Nullable String state) {
            return PhaseCell.Look.of(block, state);
        }
    }
}
