package com.xytronix.forgottentemple.phasing;

import javax.annotation.Nullable;

enum PadLink {
    LAB(4986.0, 162.5, 5041.5, 0.25, 1.0, 0.75, 5085.668, 169.0, 4992.54, 3.8f, -50.1f),
    ENTRANCE(5085.5, 170.5, 4994.85, 0.75, 1.0, 0.25, 4983.548, 161.0, 5041.572, -0.2f, 88.1f);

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

    static final double NEAR_XZ = 3.0;

    static final double NEAR_Y = 2.0;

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
