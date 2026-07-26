package io.github.silentdevelopment.relay.core.dispatch;

import io.github.silentdevelopment.relay.argument.reader.ArgumentReader;
import io.github.silentdevelopment.relay.argument.reader.ArgumentReaderFactory;
import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.CommandHandler;
import io.github.silentdevelopment.relay.core.argument.reader.DefaultArgumentReaderFactory;
import io.github.silentdevelopment.relay.core.invocation.DefaultCommandInvoker;
import io.github.silentdevelopment.relay.core.match.DefaultCommandMatcher;
import io.github.silentdevelopment.relay.core.registry.DefaultCommandRegistry;
import io.github.silentdevelopment.relay.core.requirement.DefaultCommandAccessResolver;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchResult;
import io.github.silentdevelopment.relay.dispatch.CommandDispatcher;
import io.github.silentdevelopment.relay.invocation.CommandInvocation;
import io.github.silentdevelopment.relay.invocation.CommandInvoker;
import io.github.silentdevelopment.relay.match.CommandMatch;
import io.github.silentdevelopment.relay.match.CommandMatchResult;
import io.github.silentdevelopment.relay.match.CommandMatcher;
import io.github.silentdevelopment.relay.registry.CommandRegistry;
import io.github.silentdevelopment.relay.requirement.CommandAccessResolver;
import io.github.silentdevelopment.relay.text.CommandTexts;

import java.util.Objects;

public final class DefaultCommandDispatcher<S> implements CommandDispatcher<S> {

    private final CommandMatcher matcher;
    private final ArgumentReaderFactory readerFactory;
    private final CommandRegistry<S> registry;
    private final CommandInvoker<S> invoker;

    public DefaultCommandDispatcher() {
        this(new DefaultCommandMatcher(), new DefaultArgumentReaderFactory(), new DefaultCommandRegistry<>(), new DefaultCommandAccessResolver<>());
    }

    public DefaultCommandDispatcher(CommandMatcher matcher, ArgumentReaderFactory readerFactory, CommandAccessResolver<S> accessResolver) {
        this(matcher, readerFactory, new DefaultCommandRegistry<>(), accessResolver);
    }

    public DefaultCommandDispatcher(CommandMatcher matcher, ArgumentReaderFactory readerFactory, CommandRegistry<S> registry, CommandAccessResolver<S> accessResolver) {
        this(matcher, readerFactory, registry, new DefaultCommandInvoker<>(registry, accessResolver));
    }

    public DefaultCommandDispatcher(CommandMatcher matcher, ArgumentReaderFactory readerFactory, CommandRegistry<S> registry, CommandInvoker<S> invoker) {
        this.matcher = Objects.requireNonNull(matcher, "matcher");
        this.readerFactory = Objects.requireNonNull(readerFactory, "readerFactory");
        this.registry = Objects.requireNonNull(registry, "registry");
        this.invoker = Objects.requireNonNull(invoker, "invoker");
    }

    @Override
    public void registerRoot(Command command) {
        this.registry.registerRoot(command);
    }

    @Override
    public void bind(Command command, CommandHandler<S> handler) {
        this.registry.bind(command, handler);
    }

    @Override
    public CommandDispatchResult dispatch(S source, String label, String arguments) {
        Objects.requireNonNull(source, "source");

        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label cannot be null or blank.");
        }

        Command root = this.registry.root(label).orElse(null);

        if (root == null) {
            return CommandDispatchResult.unknownCommand();
        }

        ArgumentReader reader;

        try {
            reader = this.readerFactory.create(arguments);
        } catch (IllegalArgumentException exception) {
            return CommandDispatchResult.invalidUsage(root, null, CommandTexts.invalidUsage(exception.getMessage()));
        }

        CommandMatchResult result = this.matcher.match(root, reader);

        if (result.isFailure()) {
            return CommandDispatchResult.invalidUsage(result.getCommand().orElse(root), result.getSignature().orElse(null), CommandTexts.invalidUsage(result.getError().orElse("Invalid usage.")));
        }

        CommandMatch match = result.getMatch();
        CommandInvocation<S> invocation = new CommandInvocation<>(source, label, arguments, match.getPath(), match.getCommand(), match.getSignature(), match.getValues(), match.getOptions(), match.getOptionValues());
        return this.invoker.invoke(invocation);
    }

    public CommandRegistry<S> registry() {
        return this.registry;
    }

    public CommandInvoker<S> invoker() {
        return this.invoker;
    }

}
