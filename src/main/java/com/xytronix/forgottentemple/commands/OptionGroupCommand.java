package com.xytronix.forgottentemple.commands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.xytronix.forgottentemple.ForgottenTempleMod;
import com.xytronix.forgottentemple.settings.TempleSettings;
import com.xytronix.forgottentemple.settings.TempleSettings.Section;
import com.xytronix.forgottentemple.settings.TempleSettings.Toggle;
import java.awt.Color;
import java.util.Locale;
import javax.annotation.Nonnull;

/**
 * {@code /ft <group>}: lists the group's options with their current values; {@code /ft <group> <option> [on|off]}
 * (one subcommand per option, so the server completes option names) changes one. An unknown option lists the group.
 */
public class OptionGroupCommand extends AbstractPlayerCommand {
    static final String PERMISSION = "forgottentemple.admin";

    private static final Color GREEN = new Color(85, 255, 85);
    private static final Color RED = new Color(255, 85, 85);
    private static final Color YELLOW = new Color(255, 255, 85);
    private static final Color AQUA = new Color(85, 255, 255);

    private final ForgottenTempleMod plugin;
    private final Section section;

    public OptionGroupCommand(ForgottenTempleMod plugin, Section section) {
        super(section.group(), section.title() + " options: /ft " + section.group() + " <option> [on|off]");
        this.plugin = plugin;
        this.section = section;
        setAllowsExtraArguments(true);
        requirePermission(PERMISSION);
        for (Toggle toggle : TempleSettings.options(section)) {
            addSubCommand(new OptionCommand(plugin, toggle));
        }
    }

    @Override
    protected void execute(
            @Nonnull CommandContext ctx,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> playerRef,
            @Nonnull PlayerRef playerData,
            @Nonnull World world) {
        String unknown = tokenAfter(ctx.getInputString(), section.group());
        if (unknown != null) {
            playerData.sendMessage(Message.raw("Unknown option: " + unknown).color(RED));
        }
        sendOptions(playerData, plugin, section);
    }

    static void sendOptions(PlayerRef player, ForgottenTempleMod plugin, Section section) {
        player.sendMessage(Message.raw(section.title() + " options (/ft " + section.group() + " <option> [on|off]):")
                .color(AQUA));
        for (Toggle toggle : TempleSettings.options(section)) {
            boolean on = toggle.on().test(plugin);
            player.sendMessage(Message.raw("  " + toggle.option() + ": " + (on ? "ON" : "OFF") + " - " + toggle.label())
                    .color(on ? GREEN : RED));
        }
        if (section == Section.PHASING) {
            player.sendMessage(Message.raw("  /ft phasing reset <player> | status [player] - Goblin Lab progress")
                    .color(YELLOW));
        }
    }

    /** The token after the first {@code word} in a command line, or null. */
    static String tokenAfter(String input, String word) {
        String[] tokens = input.trim().split("\\s+");
        for (int i = 0; i < tokens.length - 1; i++) {
            if (tokens[i].equalsIgnoreCase(word)) {
                return tokens[i + 1];
            }
        }
        return null;
    }

    /** The token after {@code group option} in a command line ({@code ft protect stations off} -> off), or null. */
    static String stateToken(String input, String group, String option) {
        String[] tokens = input.trim().split("\\s+");
        for (int i = 0; i < tokens.length - 2; i++) {
            if (tokens[i].equalsIgnoreCase(group) && tokens[i + 1].equalsIgnoreCase(option)) {
                return tokens[i + 2];
            }
        }
        return null;
    }

    /** {@code /ft <group> <option> [on|off]}; no state toggles. */
    static final class OptionCommand extends AbstractPlayerCommand {
        private final ForgottenTempleMod plugin;
        private final Toggle toggle;

        OptionCommand(ForgottenTempleMod plugin, Toggle toggle) {
            super(toggle.option(), toggle.label());
            this.plugin = plugin;
            this.toggle = toggle;
            setAllowsExtraArguments(true);
            requirePermission(PERMISSION);
        }

        @Override
        protected void execute(
                @Nonnull CommandContext ctx,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> playerRef,
                @Nonnull PlayerRef playerData,
                @Nonnull World world) {
            boolean current = toggle.on().test(plugin);
            Boolean wanted =
                    parseState(stateToken(ctx.getInputString(), toggle.section().group(), toggle.option()), current);
            if (wanted == null) {
                playerData.sendMessage(Message.raw("Usage: /ft " + toggle.command() + " [on|off]")
                        .color(YELLOW));
                return;
            }
            if (wanted == current) {
                playerData.sendMessage(
                        Message.raw("/ft " + toggle.command() + " is already " + (current ? "on" : "off") + ".")
                                .color(YELLOW));
                return;
            }
            toggle.set().accept(plugin, wanted);
            playerData.sendMessage(
                    Message.raw(wanted ? toggle.onText() : toggle.offText()).color(wanted ? GREEN : RED));
        }

        /** on/enable/true, off/disable/false, no state = toggle; anything else = null. */
        static Boolean parseState(String state, boolean current) {
            if (state == null) {
                return !current;
            }
            return switch (state.toLowerCase(Locale.ROOT)) {
                case "on", "enable", "true" -> true;
                case "off", "disable", "false" -> false;
                default -> null;
            };
        }
    }
}
