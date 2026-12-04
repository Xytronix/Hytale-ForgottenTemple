package com.xytronix.forgottentemple.commands;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class OptionGroupCommandTest {

    @Test
    void stateIsTheTokenAfterGroupAndOption() {
        assertEquals("off", OptionGroupCommand.stateToken("ft protect stations off", "protect", "stations"));
        assertEquals("on", OptionGroupCommand.stateToken("/ft spawn safe on", "spawn", "safe"));
        assertEquals("ON", OptionGroupCommand.stateToken("FT NPCS DAMAGE ON", "npcs", "damage"));
        assertNull(OptionGroupCommand.stateToken("ft protect stations", "protect", "stations"));
        // the option name may also be a group name elsewhere on the line (spawn npcs vs the npcs group)
        assertEquals("off", OptionGroupCommand.stateToken("ft spawn npcs off", "spawn", "npcs"));
    }

    @Test
    void onOffWordsAndToggle() {
        assertEquals(true, OptionGroupCommand.OptionCommand.parseState("on", false));
        assertEquals(true, OptionGroupCommand.OptionCommand.parseState("Enable", false));
        assertEquals(false, OptionGroupCommand.OptionCommand.parseState("off", true));
        assertEquals(false, OptionGroupCommand.OptionCommand.parseState("false", true));
        assertEquals(false, OptionGroupCommand.OptionCommand.parseState(null, true), "no state toggles");
        assertEquals(true, OptionGroupCommand.OptionCommand.parseState(null, false), "no state toggles");
        assertNull(OptionGroupCommand.OptionCommand.parseState("bogus", true));
    }

    @Test
    void unknownOptionIsTheTokenAfterTheGroup() {
        assertEquals("seats", OptionGroupCommand.tokenAfter("ft protect seats on", "protect"));
        assertNull(OptionGroupCommand.tokenAfter("ft protect", "protect"));
    }
}
