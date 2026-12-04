package com.xytronix.forgottentemple.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.annotations.SerializedName;
import com.xytronix.forgottentemple.ForgottenTempleMod;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TempleSettingsTest {

    private static ForgottenTempleMod bareMod() throws Exception {
        Field unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        Object unsafe = unsafeField.get(null);
        return (ForgottenTempleMod)
                unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, ForgottenTempleMod.class);
    }

    private static List<Field> booleanFields() {
        List<Field> out = new ArrayList<>();
        for (Field field : ForgottenTempleMod.class.getDeclaredFields()) {
            if (field.getType() == boolean.class && !Modifier.isStatic(field.getModifiers())) {
                field.setAccessible(true);
                out.add(field);
            }
        }
        return out;
    }

    /** Runs a setter on a mod without a server: the field is assigned before world/save side effects fail. */
    private static void set(TempleSettings.Toggle toggle, ForgottenTempleMod mod, boolean value) {
        try {
            toggle.set().accept(mod, value);
        } catch (RuntimeException | LinkageError noServer) {
            // applyToTempleWorld / applyNpcProtection / logging need a running server
        }
    }

    @Test
    void everyOptionSetsOneFieldThatItsCheckboxReadsAndItsConfigKeyStores() throws Exception {
        ForgottenTempleMod mod = bareMod();
        List<Field> fields = booleanFields();
        for (TempleSettings.Toggle toggle : TempleSettings.TOGGLES) {
            set(toggle, mod, true);
            assertTrue(toggle.on().test(mod), toggle.command() + " on");
            Map<Field, Boolean> afterOn = new java.util.HashMap<>();
            for (Field field : fields) {
                afterOn.put(field, field.getBoolean(mod));
            }
            set(toggle, mod, false);
            assertFalse(toggle.on().test(mod), toggle.command() + " off");
            List<Field> changed = new ArrayList<>();
            for (Field field : fields) {
                if (field.getBoolean(mod) != afterOn.get(field)) {
                    changed.add(field);
                }
            }
            assertEquals(1, changed.size(), toggle.command() + " changes " + changed);
            Field stored = Class.forName(ForgottenTempleMod.class.getName() + "$ModConfig")
                    .getDeclaredField(changed.get(0).getName());
            assertEquals(
                    toggle.configKey(),
                    stored.getAnnotation(SerializedName.class).value(),
                    toggle.command());
        }
    }

    @Test
    void optionNamesAreUniqueWithinTheirGroupAndEveryGroupHasOptions() {
        for (TempleSettings.Section section : TempleSettings.Section.values()) {
            Set<String> names = new HashSet<>();
            for (TempleSettings.Toggle toggle : TempleSettings.options(section)) {
                assertTrue(names.add(toggle.option()), toggle.command());
                assertEquals(toggle.option(), toggle.option().toLowerCase(), toggle.command());
            }
            assertFalse(names.isEmpty(), section.group());
        }
        Set<String> keys = new HashSet<>();
        for (TempleSettings.Toggle toggle : TempleSettings.TOGGLES) {
            assertTrue(keys.add(toggle.configKey()), toggle.configKey());
        }
    }

    @Test
    void groupsAreTheOwnersGroupsWithTheirOptions() {
        assertEquals(
                List.of("stations", "portals", "templenpcs", "wildlife", "hostiles", "build", "breakportals"),
                options(TempleSettings.Section.PROTECTION));
        assertEquals(List.of("blocks", "safe", "npcs"), options(TempleSettings.Section.SPAWN));
        assertEquals(
                List.of("pvp", "falldamage", "itemloss", "godmode", "closed"), options(TempleSettings.Section.WORLD));
        assertEquals(List.of("damage", "mobs", "freeze"), options(TempleSettings.Section.NPCS));
        assertEquals(List.of("lab", "merchant"), options(TempleSettings.Section.PHASING));
    }

    private static List<String> options(TempleSettings.Section section) {
        return TempleSettings.options(section).stream()
                .map(TempleSettings.Toggle::option)
                .toList();
    }

    @Test
    void sectionContainersExistInThePage() throws Exception {
        String page = Files.readString(Path.of("src/main/resources/Common/UI/Custom/" + TempleSettingsPage.PAGE_UI));
        for (TempleSettings.Section section : TempleSettings.Section.values()) {
            assertTrue(page.contains("Group " + TempleSettingsPage.container(section) + " {"), section.name());
        }
        assertTrue(page.contains("#ReloadButton"));
    }

    @Test
    void rowsRunTheirGroupCommand() {
        assertEquals(
                "ft protect wildlife off",
                TempleSettings.toggle("ProtectWildlife").commandLine(false));
        assertEquals("ft protect build on", TempleSettings.toggle("Build").commandLine(true));
        assertEquals("ft spawn safe off", TempleSettings.toggle("SafeSpawn").commandLine(false));
        assertEquals("ft world pvp on", TempleSettings.toggle("Pvp").commandLine(true));
        assertEquals("ft npcs damage on", TempleSettings.toggle("NpcDamage").commandLine(true));
        assertEquals("ft phasing lab on", TempleSettings.toggle("Phasing").commandLine(true));
        assertEquals("ft time night", TempleSettings.select("Time").commandLine("night"));
    }

    @Test
    void dropdownChoicesShowTheSavedValue() {
        TempleSettings.Select time = TempleSettings.select("Time");
        TempleSettings.Select weather = TempleSettings.select("Weather");
        assertEquals("morning", time.choiceFor("6:00"));
        assertEquals("instance", time.choiceFor("instance"));
        assertEquals("none", time.choiceFor(null));
        assertEquals("rain", weather.choiceFor("Zone1_Rain"));
        assertEquals("none", weather.choiceFor(null));
        assertEquals("Zone3_Snow_Heavy", weather.choiceFor("Zone3_Snow_Heavy"));
    }

    @Test
    void dataEventsBecomeTheMatchingCommand() {
        assertEquals(
                "ft protect hostiles on",
                TempleSettingsPage.commandFor(
                        TempleSettingsPage.PageData.of("Toggle", "ProtectHostiles", true, null), null));
        assertEquals(
                "ft weather none",
                TempleSettingsPage.commandFor(TempleSettingsPage.PageData.of("Select", "Weather", null, "none"), null));
        assertEquals(
                "ft reload",
                TempleSettingsPage.commandFor(TempleSettingsPage.PageData.of("Reload", null, null, null), null));
        assertNull(TempleSettingsPage.commandFor(
                TempleSettingsPage.PageData.of("Select", "Weather", null, "say hi"), null));
        assertNull(TempleSettingsPage.commandFor(TempleSettingsPage.PageData.of("Toggle", "Nope", true, null), null));
    }

    @Test
    void rowSelectorsAreUniqueAndPerSection() {
        Map<String, String> selectors = TempleSettingsPage.rowSelectors();
        assertEquals(
                TempleSettings.TOGGLES.size() + TempleSettings.SELECTS.size(),
                new HashSet<>(selectors.values()).size());
        assertEquals("#ProtectionRows[0]", selectors.get("ProtectStations"));
        assertEquals("#SpawnRows[1]", selectors.get("SafeSpawn"));
        assertEquals("#WorldRows[5]", selectors.get("Time"));
        assertEquals("#NpcsRows[2]", selectors.get("FreezeNpcs"));
    }
}
