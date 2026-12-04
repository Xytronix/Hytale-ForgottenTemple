package com.xytronix.forgottentemple.settings;

import com.xytronix.forgottentemple.ForgottenTempleMod;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Every on/off option of the mod, once: the {@code /ft <group> <option>} commands and the settings page are both built
 * from this table. Each section is one command group and one page section.
 */
public final class TempleSettings {

    public enum Section {
        PROTECTION("protect", "Protection"),
        SPAWN("spawn", "Spawn area"),
        WORLD("world", "World"),
        NPCS("npcs", "NPCs"),
        PHASING("phasing", "Per player");

        private final String group;
        private final String title;

        Section(String group, String title) {
            this.group = group;
            this.title = title;
        }

        /** The {@code /ft} subcommand of this group. */
        public String group() {
            return group;
        }

        public String title() {
            return title;
        }
    }

    /**
     * One on/off option. {@code on} reads it, {@code set} applies it (with the same meaning: true = on). {@code onText}
     * and {@code offText} are the replies after a change and describe the state.
     */
    public record Toggle(
            String id,
            Section section,
            String option,
            String label,
            String configKey,
            Predicate<ForgottenTempleMod> on,
            BiConsumer<ForgottenTempleMod, Boolean> set,
            String onText,
            String offText) {
        public String commandLine(boolean value) {
            return "ft " + section.group() + " " + option + (value ? " on" : " off");
        }

        public String command() {
            return section.group() + " " + option;
        }
    }

    public record Choice(String label, String argument, String stored) {}

    public record Select(
            String id,
            Section section,
            String label,
            String command,
            String configKey,
            List<Choice> choices,
            Function<ForgottenTempleMod, String> current) {
        public String commandLine(String argument) {
            return "ft " + command + " " + argument;
        }

        public String selected(ForgottenTempleMod plugin) {
            return choiceFor(current.apply(plugin));
        }

        public boolean isChoice(String argument) {
            for (Choice choice : choices) {
                if (choice.argument().equals(argument)) {
                    return true;
                }
            }
            return false;
        }

        public String choiceFor(String value) {
            String normalized = value == null ? "" : value;
            for (Choice choice : choices) {
                if (choice.stored().equalsIgnoreCase(normalized)) {
                    return choice.argument();
                }
            }
            return normalized;
        }
    }

    private static final String NPCS_DO_NOT_COME_BACK =
            " Killed temple NPCs do not come back while /ft npcs mobs is off or time is frozen (the defaults).";

    public static final List<Toggle> TOGGLES = List.of(
            new Toggle(
                    "ProtectStations",
                    Section.PROTECTION,
                    "stations",
                    "Stations (Lattice, lab benches, generator, lab teleporters, fragment portal, memory statue)",
                    "ProtectStations",
                    ForgottenTempleMod::isProtectStations,
                    ForgottenTempleMod::setProtectStations,
                    "Stations are protected: the Runebinder's Lattice, the Goblin Lab tinkering bench, generator and"
                            + " recipe-set benches, the lab teleporters, the fragment portal and the memory statue"
                            + " cannot be broken, damaged or blown up.",
                    "Stations are no longer protected: they can be broken wherever /ft protect build allows it."),
            new Toggle(
                    "ProtectPortals",
                    Section.PROTECTION,
                    "portals",
                    "Portals (entry, exit, Electrum teleporters)",
                    "ProtectPortals",
                    ForgottenTempleMod::isProtectPortals,
                    ForgottenTempleMod::setProtectPortals,
                    "Portals are protected in the temple: entry and exit portals and Electrum teleporters.",
                    "Portals in the temple are no longer protected: they can be broken wherever /ft protect build"
                            + " allows it."),
            new Toggle(
                    "ProtectTempleNPCs",
                    Section.PROTECTION,
                    "templenpcs",
                    "Temple NPCs (merchants and residents)",
                    "ProtectTempleNPCs",
                    ForgottenTempleMod::isProtectTempleNPCs,
                    ForgottenTempleMod::setProtectTempleNPCs,
                    "Temple NPCs are protected: the merchants (Kweebec merchant, Klops) and the residents (Kweebecs,"
                            + " Feran, goblins, Goblin Scientist) cannot be hurt.",
                    "Temple NPCs are no longer protected: merchants and residents can be hurt while /ft npcs damage is"
                            + " on. A killed merchant takes its shop with it." + NPCS_DO_NOT_COME_BACK),
            new Toggle(
                    "ProtectWildlife",
                    Section.PROTECTION,
                    "wildlife",
                    "Wildlife (passive animals)",
                    "ProtectWildlife",
                    ForgottenTempleMod::isProtectWildlife,
                    ForgottenTempleMod::setProtectWildlife,
                    "Wildlife is protected: passive animals, fish and birds in the temple cannot be hurt; predators"
                            + " and hostile creatures can.",
                    "Wildlife is no longer protected: passive animals, fish and birds can be hurt while /ft npcs damage"
                            + " is on." + NPCS_DO_NOT_COME_BACK),
            new Toggle(
                    "ProtectHostiles",
                    Section.PROTECTION,
                    "hostiles",
                    "Hostile mobs (makes them unkillable)",
                    "ProtectHostiles",
                    ForgottenTempleMod::isProtectHostiles,
                    ForgottenTempleMod::setProtectHostiles,
                    "Hostiles are protected: hostile mobs and predators in the temple are now unkillable.",
                    "Hostiles are no longer protected: hostile mobs and predators can be hurt while /ft npcs damage is"
                            + " on."),
            new Toggle(
                    "Build",
                    Section.PROTECTION,
                    "build",
                    "Building (whole temple)",
                    "ProtectWorld",
                    plugin -> !plugin.isProtectWorld(),
                    (plugin, on) -> plugin.setProtectWorld(!on),
                    "Building is allowed in the temple (the spawn area only with /ft spawn blocks off).",
                    "Building is off: blocks in the temple cannot be broken or placed."),
            new Toggle(
                    "BreakPortals",
                    Section.PROTECTION,
                    "breakportals",
                    "Players may break entry/exit portals in all worlds",
                    "AllowBreakPortals",
                    ForgottenTempleMod::isAllowBreakPortals,
                    ForgottenTempleMod::setAllowBreakPortals,
                    "Players may break entry and exit portals in all worlds.",
                    "Entry and exit portals are protected in all worlds."),
            new Toggle(
                    "ProtectSpawn",
                    Section.SPAWN,
                    "blocks",
                    "Block protection",
                    "ProtectSpawn",
                    ForgottenTempleMod::isProtectSpawn,
                    ForgottenTempleMod::setProtectSpawn,
                    "Spawn area blocks are protected: they cannot be broken or placed, also with /ft protect build on.",
                    "Spawn area blocks follow /ft protect build."),
            new Toggle(
                    "SafeSpawn",
                    Section.SPAWN,
                    "safe",
                    "Players take no damage (mobs, PvP, falls, everything)",
                    "GodModeAtSpawn",
                    ForgottenTempleMod::isGodModeAtSpawnEnabled,
                    ForgottenTempleMod::setGodModeAtSpawn,
                    "The spawn area is safe: players there take no damage of any kind and cannot hurt other players.",
                    "The spawn area is not safe: player damage there follows /ft world godmode, pvp and falldamage."),
            new Toggle(
                    "SpawnNpcs",
                    Section.SPAWN,
                    "npcs",
                    "NPCs cannot be damaged by players",
                    "ProtectNPCsAtSpawn",
                    ForgottenTempleMod::isProtectNPCsAtSpawn,
                    ForgottenTempleMod::setProtectNPCsAtSpawn,
                    "Spawn area NPCs are protected: players cannot damage NPCs standing in the spawn area.",
                    "Spawn area NPCs follow /ft npcs damage and the /ft protect NPC options."),
            new Toggle(
                    "Pvp",
                    Section.WORLD,
                    "pvp",
                    "PvP (whole temple)",
                    "DisablePvP",
                    plugin -> !plugin.isPvPDisabled(),
                    (plugin, on) -> plugin.setDisablePvP(!on),
                    "PvP is on in the temple (in the spawn area only with /ft spawn safe off).",
                    "PvP is off in the temple."),
            new Toggle(
                    "FallDamage",
                    Section.WORLD,
                    "falldamage",
                    "Fall damage (whole temple)",
                    "DisableFallDamage",
                    plugin -> !plugin.isFallDamageDisabled(),
                    (plugin, on) -> plugin.setDisableFallDamage(!on),
                    "Fall damage is on in the temple (in the spawn area only with /ft spawn safe off).",
                    "Fall damage is off in the temple."),
            new Toggle(
                    "ItemLoss",
                    Section.WORLD,
                    "itemloss",
                    "Item loss on death",
                    "ItemLoss",
                    ForgottenTempleMod::isItemLossEnabled,
                    ForgottenTempleMod::setItemLoss,
                    "Item loss is on: players drop their items when they die.",
                    "Item loss is off: players keep their items when they die."),
            new Toggle(
                    "GodMode",
                    Section.WORLD,
                    "godmode",
                    "Player invulnerability (whole temple)",
                    "GodMode",
                    ForgottenTempleMod::isGodModeEnabled,
                    ForgottenTempleMod::setGodMode,
                    "God mode is on: players in the temple cannot be damaged.",
                    "God mode is off: players can be damaged (in the spawn area only with /ft spawn safe off)."),
            new Toggle(
                    "Closed",
                    Section.WORLD,
                    "closed",
                    "Temple closed",
                    "WorldClosed",
                    ForgottenTempleMod::isWorldClosed,
                    ForgottenTempleMod::setWorldClosed,
                    "The temple is closed: players cannot enter.",
                    "The temple is open: players can enter."),
            new Toggle(
                    "NpcDamage",
                    Section.NPCS,
                    "damage",
                    "NPC damage (whole temple)",
                    "NPCDamageable",
                    ForgottenTempleMod::isNPCDamageable,
                    ForgottenTempleMod::setNPCDamageable,
                    "NPC damage is on: NPCs can be hurt, except the groups protected by /ft protect templenpcs,"
                            + " wildlife and hostiles, and NPCs in the spawn area while /ft spawn npcs is on.",
                    "NPC damage is off: NPCs in the temple cannot be hurt."),
            new Toggle(
                    "Mobs",
                    Section.NPCS,
                    "mobs",
                    "Mob spawning",
                    "DisableMobs",
                    plugin -> !plugin.isMobsDisabled(),
                    (plugin, on) -> plugin.setDisableMobs(!on),
                    "Mob spawning is on in the temple.",
                    "Mob spawning is off in the temple."),
            new Toggle(
                    "FreezeNpcs",
                    Section.NPCS,
                    "freeze",
                    "Freeze NPC movement",
                    "FreezeNPCs",
                    ForgottenTempleMod::isNPCsFrozen,
                    ForgottenTempleMod::setFreezeNPCs,
                    "NPCs are frozen: all NPC movement stopped.",
                    "NPCs are not frozen: NPCs can move."),
            new Toggle(
                    "Phasing",
                    Section.PHASING,
                    "lab",
                    "Goblin Lab per player",
                    "Phasing",
                    ForgottenTempleMod::isPhasing,
                    ForgottenTempleMod::setPhasing,
                    "Phasing is on: every player sees and uses their own Goblin Lab stations. Recorded memories stay one shared pool"
                            + " for the server, as in vanilla.",
                    "Phasing is off: the Goblin Lab is shared again."),
            new Toggle(
                    "MerchantStock",
                    Section.PHASING,
                    "merchant",
                    "Merchant stock per player",
                    "PerPlayerMerchantStock",
                    ForgottenTempleMod::isPerPlayerMerchantStock,
                    ForgottenTempleMod::setPerPlayerMerchantStock,
                    "Merchant stock is per player: each player gets their own stock at the temple merchant.",
                    "Merchant stock is shared again (vanilla)."));

    public static final List<Select> SELECTS = List.of(
            new Select(
                    "Time",
                    Section.WORLD,
                    "Frozen time",
                    "time",
                    "FreezeTime",
                    List.of(
                            new Choice("Instance default (08:00)", "instance", "instance"),
                            new Choice("Night", "night", "night"),
                            new Choice("Day", "day", "day"),
                            new Choice("Morning", "morning", "6:00"),
                            new Choice("Evening", "evening", "18:00"),
                            new Choice("Not frozen", "none", "")),
                    ForgottenTempleMod::getFreezeTime),
            new Select(
                    "Weather",
                    Section.WORLD,
                    "Forced weather",
                    "weather",
                    "ForcedWeather",
                    List.of(
                            new Choice("Temple", "temple", "Forgotten_Temple"),
                            new Choice("Sunny", "sunny", "Zone1_Sunny"),
                            new Choice("Rain", "rain", "Zone1_Rain"),
                            new Choice("Storm", "storm", "Zone1_Storm"),
                            new Choice("Fog", "fog", "Zone1_Foggy_Light"),
                            new Choice("Snow", "snow", "Zone3_Snow"),
                            new Choice("Void", "void", "Void"),
                            new Choice("Blood moon", "bloodmoon", "Blood_Moon"),
                            new Choice("Dynamic", "none", "")),
                    ForgottenTempleMod::getForcedWeather));

    public static final String RELOAD_COMMAND = "ft reload";

    private TempleSettings() {}

    public static Toggle toggle(String id) {
        for (Toggle toggle : TOGGLES) {
            if (toggle.id().equals(id)) {
                return toggle;
            }
        }
        return null;
    }

    public static Select select(String id) {
        for (Select select : SELECTS) {
            if (select.id().equals(id)) {
                return select;
            }
        }
        return null;
    }

    /** The options of one group, in table order. */
    public static List<Toggle> options(Section section) {
        List<Toggle> out = new ArrayList<>();
        for (Toggle toggle : TOGGLES) {
            if (toggle.section() == section) {
                out.add(toggle);
            }
        }
        return out;
    }
}
