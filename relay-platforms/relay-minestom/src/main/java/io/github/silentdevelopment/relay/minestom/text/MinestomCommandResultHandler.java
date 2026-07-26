package io.github.silentdevelopment.relay.minestom.text;

import io.github.silentdevelopment.relay.dispatch.CommandDispatchResult;
import io.github.silentdevelopment.relay.invocation.CommandInvocation;

@FunctionalInterface
public interface MinestomCommandResultHandler<S> {

    void handle(CommandInvocation<S> invocation, CommandDispatchResult result);

}
