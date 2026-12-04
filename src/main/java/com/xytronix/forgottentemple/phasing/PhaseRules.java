package com.xytronix.forgottentemple.phasing;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nonnull;

/** Every phased cell of the Chapter1 lab: the stations' cells ({@link LabStations}), recipe sets/bench ({@link CraftGate}) and console ({@link ConsoleBreach}) and the memory statue
 * ({@link MemoryStatue}). */
public final class PhaseRules {
    private PhaseRules() {}

    @Nonnull
    public static List<PhaseCell> all() {
        List<PhaseCell> out = new ArrayList<>(LabStations.cells());
        out.addAll(CraftGate.cells());
        out.addAll(ConsoleBreach.cells());
        out.addAll(MemoryStatue.cells());
        return out;
    }
}
