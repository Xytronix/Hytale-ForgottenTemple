package com.xytronix.forgottentemple.npc;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;

public enum TempleNpcGroup {
    MERCHANTS(Set.of(
            "Klops_Merchant",
            "Klops_Merchant_Patrol",
            "Klops_Merchant_Wandering",
            "Temple_Klops",
            "Temple_Klops_Merchant",
            "Temple_Kweebec_Merchant")),
    RESIDENTS(Set.of(
            "Goblin_Lab_Scrapper",
            "Goblin_Scientist",
            "Temple_Feran",
            "Temple_Feran_Longtooth",
            "Temple_Goblin_Lab_Repair_Static",
            "Temple_Goblin_Scrapper",
            "Temple_Goblin_Scrapper_Sleep_Static",
            "Temple_Kweebec",
            "Temple_Kweebec_Elder",
            "Temple_Kweebec_Razorleaf",
            "Temple_Kweebec_Razorleaf_Guard",
            "Temple_Kweebec_Razorleaf_Patrol",
            "Temple_Kweebec_Razorleaf_Patrol1",
            "Temple_Kweebec_Razorleaf_Patrol2",
            "Temple_Kweebec_Razorleaf_Patrol3",
            "Temple_Kweebec_Razorleaf_Patrol4",
            "Temple_Kweebec_Razorleaf_Patrol5",
            "Temple_Kweebec_Rootling_Static",
            "Temple_Kweebec_Scared",
            "Temple_Kweebec_Seedling",
            "Temple_Kweebec_Seedling_Static",
            "Temple_Kweebec_Static",
            "Temple_Mithril_Guard")),
    WILDLIFE(Set.of(
            "Minnow",
            "Temple_Bluebird",
            "Temple_Bunny",
            "Temple_Deer_Doe",
            "Temple_Deer_Stag",
            "Temple_Duck",
            "Temple_Finch_Green",
            "Temple_Frog_Blue",
            "Temple_Frog_Green",
            "Temple_Frog_Orange",
            "Temple_Owl_Brown",
            "Temple_Squirrel")),
    HOSTILES(Set.of());

    private static final Map<String, TempleNpcGroup> BY_ROLE = new HashMap<>();
    private static final Set<String> AGGRESSIVE_ROLES = Set.of("Chicken_Undead", "Piranha", "Piranha_Black");

    static {
        for (TempleNpcGroup group : values()) {
            for (String role : group.roles) {
                BY_ROLE.put(role, group);
            }
        }
    }

    private final Set<String> roles;

    TempleNpcGroup(Set<String> roles) {
        this.roles = roles;
    }

    @Nullable
    public static TempleNpcGroup of(@Nullable String roleName) {
        return roleName == null ? null : BY_ROLE.get(roleName);
    }

    @Nullable
    public static TempleNpcGroup of(
            @Nullable String roleName, boolean passiveOrNeutralAnimal, boolean aggressiveAnimal) {
        TempleNpcGroup listed = of(roleName);
        if (listed != null) {
            return listed;
        }
        if (passiveOrNeutralAnimal && !aggressiveAnimal && !AGGRESSIVE_ROLES.contains(roleName)) {
            return WILDLIFE;
        }
        return roleName == null ? null : HOSTILES;
    }

    public Set<String> roles() {
        return roles;
    }
}
