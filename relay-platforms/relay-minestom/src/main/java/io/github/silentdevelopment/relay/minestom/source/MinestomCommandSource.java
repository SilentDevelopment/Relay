package io.github.silentdevelopment.relay.minestom.source;

import net.minestom.server.command.CommandSender;
import net.minestom.server.command.ConsoleSender;
import net.minestom.server.entity.Player;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class MinestomCommandSource {

    private final CommandSender sender;
    private final UUID playerId;

    private MinestomCommandSource(CommandSender sender, UUID playerId) {
        this.sender = Objects.requireNonNull(sender, "sender");
        this.playerId = playerId;
    }

    public static MinestomCommandSource of(CommandSender sender) {
        Objects.requireNonNull(sender, "sender");

        if (sender instanceof Player player) {
            return new MinestomCommandSource(sender, player.getUuid());
        }

        return new MinestomCommandSource(sender, null);
    }

    public CommandSender sender() {
        return this.sender;
    }

    public boolean isPlayer() {
        return this.playerId != null;
    }

    public boolean isConsole() {
        return this.sender instanceof ConsoleSender;
    }

    public Optional<UUID> playerId() {
        return Optional.ofNullable(this.playerId);
    }

    public Optional<Player> player() {
        if (!(this.sender instanceof Player player)) {
            return Optional.empty();
        }

        return Optional.of(player);
    }

}
