package com.xytronix.forgottentemple.phasing;

final class FenceGate {
    static final double MIN_X = 4963.0;

    static final double MAX_X = 4989.0;
    static final double MIN_Y = 158.0;
    static final double MAX_Y = 175.0;
    static final double MIN_Z = 5036.75;
    static final double MAX_Z = 5058.0;
    static final double BACK_X = 4975.5;

    static final double BACK_Y = 163.0;
    static final double BACK_Z = 5035.2;

    static final String SPARKS_SOUND = "SFX_Emit_Goblin_Electric_Sparks";

    static final double SOUND_X = 4975.5;
    static final double SOUND_Y = 164.5;
    static final double SOUND_Z = 5036.5;

    static boolean isFenceSound(double x, double y, double z) {
        return Math.abs(x - SOUND_X) < 0.01 && Math.abs(y - SOUND_Y) < 0.01 && Math.abs(z - SOUND_Z) < 0.01;
    }

    private FenceGate() {}

    static boolean inRoom(double x, double y, double z) {
        return x >= MIN_X && x <= MAX_X && y >= MIN_Y && y <= MAX_Y && z >= MIN_Z && z <= MAX_Z;
    }

    static boolean shouldPush(double x, double y, double z, int powerLevel) {
        return powerLevel < 1 && inRoom(x, y, z);
    }

    static boolean landInFront(boolean phasingActive, double x, double y, double z, int powerLevel) {
        return phasingActive && shouldPush(x, y, z, powerLevel);
    }
}
