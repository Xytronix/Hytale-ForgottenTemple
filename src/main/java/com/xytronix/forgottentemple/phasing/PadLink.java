package com.xytronix.forgottentemple.phasing;

import javax.annotation.Nullable;

/**
 * The two Goblin Lab teleporter pads as FT position checks (pure geometry, unit tested). Boxes, destinations and
 * rotations are the vanilla pad volumes' own ({@code TriggerVolumeData.json} "Goblin Lab teleporter - lab" and
 * "- entrance", identical in 0.7.7 and 0.8.0-pre.7). The vanilla volumes only fire while the WORLD teleporter block is
 * in state {@code Active} (their ENTER {@code BlockTypeCondition}); phasing never changes the world block, so with
 * phasing on only FT teleports, and only players whose own {@code goblin_lab_teleporter} level is at least 1.
 */
enum PadLink {
    /** Volume centre 4986.0,162.5,5041.5, box +-0.25 x +-1 x +-0.75; Teleport to the entrance pad. */
    LAB(4986.0, 162.5, 5041.5, 0.25, 1.0, 0.75, 5085.668, 169.0, 4992.54, 3.8f, -50.1f),
    /** Volume centre 5085.5,170.5,4994.85, box +-0.75 x +-1 x +-0.25; Teleport to the lab pad. */
    ENTRANCE(5085.5, 170.5, 4994.85, 0.75, 1.0, 0.25, 4983.548, 161.0, 5041.572, -0.2f, 88.1f);

    /** Vanilla samples feet, middle and head of the entity (TriggerVolumeTickingSystem.containsEntity, 1.8 high). */
    static final double PLAYER_HEIGHT = 1.8;

    final double cx;
    final double cy;
    final double cz;
    final double hx;
    final double hy;
    final double hz;
    final double toX;
    final double toY;
    final double toZ;
    /** Degrees, as the vanilla TeleportEffect Rotation: X = yaw, Y = pitch. */
    final float pitchDeg;

    final float yawDeg;

    PadLink(
            double cx,
            double cy,
            double cz,
            double hx,
            double hy,
            double hz,
            double toX,
            double toY,
            double toZ,
            float pitchDeg,
            float yawDeg) {
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        this.hx = hx;
        this.hy = hy;
        this.hz = hz;
        this.toX = toX;
        this.toY = toY;
        this.toZ = toZ;
        this.pitchDeg = pitchDeg;
        this.yawDeg = yawDeg;
    }

    boolean containsPoint(double x, double y, double z) {
        return Math.abs(x - cx) <= hx && Math.abs(y - cy) <= hy && Math.abs(z - cz) <= hz;
    }

    boolean containsPlayer(double x, double y, double z) {
        return containsPoint(x, y, z)
                || containsPoint(x, y + PLAYER_HEIGHT * 0.5, z)
                || containsPoint(x, y + PLAYER_HEIGHT, z);
    }

    /** Margin around each pad box in which players carry the vanilla trigger-volume exemption while phasing is on. */
    static final double NEAR_XZ = 3.0;

    static final double NEAR_Y = 2.0;

    /** Near any pad: the pad box grown by the margin, so the exemption is in place before the pad box is reached. */
    static boolean near(double x, double y, double z) {
        for (PadLink pad : values()) {
            if (Math.abs(x - pad.cx) <= pad.hx + NEAR_XZ
                    && Math.abs(y - pad.cy) <= pad.hy + NEAR_Y + PLAYER_HEIGHT
                    && Math.abs(z - pad.cz) <= pad.hz + NEAR_XZ) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    static PadLink at(double x, double y, double z) {
        for (PadLink pad : values()) {
            if (pad.containsPlayer(x, y, z)) {
                return pad;
            }
        }
        return null;
    }
}
