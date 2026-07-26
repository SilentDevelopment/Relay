package io.github.silentdevelopment.relay.invocation;

import io.github.silentdevelopment.relay.dispatch.CommandDispatchResult;

public interface CommandInvoker<S> {

    CommandDispatchResult invoke(CommandInvocation<S> invocation);

}
