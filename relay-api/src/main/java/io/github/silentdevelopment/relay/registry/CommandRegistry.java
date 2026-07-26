package io.github.silentdevelopment.relay.registry;

import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.CommandHandler;

import java.util.Collection;
import java.util.Optional;

public interface CommandRegistry<S> {

    void registerRoot(Command command);

    void bind(Command command, CommandHandler<S> handler);

    Collection<Command> roots();

    Optional<Command> root(String literal);

    Optional<CommandHandler<S>> handler(Command command);

}
