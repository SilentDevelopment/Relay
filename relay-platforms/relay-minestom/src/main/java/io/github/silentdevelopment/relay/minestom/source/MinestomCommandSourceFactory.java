package io.github.silentdevelopment.relay.minestom.source;

import net.minestom.server.command.CommandSender;

@FunctionalInterface
public interface MinestomCommandSourceFactory<S> {

    S create(CommandSender sender);

}
