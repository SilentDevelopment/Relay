package io.github.silentdevelopment.relay.core.invocation;

import io.github.silentdevelopment.relay.argument.Argument;
import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.Signature;
import io.github.silentdevelopment.relay.command.context.CommandContext;
import io.github.silentdevelopment.relay.command.option.CommandFlag;
import io.github.silentdevelopment.relay.command.option.ValueCommandOption;
import io.github.silentdevelopment.relay.core.argument.ArgumentTypes;
import io.github.silentdevelopment.relay.core.command.builder.CommandBuilder;
import io.github.silentdevelopment.relay.core.command.option.DefaultCommandFlag;
import io.github.silentdevelopment.relay.core.command.option.DefaultCommandOption;
import io.github.silentdevelopment.relay.core.registry.DefaultCommandRegistry;
import io.github.silentdevelopment.relay.core.requirement.DefaultCommandAccessResolver;
import io.github.silentdevelopment.relay.core.requirement.PredicateCommandRequirement;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchResult;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchStatus;
import io.github.silentdevelopment.relay.invocation.CommandInvocation;
import io.github.silentdevelopment.relay.text.CommandText;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultCommandInvokerTest {

    @Test
    void invokesAlreadyResolvedCommandWithTypedContext() {
        Argument<Integer> amount = Argument.required("amount", ArgumentTypes.INTEGER);
        Argument<String> reason = Argument.required("reason", ArgumentTypes.STRING);
        CommandFlag silent = new DefaultCommandFlag("silent", "Suppress output.", List.of("s"));
        ValueCommandOption<String> reasonOption = new DefaultCommandOption<>("reason", "Reason.", List.of("r"), reason);
        Signature signature = Signature.of(amount);
        Command command = CommandBuilder.<String>literal("give").signature(signature).flag(silent).option(reasonOption).build();
        DefaultCommandRegistry<String> registry = new DefaultCommandRegistry<>();
        AtomicReference<CommandContext<String>> captured = new AtomicReference<>();
        registry.registerRoot(command);
        registry.bind(command, captured::set);
        DefaultCommandInvoker<String> invoker = new DefaultCommandInvoker<>(registry, new DefaultCommandAccessResolver<>());
        CommandInvocation<String> invocation = new CommandInvocation<>("console", "g", "42 --silent --reason testing", List.of(command), command, signature, Map.of(amount, 42), Set.of(silent, reasonOption), Map.of(reasonOption, "testing"));

        CommandDispatchResult result = invoker.invoke(invocation);

        assertEquals(CommandDispatchStatus.SUCCESS, result.getStatus());
        CommandContext<String> context = captured.get();
        assertEquals("console", context.source());
        assertEquals("g", context.label());
        assertEquals("42 --silent --reason testing", context.rawInput());
        assertSame(command, context.command());
        assertSame(signature, context.signature());
        assertEquals(42, context.get(amount));
        assertTrue(context.hasFlag(silent));
        assertTrue(context.hasOption(reasonOption));
        assertEquals("testing", context.getOptionValue(reasonOption));
    }

    @Test
    void returnsNoHandlerForResolvedCommandWithoutBinding() {
        Command command = CommandBuilder.<String>literal("ping").noArgs().build();
        Signature signature = command.signatures().getFirst();
        DefaultCommandRegistry<String> registry = new DefaultCommandRegistry<>();
        registry.registerRoot(command);
        DefaultCommandInvoker<String> invoker = new DefaultCommandInvoker<>(registry);

        CommandDispatchResult result = invoker.invoke(invocation("source", List.of(command), command, signature));

        assertEquals(CommandDispatchStatus.NO_HANDLER, result.getStatus());
        assertSame(command, result.getCommand().orElseThrow());
    }

    @Test
    void rootRequirementDenialStopsResolvedChildInvocation() {
        Command child = CommandBuilder.<String>literal("child").noArgs().build();
        Command root = CommandBuilder.<String>literal("root").requirement(new PredicateCommandRequirement<>(source -> false, CommandText.of("root-denied"))).subcommand(child).build();
        DefaultCommandRegistry<String> registry = new DefaultCommandRegistry<>();
        registry.registerRoot(root);
        registry.bind(child, context -> {
            throw new AssertionError("Handler must not execute.");
        });
        DefaultCommandInvoker<String> invoker = new DefaultCommandInvoker<>(registry);

        CommandDispatchResult result = invoker.invoke(invocation("source", List.of(root, child), child, child.signatures().getFirst()));

        assertEquals(CommandDispatchStatus.REQUIREMENT_FAILED, result.getStatus());
        assertSame(root, result.getCommand().orElseThrow());
        assertEquals("root-denied", result.getMessage().orElseThrow().fallback());
    }

    @Test
    void childRequirementDenialIsAuthoritative() {
        Command child = CommandBuilder.<String>literal("child").noArgs().requirement(new PredicateCommandRequirement<>(source -> false, CommandText.of("child-denied"))).build();
        Command root = CommandBuilder.<String>literal("root").subcommand(child).build();
        DefaultCommandRegistry<String> registry = new DefaultCommandRegistry<>();
        registry.registerRoot(root);
        registry.bind(child, context -> {
            throw new AssertionError("Handler must not execute.");
        });
        DefaultCommandInvoker<String> invoker = new DefaultCommandInvoker<>(registry);

        CommandDispatchResult result = invoker.invoke(invocation("source", List.of(root, child), child, child.signatures().getFirst()));

        assertEquals(CommandDispatchStatus.REQUIREMENT_FAILED, result.getStatus());
        assertSame(child, result.getCommand().orElseThrow());
        assertEquals("child-denied", result.getMessage().orElseThrow().fallback());
    }

    @Test
    void returnsAbortedWithoutMessage() {
        Command command = CommandBuilder.<String>literal("stop").noArgs().build();
        DefaultCommandRegistry<String> registry = new DefaultCommandRegistry<>();
        registry.registerRoot(command);
        registry.bind(command, CommandContext::abort);
        DefaultCommandInvoker<String> invoker = new DefaultCommandInvoker<>(registry);

        CommandDispatchResult result = invoker.invoke(invocation("source", List.of(command), command, command.signatures().getFirst()));

        assertEquals(CommandDispatchStatus.ABORTED, result.getStatus());
        assertFalse(result.getMessage().isPresent());
    }

    @Test
    void returnsAbortedWithMessage() {
        Command command = CommandBuilder.<String>literal("stop").noArgs().build();
        DefaultCommandRegistry<String> registry = new DefaultCommandRegistry<>();
        registry.registerRoot(command);
        registry.bind(command, context -> context.abort(CommandText.of("cancelled")));
        DefaultCommandInvoker<String> invoker = new DefaultCommandInvoker<>(registry);

        CommandDispatchResult result = invoker.invoke(invocation("source", List.of(command), command, command.signatures().getFirst()));

        assertEquals(CommandDispatchStatus.ABORTED, result.getStatus());
        assertEquals("cancelled", result.getMessage().orElseThrow().fallback());
    }

    private CommandInvocation<String> invocation(String source, List<Command> path, Command command, Signature signature) {
        return new CommandInvocation<>(source, path.getFirst().name(), String.join(" ", path.stream().skip(1).map(Command::name).toList()), path, command, signature, Map.of(), Set.of(), Map.of());
    }

}
