package com.xytronix.forgottentemple.phasing;

/**
 * The electric fence as a server-side gate (pure geometry, unit tested). The world keeps one shared fence; a player who
 * has not powered their own generator still sees it, but the server never collision-checks player movement, so FT puts
 * such a player back in front of the fence when they are anywhere in the room behind it. The box is the whole room
 * behind the fence plane, bounded by its walls, floor and ceiling, so a single long movement packet cannot land past
 * it inside the lab.
 */
final class FenceGate {
    /** Fence plane: the fence hitbox covers z 5036.25..5036.75 (GoblinLab_Fence box 0.25..0.75 at z=5036). */
    static final double MIN_X = 4963.0;

    static final double MAX_X = 4989.0;
    static final double MIN_Y = 158.0;
    static final double MAX_Y = 175.0;
    static final double MIN_Z = 5036.75;
    static final double MAX_Z = 5058.0;
    /** In front of the fence, centred on the 3-wide gate, on the floor (fence base y=163). */
    static final double BACK_X = 4975.5;

    static final double BACK_Y = 163.0;
    static final double BACK_Z = 5035.2;

    /** The fence volume tv_p7toek's TICK PlaySound (every 0.5 s at the volume centre 4975.5,164.5,5036.5). */
    static final String SPARKS_SOUND = "SFX_Emit_Goblin_Electric_Sparks";

    static final double SOUND_X = 4975.5;
    static final double SOUND_Y = 164.5;
    static final double SOUND_Z = 5036.5;

    /** Whether a sound position is the fence volume's centre (other spark emitters elsewhere keep their sound). */
    static boolean isFenceSound(double x, double y, double z) {
        return Math.abs(x - SOUND_X) < 0.01 && Math.abs(y - SOUND_Y) < 0.01 && Math.abs(z - SOUND_Z) < 0.01;
    }

    private FenceGate() {}

    static boolean inRoom(double x, double y, double z) {
        return x >= MIN_X && x <= MAX_X && y >= MIN_Y && y <= MAX_Y && z >= MIN_Z && z <= MAX_Z;
    }

    /** Push only players without their own power who are behind the fence. */
    static boolean shouldPush(double x, double y, double z, int powerLevel) {
        return powerLevel < 1 && inRoom(x, y, z);
    }

    /**
     * A stranded rejoin lands at {@code (x,y,z)} (the fragment portal, behind the fence): under phasing a player without
     * their own power lands in front of the fence instead, so they are not pushed back once they arrive.
     */
    static boolean landInFront(boolean phasingActive, double x, double y, double z, int powerLevel) {
        return phasingActive && shouldPush(x, y, z, powerLevel);
    }
}
