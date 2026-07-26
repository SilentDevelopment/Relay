package io.github.silentdevelopment.relay.minestom.option;

import io.github.silentdevelopment.relay.command.option.CommandOption;
import io.github.silentdevelopment.relay.command.option.ValueCommandOption;

import java.util.Map;
import java.util.Objects;
import java.util.Set;

public record MinestomResolvedOptions(Set<CommandOption> options, Map<ValueCommandOption<?>, Object> values) {

    public MinestomResolvedOptions {
        options = Set.copyOf(Objects.requireNonNull(options, "options"));
        values = Map.copyOf(Objects.requireNonNull(values, "values"));
    }

    public static MinestomResolvedOptions empty() {
        return new MinestomResolvedOptions(Set.of(), Map.of());
    }

}
