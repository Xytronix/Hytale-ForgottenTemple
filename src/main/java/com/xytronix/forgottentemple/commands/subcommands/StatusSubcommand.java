package com.xytronix.forgottentemple.commands.subcommands;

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
import com.xytronix.forgottentemple.settings.TempleSettings.Toggle;
import java.awt.Color;
import javax.annotation.Nonnull;

public class StatusSubcommand extends AbstractPlayerCommand {
    private final ForgottenTempleMod plugin;

    private static final Color GOLD = new Color(255, 170, 0);
    private static final Color GREEN = new Color(85, 255, 85);
    private static final Color RED = new Color(255, 85, 85);
    private static final Color AQUA = new Color(85, 255, 255);
    private static final Color GRAY = new Color(170, 170, 170);
    private static final Color WHITE = new Color(255, 255, 255);

    public StatusSubcommand(ForgottenTempleMod plugin) {
        super("status", "Show current temple settings");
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
        playerData.sendMessage(Message.raw("=== Forgotten Temple Settings ===").color(GOLD));
        for (TempleSettings.Section section : TempleSettings.Section.values()) {
            playerData.sendMessage(Message.raw(section.title() + " (/ft " + section.group() + " <option> [on|off]):")
                    .color(AQUA));
            for (Toggle toggle : TempleSettings.options(section)) {
                sendSettingLine(
                        playerData,
                        "  " + toggle.option() + " - " + toggle.label(),
                        toggle.on().test(plugin));
            }
        }

        playerData.sendMessage(Message.raw("Other:").color(AQUA));
        String weather = plugin.getForcedWeather();
        sendValueLine(
                playerData, "  Forced Weather", weather != null && !weather.isEmpty() ? weather : "None (dynamic)");
        String time = plugin.getFreezeTime();
        sendValueLine(
                playerData, "  Frozen Time", time != null && !time.isEmpty() ? formatTime(time) : "None (dynamic)");
        String worldLayout = plugin.getTempleWorldLayout();
        sendValueLine(playerData, "  Temple Layout", worldLayout != null ? worldLayout : "Not created yet");
        sendValueLine(playerData, "  TempleLayout (config, new worlds)", plugin.getTempleLayout());
        sendSettingLine(playerData, "  Debug logging", plugin.isDebugMode());

        playerData.sendMessage(Message.raw("Commands:").color(GRAY));
        playerData.sendMessage(
                Message.raw("  /ft protect|spawn|world|npcs|phasing lists a group; add <option> [on|off] to change one")
                        .color(WHITE));
        playerData.sendMessage(Message.raw("  /ft weather [temple/sunny/rain/storm/snow/none|AssetName]")
                .color(WHITE));
        playerData.sendMessage(Message.raw("  /ft time [instance/day/night/morning/evening/HH:MM/none]")
                .color(WHITE));
        playerData.sendMessage(
                Message.raw("  /ft phasing reset <player> | status [player]").color(WHITE));
        playerData.sendMessage(
                Message.raw("  /ft reload | status | debug [on/off]").color(WHITE));
        playerData.sendMessage(
                Message.raw("  /ft or /ft settings opens the settings page").color(WHITE));
    }

    private void sendSettingLine(PlayerRef player, String name, boolean enabled) {
        Color statusColor = enabled ? GREEN : RED;
        String status = enabled ? "ON" : "OFF";
        player.sendMessage(Message.raw(name + ": " + status).color(statusColor));
    }

    private void sendValueLine(PlayerRef player, String name, String value) {
        player.sendMessage(Message.raw(name + ": " + value).color(GRAY));
    }

    private String formatTime(String time) {
        if ("instance".equalsIgnoreCase(time)) {
            return "instance default (08:00)";
        } else if ("day".equalsIgnoreCase(time)) {
            return "day (12:00)";
        } else if ("night".equalsIgnoreCase(time)) {
            return "night (03:00)";
        }
        return time;
    }
}
