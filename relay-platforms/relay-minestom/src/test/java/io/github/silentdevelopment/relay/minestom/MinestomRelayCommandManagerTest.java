package io.github.silentdevelopment.relay.minestom;

import io.github.silentdevelopment.relay.argument.Argument;
import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.context.CommandContext;
import io.github.silentdevelopment.relay.core.argument.ArgumentTypes;
import io.github.silentdevelopment.relay.core.command.builder.CommandBuilder;
import io.github.silentdevelopment.relay.core.invocation.DefaultCommandInvoker;
import io.github.silentdevelopment.relay.core.registry.DefaultCommandRegistry;
import io.github.silentdevelopment.relay.core.requirement.DefaultCommandAccessResolver;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchResult;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchStatus;
import io.github.silentdevelopment.relay.invocation.CommandInvocation;
import io.github.silentdevelopment.relay.invocation.CommandInvoker;
import io.github.silentdevelopment.relay.minestom.argument.DefaultMinestomArgumentAdapterRegistry;
import net.minestom.server.command.CommandManager;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.CommandResult;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinestomRelayCommandManagerTest {

    @Test
    void nativeExecutionInvokesResolvedRelayCommandWithoutRawDispatch() {
        Argument<String> arena = Argument.required("arena", ArgumentTypes.STRING);
        Argument<Integer> duration = Argument.required("duration", ArgumentTypes.INTEGER);
        Command rotate = CommandBuilder.<CommandSender>literal("rotate").alias("r").signature(arena, duration).build();
        Command root = CommandBuilder.<CommandSender>literal("arena").alias("a").subcommand(rotate).build();
        DefaultCommandRegistry<CommandSender> registry = new DefaultCommandRegistry<>();
        DefaultCommandAccessResolver<CommandSender> accessResolver = new DefaultCommandAccessResolver<>();
        DefaultCommandInvoker<CommandSender> delegate = new DefaultCommandInvoker<>(registry, accessResolver);
        AtomicInteger invocationCount = new AtomicInteger();
        AtomicReference<CommandInvocation<CommandSender>> invocation = new AtomicReference<>();
        CommandInvoker<CommandSender> invoker = resolved -> {
            invocationCount.incrementAndGet();
            invocation.set(resolved);
            return delegate.invoke(resolved);
        };
        CommandManager nativeManager = new CommandManager();
        MinestomRelayCommandManager<CommandSender> relay = new MinestomRelayCommandManager<>(nativeManager, registry, invoker, accessResolver, sender -> sender, new DefaultMinestomArgumentAdapterRegistry(), MinestomCommandConfiguration.defaults(), (resolved, result) -> { });
        AtomicReference<CommandContext<CommandSender>> handled = new AtomicReference<>();
        relay.registerRoot(root);
        relay.bind(rotate, handled::set);

        CommandResult result = nativeManager.execute(nativeManager.getConsoleSender(), "a r colosseum 45");

        assertEquals(CommandResult.Type.SUCCESS, result.getType());
        assertEquals(1, invocationCount.get());
        assertSame(rotate, invocation.get().command());
        assertEquals("a", invocation.get().label());
        assertEquals("r colosseum 45", invocation.get().rawInput());
        assertEquals("colosseum", invocation.get().get(arena));
        assertEquals(45, invocation.get().get(duration));
        assertTrue(handled.get().source() instanceof net.minestom.server.command.ConsoleSender);
        assertEquals("colosseum", handled.get().get(arena));
        assertEquals(45, handled.get().get(duration));
        assertSame(relay.nativeCommand(root).orElseThrow(), nativeManager.getCommand("arena"));
        assertSame(relay.nativeCommand(root).orElseThrow(), nativeManager.getCommand("a"));
    }

    @Test
    void explicitRawDispatchStillUsesGenericRelayBackend() {
        Argument<Integer> value = Argument.required("value", ArgumentTypes.INTEGER);
        Command command = CommandBuilder.<String>literal("number").signature(value).build();
        CommandManager nativeManager = new CommandManager();
        DefaultCommandRegistry<String> registry = new DefaultCommandRegistry<>();
        DefaultCommandAccessResolver<String> accessResolver = new DefaultCommandAccessResolver<>();
        DefaultCommandInvoker<String> invoker = new DefaultCommandInvoker<>(registry, accessResolver);
        MinestomRelayCommandManager<String> relay = new MinestomRelayCommandManager<>(nativeManager, registry, invoker, accessResolver, sender -> "console", new DefaultMinestomArgumentAdapterRegistry(), MinestomCommandConfiguration.defaults(), (resolved, result) -> { });
        AtomicReference<Integer> captured = new AtomicReference<>();
        relay.registerRoot(command);
        relay.bind(command, context -> captured.set(context.get(value)));

        CommandDispatchResult result = relay.dispatch("raw-source", "number", "12");

        assertTrue(result.isSuccess());
        assertEquals(12, captured.get());
    }

    @Test
    void defaultPolicyRoutesOptionsBeforePositionalArgumentsToInvalidUsage() {
        Argument<String> target = Argument.required("target", ArgumentTypes.STRING);
        Command command = CommandBuilder.<CommandSender>literal("deploy").signature(target).flag(new io.github.silentdevelopment.relay.core.command.option.DefaultCommandFlag("silent", "", java.util.List.of())).build();
        CommandManager nativeManager = new CommandManager();
        DefaultCommandRegistry<CommandSender> registry = new DefaultCommandRegistry<>();
        DefaultCommandAccessResolver<CommandSender> accessResolver = new DefaultCommandAccessResolver<>();
        DefaultCommandInvoker<CommandSender> invoker = new DefaultCommandInvoker<>(registry, accessResolver);
        AtomicBoolean handled = new AtomicBoolean(false);
        AtomicReference<CommandDispatchStatus> renderedStatus = new AtomicReference<>();
        MinestomRelayCommandManager<CommandSender> relay = new MinestomRelayCommandManager<>(nativeManager, registry, invoker, accessResolver, sender -> sender, new DefaultMinestomArgumentAdapterRegistry(), MinestomCommandConfiguration.defaults(), (resolved, result) -> renderedStatus.set(result.getStatus()));
        relay.registerRoot(command);
        relay.bind(command, context -> handled.set(true));

        CommandResult result = nativeManager.execute(nativeManager.getConsoleSender(), "deploy --silent lobby");

        assertEquals(CommandResult.Type.SUCCESS, result.getType());
        assertFalse(handled.get());
        assertEquals(CommandDispatchStatus.INVALID_USAGE, renderedStatus.get());
    }

}
