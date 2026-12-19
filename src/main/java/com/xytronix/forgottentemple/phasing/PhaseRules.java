package com.xytronix.forgottentemple.phasing;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nonnull;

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
