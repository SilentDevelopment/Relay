package io.github.silentdevelopment.relay.core.invocation;

import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.CommandHandler;
import io.github.silentdevelopment.relay.core.command.context.DefaultCommandContext;
import io.github.silentdevelopment.relay.core.registry.DefaultCommandRegistry;
import io.github.silentdevelopment.relay.core.requirement.DefaultCommandAccessResolver;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchResult;
import io.github.silentdevelopment.relay.invocation.CommandInvocation;
import io.github.silentdevelopment.relay.invocation.CommandInvoker;
import io.github.silentdevelopment.relay.registry.CommandRegistry;
import io.github.silentdevelopment.relay.requirement.CommandAccessResolver;
import io.github.silentdevelopment.relay.requirement.RequirementResult;
import io.github.silentdevelopment.relay.text.CommandText;
import io.github.silentdevelopment.relay.text.CommandTexts;

import java.util.Objects;

public final class DefaultCommandInvoker<S> implements CommandInvoker<S> {

    private final CommandRegistry<S> registry;
    private final CommandAccessResolver<S> accessResolver;

    public DefaultCommandInvoker() {
        this(new DefaultCommandRegistry<>(), new DefaultCommandAccessResolver<>());
    }

    public DefaultCommandInvoker(CommandRegistry<S> registry) {
        this(registry, new DefaultCommandAccessResolver<>());
    }

    public DefaultCommandInvoker(CommandRegistry<S> registry, CommandAccessResolver<S> accessResolver) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.accessResolver = Objects.requireNonNull(accessResolver, "accessResolver");
    }

    @Override
    public CommandDispatchResult invoke(CommandInvocation<S> invocation) {
        Objects.requireNonNull(invocation, "invocation");

        for (Command pathCommand : invocation.path()) {
            RequirementResult accessResult = this.accessResolver.evaluate(invocation.source(), pathCommand);

            if (accessResult.isDenied()) {
                return CommandDispatchResult.requirementFailed(pathCommand, invocation.signature(), accessResult.getText().orElse(CommandTexts.requirementFailed("You cannot use this command.")));
            }
        }

        CommandHandler<S> handler = this.registry.handler(invocation.command()).orElse(null);

        if (handler == null) {
            return CommandDispatchResult.noHandler(invocation.command(), invocation.signature());
        }

        DefaultCommandContext<S> context = new DefaultCommandContext<>(invocation);
        handler.execute(context);

        if (!context.isAborted()) {
            return CommandDispatchResult.success(invocation.command(), invocation.signature());
        }

        if (context.abortMessage().isEmpty()) {
            return CommandDispatchResult.aborted(invocation.command(), invocation.signature());
        }

        CommandText abortMessage = context.abortMessage().orElseThrow();
        return CommandDispatchResult.aborted(invocation.command(), invocation.signature(), abortMessage);
    }

    public CommandRegistry<S> registry() {
        return this.registry;
    }

    public CommandAccessResolver<S> accessResolver() {
        return this.accessResolver;
    }

}
