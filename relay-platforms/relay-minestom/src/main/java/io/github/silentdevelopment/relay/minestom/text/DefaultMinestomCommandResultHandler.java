package io.github.silentdevelopment.relay.minestom.text;

import io.github.silentdevelopment.relay.dispatch.CommandDispatchResult;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchStatus;
import io.github.silentdevelopment.relay.invocation.CommandInvocation;
import io.github.silentdevelopment.relay.text.CommandResponseRenderer;
import io.github.silentdevelopment.relay.text.CommandTexts;
import net.kyori.adventure.text.Component;
import net.minestom.server.command.CommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

public final class DefaultMinestomCommandResultHandler<S> implements MinestomCommandResultHandler<S> {

    private final Function<S, CommandSender> senderResolver;
    private final CommandResponseRenderer<S, Component> renderer;

    public DefaultMinestomCommandResultHandler(Function<S, CommandSender> senderResolver, CommandResponseRenderer<S, Component> renderer) {
        this.senderResolver = Objects.requireNonNull(senderResolver, "senderResolver");
        this.renderer = Objects.requireNonNull(renderer, "renderer");
    }

    @Override
    public void handle(CommandInvocation<S> invocation, CommandDispatchResult result) {
        Objects.requireNonNull(invocation, "invocation");
        Objects.requireNonNull(result, "result");

        if (result.getStatus() == CommandDispatchStatus.SUCCESS) {
            return;
        }

        if (result.getStatus() == CommandDispatchStatus.ABORTED && result.getMessage().isEmpty()) {
            return;
        }

        Component component = render(invocation, result);
        this.senderResolver.apply(invocation.source()).sendMessage(component);
    }

    private Component render(CommandInvocation<S> invocation, CommandDispatchResult result) {
        return switch (result.getStatus()) {
            case UNKNOWN_COMMAND -> this.renderer.renderUnknownCommand(invocation.source());
            case NO_HANDLER -> this.renderer.renderNoHandler(invocation.source());
            case REQUIREMENT_FAILED -> this.renderer.renderRequirementFailure(invocation.source(), result.getMessage().orElseGet(() -> CommandTexts.requirementFailed("You cannot use this command.")));
            case ABORTED -> this.renderer.renderAbort(invocation.source(), result.getMessage().orElseGet(() -> CommandTexts.aborted("Command aborted.")));
            case INVALID_USAGE -> this.renderer.renderInvalidUsage(invocation.source(), result.getMessage().orElseGet(() -> CommandTexts.invalidUsage("Invalid usage.")), usages(invocation));
            case SUCCESS -> throw new IllegalStateException("Successful results are not rendered.");
        };
    }

    private List<String> usages(CommandInvocation<S> invocation) {
        String path = "/" + String.join(" ", invocation.path().stream().map(command -> command.name()).toList());
        List<String> usages = new ArrayList<>();

        for (var signature : invocation.command().signatures()) {
            usages.add(signature.arguments().isEmpty() ? path : path + " " + signature.usage());
        }

        return List.copyOf(usages);
    }

}
