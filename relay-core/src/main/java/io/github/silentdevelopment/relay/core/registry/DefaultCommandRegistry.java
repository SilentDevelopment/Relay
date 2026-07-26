package io.github.silentdevelopment.relay.core.registry;

import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.CommandHandler;
import io.github.silentdevelopment.relay.registry.CommandRegistry;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class DefaultCommandRegistry<S> implements CommandRegistry<S> {

    private final Map<String, Command> rootsByLiteral = new LinkedHashMap<>();
    private final Set<Command> roots = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Command, CommandHandler<S>> handlers = new IdentityHashMap<>();

    @Override
    public void registerRoot(Command command) {
        Objects.requireNonNull(command, "command");
        registerLiteral(command.name(), command);

        for (String alias : command.aliases()) {
            registerLiteral(alias, command);
        }

        this.roots.add(command);
    }

    @Override
    public void bind(Command command, CommandHandler<S> handler) {
        this.handlers.put(Objects.requireNonNull(command, "command"), Objects.requireNonNull(handler, "handler"));
    }

    @Override
    public Collection<Command> roots() {
        LinkedHashSet<Command> ordered = new LinkedHashSet<>();

        for (Command command : this.rootsByLiteral.values()) {
            ordered.add(command);
        }

        return List.copyOf(ordered);
    }

    @Override
    public Optional<Command> root(String literal) {
        if (literal == null || literal.isBlank()) {
            return Optional.empty();
        }

        return Optional.ofNullable(this.rootsByLiteral.get(normalize(literal)));
    }

    @Override
    public Optional<CommandHandler<S>> handler(Command command) {
        return Optional.ofNullable(this.handlers.get(Objects.requireNonNull(command, "command")));
    }

    private void registerLiteral(String literal, Command command) {
        if (literal == null || literal.isBlank()) {
            throw new IllegalArgumentException("Command literal cannot be null or blank.");
        }

        Command existing = this.rootsByLiteral.putIfAbsent(normalize(literal), command);

        if (existing == null || existing == command) {
            return;
        }

        throw new IllegalStateException("Duplicate root command literal: " + literal);
    }

    private String normalize(String input) {
        return input.toLowerCase(Locale.ROOT);
    }


}
