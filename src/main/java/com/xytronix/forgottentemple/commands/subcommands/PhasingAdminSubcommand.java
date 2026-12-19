package com.xytronix.forgottentemple.commands.subcommands;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractAsyncCommand;
import com.xytronix.forgottentemple.phasing.PhaseAdmin;
import java.awt.Color;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nonnull;

public class PhasingAdminSubcommand extends AbstractAsyncCommand {
    public enum Kind {
        RESET("reset", "Clear one player's Goblin Lab progress: /ft phasing reset <player name|uuid>"),
        STATUS("status", "List Goblin Lab progress: /ft phasing status [player]");

        private final String word;
        private final String description;

        Kind(String word, String description) {
            this.word = word;
            this.description = description;
        }
    }

    private static final Color YELLOW = new Color(255, 255, 85);
    private static final String USAGE = "Usage: /ft phasing reset <player name|uuid>"
            + " (clears that player's Goblin Lab progress only, not merchant stock or memories)"
            + " | /ft phasing status [player]";

    public PhasingAdminSubcommand(Kind kind) {
        super(kind.word, kind.description);
        setAllowsExtraArguments(true);
        requirePermission("forgottentemple.admin");
    }

    @Nonnull
    @Override
    protected CompletableFuture<Void> executeAsync(@Nonnull CommandContext ctx) {
        PhaseAdmin.Request request = PhaseAdmin.parse(wordsAfter(ctx.getInputString(), "phasing"));
        switch (request.kind()) {
            case RESET ->
                ctx.sendMessage(Message.raw(PhaseAdmin.reset(request.arg())).color(YELLOW));
            case STATUS -> {
                for (String line : PhaseAdmin.status(request.arg())) {
                    ctx.sendMessage(Message.raw(line).color(YELLOW));
                }
            }
            case USAGE -> ctx.sendMessage(Message.raw(USAGE).color(YELLOW));
        }
        return CompletableFuture.completedFuture(null);
    }

    static String[] wordsAfter(String input, String command) {
        String[] tokens = input.trim().split("\\s+");
        for (int i = 0; i < tokens.length; i++) {
            if (tokens[i].equalsIgnoreCase(command)) {
                return Arrays.copyOfRange(tokens, i + 1, tokens.length);
            }
        }
        return new String[0];
    }
}
