package io.github.silentdevelopment.relay.minestom.argument;

import io.github.silentdevelopment.relay.argument.Argument;

public interface MinestomArgumentAdapter<T> {

    net.minestom.server.command.builder.arguments.Argument<T> create(Argument<T> argument, String nativeIdentifier);

    MinestomArgumentShape shape(Argument<T> argument);

}
