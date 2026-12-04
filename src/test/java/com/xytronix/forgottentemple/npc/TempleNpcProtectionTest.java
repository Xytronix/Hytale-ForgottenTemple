package com.xytronix.forgottentemple.npc;

import static com.xytronix.forgottentemple.npc.TempleNpcProtection.Invulnerability.KEEP;
import static com.xytronix.forgottentemple.npc.TempleNpcProtection.Invulnerability.REMOVE;
import static com.xytronix.forgottentemple.npc.TempleNpcProtection.Invulnerability.RESTORE;
import static com.xytronix.forgottentemple.npc.TempleNpcProtection.cancelsDamage;
import static com.xytronix.forgottentemple.npc.TempleNpcProtection.invulnerability;
import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class TempleNpcProtectionTest {
    private static Predicate<TempleNpcGroup> on(TempleNpcGroup... groups) {
        Set<TempleNpcGroup> protectedGroups = groups.length == 0 ? Set.of() : EnumSet.of(groups[0], groups);
        return protectedGroups::contains;
    }

    @Test
    void rolesMapToTheirGroup() {
        assertEquals(TempleNpcGroup.MERCHANTS, TempleNpcGroup.of("Temple_Kweebec_Merchant"));
        assertEquals(TempleNpcGroup.MERCHANTS, TempleNpcGroup.of("Temple_Klops"));
        assertEquals(TempleNpcGroup.MERCHANTS, TempleNpcGroup.of("Klops_Merchant"));
        assertEquals(TempleNpcGroup.MERCHANTS, TempleNpcGroup.of("Temple_Klops_Merchant"));
        assertEquals(TempleNpcGroup.RESIDENTS, TempleNpcGroup.of("Temple_Kweebec_Seedling"));
        assertEquals(TempleNpcGroup.RESIDENTS, TempleNpcGroup.of("Goblin_Scientist"));
        assertEquals(TempleNpcGroup.RESIDENTS, TempleNpcGroup.of("Temple_Kweebec_Razorleaf_Guard"));
        assertEquals(TempleNpcGroup.WILDLIFE, TempleNpcGroup.of("Minnow"));
        assertEquals(TempleNpcGroup.WILDLIFE, TempleNpcGroup.of("Temple_Owl_Brown"));
    }

    @Test
    void passiveAndNeutralAnimalsAnywhereAreWildlife() {
        assertEquals(TempleNpcGroup.WILDLIFE, TempleNpcGroup.of("Sheep", true, false));
        assertEquals(TempleNpcGroup.WILDLIFE, TempleNpcGroup.of("Cow", true, false));
        assertEquals(TempleNpcGroup.WILDLIFE, TempleNpcGroup.of("Deer_Doe", true, false));
    }

    @Test
    void predatorsAndHostilesAreHostilesNeverWildlife() {
        assertEquals(TempleNpcGroup.HOSTILES, TempleNpcGroup.of("Wolf_Black", false, true));
        assertEquals(TempleNpcGroup.HOSTILES, TempleNpcGroup.of("Trork_Warrior", false, true));
        assertEquals(TempleNpcGroup.HOSTILES, TempleNpcGroup.of("Skeleton_Fighter", false, true));
        assertEquals(TempleNpcGroup.HOSTILES, TempleNpcGroup.of("Piranha", true, false));
        assertEquals(TempleNpcGroup.HOSTILES, TempleNpcGroup.of("Chicken_Undead", true, false));
        assertEquals(TempleNpcGroup.HOSTILES, TempleNpcGroup.of("Horse_Skeleton", true, true));
        assertEquals(TempleNpcGroup.WILDLIFE, TempleNpcGroup.of("Sheep", true, false));
        assertEquals(TempleNpcGroup.RESIDENTS, TempleNpcGroup.of("Temple_Kweebec", false, false));
    }

    @Test
    void unknownRolesOutsidePassiveAndNeutralCountAsHostiles() {
        assertEquals(TempleNpcGroup.HOSTILES, TempleNpcGroup.of("Some_Mod_Npc", false, false));
        assertNull(TempleNpcGroup.of(null, false, false));
    }

    @Test
    void hostileRolesAreInNoFixedList() {
        for (String role :
                new String[] {"Trork_Warrior", "Goblin_Scrapper", "Skeleton_Fighter", "Test_Dummy_Stationary"}) {
            assertNull(TempleNpcGroup.of(role), role);
        }
        assertNull(TempleNpcGroup.of(null));
    }

    @Test
    void noRoleIsInTwoGroups() {
        int total = 0;
        for (TempleNpcGroup group : TempleNpcGroup.values()) {
            total += group.roles().size();
        }
        Set<String> all = new java.util.HashSet<>();
        for (TempleNpcGroup group : TempleNpcGroup.values()) {
            all.addAll(group.roles());
        }
        assertEquals(total, all.size());
    }

    @Test
    void eachGroupIsProtectedOnlyByItsOwnToggle() {
        for (TempleNpcGroup group : TempleNpcGroup.values()) {
            assertTrue(cancelsDamage(true, group, on(group)), group.name());
            for (TempleNpcGroup other : TempleNpcGroup.values()) {
                if (other != group) {
                    assertFalse(cancelsDamage(true, group, on(other)), group + " by " + other);
                }
            }
        }
    }

    @Test
    void hostilesAreDamageableUnlessTheirOwnToggleIsOn() {
        TempleNpcGroup trork = TempleNpcGroup.of("Trork_Warrior", false, true);
        assertFalse(cancelsDamage(
                true, trork, on(TempleNpcGroup.MERCHANTS, TempleNpcGroup.RESIDENTS, TempleNpcGroup.WILDLIFE)));
        assertTrue(cancelsDamage(true, trork, on(TempleNpcGroup.HOSTILES)));
    }

    @Test
    void hostilesOffKeepsHytaleOwnInvulnerability() {
        assertEquals(RESTORE, invulnerability(TempleNpcGroup.HOSTILES, true, on()));
        assertEquals(KEEP, invulnerability(TempleNpcGroup.HOSTILES, false, on()));
        assertEquals(KEEP, invulnerability(TempleNpcGroup.HOSTILES, false, on(TempleNpcGroup.HOSTILES)));
    }

    @Test
    void npcDamageOffBlocksEveryNpc() {
        assertTrue(cancelsDamage(false, null, on()));
        assertTrue(cancelsDamage(false, TempleNpcGroup.WILDLIFE, on()));
    }

    @Test
    void toggleOffRemovesRoleInvulnerabilityAndToggleOnRestoresIt() {
        assertEquals(REMOVE, invulnerability(TempleNpcGroup.RESIDENTS, true, on()));
        assertEquals(RESTORE, invulnerability(TempleNpcGroup.RESIDENTS, true, on(TempleNpcGroup.RESIDENTS)));
        assertEquals(KEEP, invulnerability(TempleNpcGroup.WILDLIFE, false, on(TempleNpcGroup.WILDLIFE)));
        assertEquals(REMOVE, invulnerability(TempleNpcGroup.WILDLIFE, false, on()));
    }

    @Test
    void rolesOutsideTheGroupsKeepTheirOwnInvulnerability() {
        assertEquals(KEEP, invulnerability(null, true, on()));
        assertEquals(KEEP, invulnerability(null, false, on(TempleNpcGroup.values())));
    }
}
