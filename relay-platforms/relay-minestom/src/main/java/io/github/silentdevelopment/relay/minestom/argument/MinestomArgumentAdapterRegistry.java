package io.github.silentdevelopment.relay.minestom.argument;

import io.github.silentdevelopment.relay.argument.ArgumentType;

import java.util.Optional;

public interface MinestomArgumentAdapterRegistry {

    <T> void register(String typeIdentifier, Class<T> type, MinestomArgumentAdapter<T> adapter);

    <T> Optional<MinestomArgumentAdapter<T>> find(ArgumentType<T> type);

}
