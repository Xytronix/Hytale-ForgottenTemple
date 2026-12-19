package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.xytronix.forgottentemple.phasing.PhasedUpgradeInteraction.GateOutcome;
import com.xytronix.forgottentemple.phasing.PhasedUpgradeInteraction.Outcome;
import org.junit.jupiter.api.Test;

class PhasedUpgradeDecisionTest {
    private static final String[] NEEDS_POWER = {"goblin_lab_power"};
    private static final String[] NONE = {};

    @Test
    void generatorUpgradesOnceThenIsMaxed() {
        assertEquals(Outcome.UPGRADE, PhasedUpgradeInteraction.decide("goblin_lab_power", 0, 0, 1, NONE, 0));
        assertEquals(Outcome.MAXED, PhasedUpgradeInteraction.decide("goblin_lab_power", 1, 0, 1, NONE, 1));
    }

    @Test
    void stationsNeedTheActingPlayersOwnPower() {
        assertEquals(
                Outcome.NEEDS_POWER, PhasedUpgradeInteraction.decide("goblin_lab_teleporter", 0, 0, 1, NEEDS_POWER, 0));
        assertEquals(
                Outcome.UPGRADE, PhasedUpgradeInteraction.decide("goblin_lab_teleporter", 0, 0, 1, NEEDS_POWER, 1));
    }

    @Test
    void consoleLevelsCountFromTheProgressionOffset() {
        assertEquals(
                Outcome.UPGRADE, PhasedUpgradeInteraction.decide("goblin_breach_duration", 2, 0, 3, NEEDS_POWER, 1));
        assertEquals(Outcome.MAXED, PhasedUpgradeInteraction.decide("goblin_breach_duration", 3, 0, 3, NEEDS_POWER, 1));
    }

    @Test
    void sharedOrUnknownKeysAreNotPhased() {
        assertEquals(Outcome.NOT_A_STATION, PhasedUpgradeInteraction.decide("goblin_lab_gate", 0, 0, 1, NONE, 1));
        assertEquals(Outcome.NOT_A_STATION, PhasedUpgradeInteraction.decide(null, 0, 0, 1, NONE, 1));
        assertEquals(Outcome.NOT_A_STATION, PhasedUpgradeInteraction.decide("goblin_lab_bench", 1, 1, 0, NONE, 1));
    }

    @Test
    void gatewayIsPaidOncePerPlayerWithTheirOwnPower() {
        assertEquals(GateOutcome.PAY_AND_REPAIR, PhasedUpgradeInteraction.decideGate(0, 1, false));
        assertEquals(GateOutcome.PAY, PhasedUpgradeInteraction.decideGate(0, 1, true));
        assertEquals(GateOutcome.VANILLA, PhasedUpgradeInteraction.decideGate(1, 1, true));
        assertEquals(GateOutcome.NEEDS_POWER, PhasedUpgradeInteraction.decideGate(0, 0, false));
        assertEquals(GateOutcome.NEEDS_POWER, PhasedUpgradeInteraction.decideGate(0, 0, true));
        assertEquals(GateOutcome.NEEDS_POWER, PhasedUpgradeInteraction.decideGate(1, 0, true));
    }
}
