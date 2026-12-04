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
        // first payer on a broken world gateway also repairs the world's gateway (vanilla upgrade)
        assertEquals(GateOutcome.PAY_AND_REPAIR, PhasedUpgradeInteraction.decideGate(0, 1, false));
        // later payers pay too; the shared gateway is already repaired and is left as it is
        assertEquals(GateOutcome.PAY, PhasedUpgradeInteraction.decideGate(0, 1, true));
        // paid: the vanilla chain (summon page or the open breach's page), also on an old world gateway
        assertEquals(GateOutcome.VANILLA, PhasedUpgradeInteraction.decideGate(1, 1, true));
        // no power of their own: the no-power message, paid or not, broken or not
        assertEquals(GateOutcome.NEEDS_POWER, PhasedUpgradeInteraction.decideGate(0, 0, false));
        assertEquals(GateOutcome.NEEDS_POWER, PhasedUpgradeInteraction.decideGate(0, 0, true));
        assertEquals(GateOutcome.NEEDS_POWER, PhasedUpgradeInteraction.decideGate(1, 0, true));
    }
}
