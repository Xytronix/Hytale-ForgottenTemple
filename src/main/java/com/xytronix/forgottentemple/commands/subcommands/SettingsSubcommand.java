package com.xytronix.forgottentemple.commands.subcommands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.xytronix.forgottentemple.ForgottenTempleMod;
import com.xytronix.forgottentemple.settings.TempleSettingsPage;
import javax.annotation.Nonnull;

public class SettingsSubcommand extends AbstractPlayerCommand {
    private final ForgottenTempleMod plugin;

    public SettingsSubcommand(ForgottenTempleMod plugin) {
        super("settings", "Open the Forgotten Temple settings page");
        this.plugin = plugin;
        requirePermission("forgottentemple.admin");
    }

    @Override
    protected void execute(
            @Nonnull CommandContext ctx,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> playerRef,
            @Nonnull PlayerRef playerData,
            @Nonnull World world) {
        TempleSettingsPage.open(plugin, playerRef, store, playerData);
    }
}
