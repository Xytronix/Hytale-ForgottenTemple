package com.xytronix.forgottentemple.commands;

import com.hypixel.hytale.common.util.StringUtil;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractAsyncCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.xytronix.forgottentemple.ForgottenTempleMod;
import com.xytronix.forgottentemple.commands.subcommands.DebugSubcommand;
import com.xytronix.forgottentemple.commands.subcommands.PhasingAdminSubcommand;
import com.xytronix.forgottentemple.commands.subcommands.ReloadSubcommand;
import com.xytronix.forgottentemple.commands.subcommands.SettingsSubcommand;
import com.xytronix.forgottentemple.commands.subcommands.StatusSubcommand;
import com.xytronix.forgottentemple.commands.subcommands.TimeSubcommand;
import com.xytronix.forgottentemple.commands.subcommands.WeatherSubcommand;
import com.xytronix.forgottentemple.settings.TempleSettings;
import com.xytronix.forgottentemple.settings.TempleSettingsPage;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nonnull;

public class ForgottenTempleCommand extends AbstractAsyncCommand {

    private final ForgottenTempleMod plugin;

    public ForgottenTempleCommand(ForgottenTempleMod plugin) {
        super("ft", "Forgotten Temple settings page; subcommands change single settings from chat or the console");
        this.plugin = plugin;
        requirePermission("forgottentemple.admin");
        setAllowsExtraArguments(true);

        addSubCommand(new SettingsSubcommand(plugin));
        for (TempleSettings.Section section : TempleSettings.Section.values()) {
            OptionGroupCommand group = new OptionGroupCommand(plugin, section);
            if (section == TempleSettings.Section.PHASING) {
                group.addSubCommand(new PhasingAdminSubcommand(PhasingAdminSubcommand.Kind.RESET));
                group.addSubCommand(new PhasingAdminSubcommand(PhasingAdminSubcommand.Kind.STATUS));
            }
            addSubCommand(group);
        }
        addSubCommand(new WeatherSubcommand(plugin));
        addSubCommand(new TimeSubcommand(plugin));
        addSubCommand(new DebugSubcommand(plugin));
        addSubCommand(new ReloadSubcommand(plugin));
        addSubCommand(new StatusSubcommand(plugin));
    }

    @Nonnull
    @Override
    public Message getUsageString(@Nonnull CommandSender sender) {
        return getUsageShort(sender, false);
    }

    @Override
    protected CompletableFuture<Void> executeAsync(@Nonnull CommandContext ctx) {
        String[] tokens = ctx.getInputString().trim().split("\\s+");
        if (tokens.length > 1) {
            String prefix = "\n/" + getFullyQualifiedName() + " ";
            ctx.sendMessage(Message.translation("server.commands.parsing.error.commandCollectionSubcommandNotFound")
                    .param("subcommand", tokens[1])
                    .param(
                            "suggestions",
                            prefix
                                    + String.join(
                                            prefix,
                                            StringUtil.sortByFuzzyDistance(
                                                    tokens[1], getSubCommands().keySet(), 5))));
            return CompletableFuture.completedFuture(null);
        }
        Ref<EntityStore> ref = ctx.senderAsPlayerRef();
        if (ref == null || !ref.isValid()) {
            ctx.sendMessage(Message.raw("/ft opens the settings page in game. Subcommands:")
                    .insert("\n")
                    .insert(getUsageString(ctx.sender())));
            return CompletableFuture.completedFuture(null);
        }
        Store<EntityStore> store = ref.getStore();
        return runAsync(
                ctx,
                () -> {
                    PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
                    if (playerRef != null) {
                        TempleSettingsPage.open(plugin, ref, store, playerRef);
                    }
                },
                store.getExternalData().getWorld());
    }
}
