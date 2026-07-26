package io.github.silentdevelopment.relay.minestom.compile;

import io.github.silentdevelopment.relay.argument.Argument;
import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.Signature;
import io.github.silentdevelopment.relay.core.argument.ArgumentTypes;
import io.github.silentdevelopment.relay.core.argument.DefaultArgumentType;
import io.github.silentdevelopment.relay.core.argument.parser.StringParser;
import io.github.silentdevelopment.relay.core.command.builder.CommandBuilder;
import io.github.silentdevelopment.relay.core.command.option.DefaultCommandFlag;
import io.github.silentdevelopment.relay.core.command.option.DefaultCommandOption;
import io.github.silentdevelopment.relay.core.dispatch.DefaultCommandDispatcher;
import io.github.silentdevelopment.relay.core.invocation.DefaultCommandInvoker;
import io.github.silentdevelopment.relay.core.registry.DefaultCommandRegistry;
import io.github.silentdevelopment.relay.core.requirement.DefaultCommandAccessResolver;
import io.github.silentdevelopment.relay.core.requirement.PredicateCommandRequirement;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchResult;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchStatus;
import io.github.silentdevelopment.relay.invocation.CommandInvocation;
import io.github.silentdevelopment.relay.invocation.CommandInvoker;
import io.github.silentdevelopment.relay.minestom.MinestomCommandConfiguration;
import io.github.silentdevelopment.relay.minestom.MinestomOptionCompilationPolicy;
import io.github.silentdevelopment.relay.minestom.argument.DefaultMinestomArgumentAdapterRegistry;
import io.github.silentdevelopment.relay.minestom.option.MinestomResolvedOptions;
import io.github.silentdevelopment.relay.minestom.option.RelayOptionsArgument;
import io.github.silentdevelopment.relay.requirement.CommandAccessResolver;
import io.github.silentdevelopment.relay.suggestion.ResolvedSuggestionContext;
import io.github.silentdevelopment.relay.suggestion.ResolvedSuggestionProvider;
import io.github.silentdevelopment.relay.text.CommandText;
import net.minestom.server.command.CommandManager;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.CommandContext;
import net.minestom.server.command.builder.CommandSyntax;
import net.minestom.server.command.builder.suggestion.Suggestion;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinestomCommandCompilerTest {

    @Test
    void compilesAliasesSubcommandsAndInvokesResolvedTypedValuesDirectly() throws Exception {
        Argument<String> arena = Argument.required("arena", ArgumentTypes.STRING);
        Argument<Integer> duration = Argument.required("duration", ArgumentTypes.INTEGER);
        Command rotate = CommandBuilder.<CommandSender>literal("rotate").alias("r").signature(arena, duration).build();
        Command root = CommandBuilder.<CommandSender>literal("arena").alias("a").subcommand(rotate).build();
        AtomicReference<CommandInvocation<CommandSender>> captured = new AtomicReference<>();
        MinestomCommandCompiler<CommandSender> compiler = compiler(invocation -> {
            captured.set(invocation);
            return CommandDispatchResult.success(invocation.command(), invocation.signature());
        }, new DefaultCommandAccessResolver<>(), (invocation, result) -> { });

        net.minestom.server.command.builder.Command nativeRoot = compiler.compile(root);
        net.minestom.server.command.builder.Command nativeRotate = nativeRoot.getSubcommands().getFirst();
        CommandSyntax syntax = nativeRotate.getSyntaxes().iterator().next();
        CommandManager manager = new CommandManager();
        CommandSender sender = manager.getConsoleSender();
        CommandContext context = new CommandContext("a r colosseum 45");
        var nativeArguments = syntax.getArguments();
        context.setArg(nativeArguments[0].getId(), nativeArguments[0].parse(sender, "colosseum"), "colosseum");
        context.setArg(nativeArguments[1].getId(), nativeArguments[1].parse(sender, "45"), "45");

        syntax.getExecutor().apply(sender, context);

        assertEquals("arena", nativeRoot.getName());
        assertEquals(List.of("a"), List.of(nativeRoot.getAliases()));
        assertEquals("rotate", nativeRotate.getName());
        assertEquals(List.of("r"), List.of(nativeRotate.getAliases()));
        CommandInvocation<CommandSender> invocation = captured.get();
        assertEquals(List.of(root, rotate), invocation.path());
        assertSame(rotate, invocation.command());
        assertEquals("a", invocation.label());
        assertEquals("r colosseum 45", invocation.rawInput());
        assertEquals("colosseum", invocation.get(arena));
        assertEquals(45, invocation.get(duration));
    }

    @Test
    void expandsOptionalArgumentsAndRepresentsGreedyArgumentsNatively() {
        Argument<String> target = Argument.required("target", ArgumentTypes.STRING);
        Argument<Integer> amount = Argument.optional("amount", ArgumentTypes.INTEGER);
        Command optional = CommandBuilder.<CommandSender>literal("give").signature(target, amount).build();
        Command greedy = CommandBuilder.<CommandSender>literal("say").signature(Argument.greedyRequired("message", ArgumentTypes.GREEDY_STRING)).build();
        MinestomCommandCompiler<CommandSender> compiler = compiler(invocation -> CommandDispatchResult.success(invocation.command(), invocation.signature()), new DefaultCommandAccessResolver<>(), (invocation, result) -> { });

        net.minestom.server.command.builder.Command nativeOptional = compiler.compile(optional);
        net.minestom.server.command.builder.Command nativeGreedy = compiler.compile(greedy);

        assertEquals(2, nativeOptional.getSyntaxes().size());
        assertTrue(nativeOptional.getSyntaxes().stream().anyMatch(syntax -> syntax.getArguments().length == 1));
        assertTrue(nativeOptional.getSyntaxes().stream().anyMatch(syntax -> syntax.getArguments().length == 2));
        assertEquals(1, nativeGreedy.getSyntaxes().size());
        assertTrue(nativeGreedy.getSyntaxes().iterator().next().getArguments()[0].useRemaining());
    }

    @Test
    void compilesDistinguishableOverloadedSignatures() throws Exception {
        Argument<Integer> numericId = Argument.required("numeric-id", ArgumentTypes.INTEGER);
        Argument<java.util.UUID> uniqueId = Argument.required("unique-id", ArgumentTypes.UUID);
        Command command = CommandBuilder.<CommandSender>literal("inspect").signature(numericId).signature(uniqueId).build();
        AtomicReference<CommandInvocation<CommandSender>> captured = new AtomicReference<>();
        MinestomCommandCompiler<CommandSender> compiler = compiler(invocation -> {
            captured.set(invocation);
            return CommandDispatchResult.success(invocation.command(), invocation.signature());
        }, new DefaultCommandAccessResolver<>(), (invocation, result) -> { });
        net.minestom.server.command.builder.Command nativeCommand = compiler.compile(command);
        CommandSender sender = new CommandManager().getConsoleSender();
        CommandSyntax integerSyntax = nativeCommand.getSyntaxes().stream().filter(candidate -> candidate.getArguments()[0].parser() == net.minestom.server.command.ArgumentParserType.INTEGER).findFirst().orElseThrow();
        CommandContext integerContext = new CommandContext("inspect 12");
        var integerArgument = integerSyntax.getArguments()[0];
        integerContext.setArg(integerArgument.getId(), integerArgument.parse(sender, "12"), "12");

        integerSyntax.getExecutor().apply(sender, integerContext);

        assertEquals(12, captured.get().get(numericId));
        assertSame(command.signatures().getFirst(), captured.get().signature());

        java.util.UUID value = java.util.UUID.randomUUID();
        CommandSyntax uuidSyntax = nativeCommand.getSyntaxes().stream().filter(candidate -> candidate.getArguments()[0].parser() == net.minestom.server.command.ArgumentParserType.UUID).findFirst().orElseThrow();
        CommandContext uuidContext = new CommandContext("inspect " + value);
        var uuidArgument = uuidSyntax.getArguments()[0];
        uuidContext.setArg(uuidArgument.getId(), uuidArgument.parse(sender, value.toString()), value.toString());

        uuidSyntax.getExecutor().apply(sender, uuidContext);

        assertEquals(value, captured.get().get(uniqueId));
        assertSame(command.signatures().get(1), captured.get().signature());
    }

    @Test
    void emptySignatureExecutesThroughDefaultExecutorOnlyForExactPath() {
        Command command = CommandBuilder.<CommandSender>literal("ping").noArgs().build();
        AtomicReference<CommandInvocation<CommandSender>> captured = new AtomicReference<>();
        List<CommandDispatchStatus> statuses = new ArrayList<>();
        MinestomCommandCompiler<CommandSender> compiler = compiler(invocation -> {
            captured.set(invocation);
            return CommandDispatchResult.success(invocation.command(), invocation.signature());
        }, new DefaultCommandAccessResolver<>(), (invocation, result) -> statuses.add(result.getStatus()));
        net.minestom.server.command.builder.Command nativeCommand = compiler.compile(command);
        CommandSender sender = new CommandManager().getConsoleSender();

        nativeCommand.getDefaultExecutor().apply(sender, new CommandContext("ping"));
        nativeCommand.getDefaultExecutor().apply(sender, new CommandContext("ping extra"));

        assertEquals(0, nativeCommand.getSyntaxes().size());
        assertSame(command, captured.get().command());
        assertEquals(List.of(CommandDispatchStatus.SUCCESS, CommandDispatchStatus.INVALID_USAGE), statuses);
    }

    @Test
    void nativeConditionAndInvokerBothEvaluateRequirements() {
        AtomicBoolean allowed = new AtomicBoolean(true);
        Command command = CommandBuilder.<CommandSender>literal("secure").noArgs().requirement(new PredicateCommandRequirement<>(source -> allowed.get(), CommandText.of("denied"))).build();
        DefaultCommandRegistry<CommandSender> registry = new DefaultCommandRegistry<>();
        registry.registerRoot(command);
        AtomicBoolean handled = new AtomicBoolean(false);
        registry.bind(command, context -> handled.set(true));
        DefaultCommandAccessResolver<CommandSender> accessResolver = new DefaultCommandAccessResolver<>();
        DefaultCommandInvoker<CommandSender> invoker = new DefaultCommandInvoker<>(registry, accessResolver);
        List<CommandDispatchStatus> statuses = new ArrayList<>();
        MinestomCommandCompiler<CommandSender> compiler = compiler(invoker, accessResolver, (invocation, result) -> statuses.add(result.getStatus()));
        net.minestom.server.command.builder.Command nativeCommand = compiler.compile(command);
        CommandSender sender = new CommandManager().getConsoleSender();

        assertTrue(nativeCommand.getCondition().canUse(sender, null));
        allowed.set(false);
        nativeCommand.getDefaultExecutor().apply(sender, new CommandContext("secure"));

        assertFalse(handled.get());
        assertEquals(List.of(CommandDispatchStatus.REQUIREMENT_FAILED), statuses);
    }

    @Test
    void resolvedSuggestionsReceiveAlreadyParsedValues() {
        Argument<String> world = Argument.required("world", ArgumentTypes.STRING);
        Argument<String> arena = Argument.required("arena", ArgumentTypes.STRING);
        AtomicReference<String> preceding = new AtomicReference<>();
        ResolvedSuggestionProvider<CommandSender> provider = context -> {
            preceding.set(context.get(world));
            return List.of("alpha", "alpine", "beta");
        };
        Command command = CommandBuilder.<CommandSender>literal("join").signature(world, arena).suggest(arena, provider).build();
        MinestomCommandCompiler<CommandSender> compiler = compiler(invocation -> CommandDispatchResult.success(invocation.command(), invocation.signature()), new DefaultCommandAccessResolver<>(), (invocation, result) -> { });
        CommandSyntax syntax = compiler.compile(command).getSyntaxes().iterator().next();
        var nativeArguments = syntax.getArguments();
        CommandSender sender = new CommandManager().getConsoleSender();
        CommandContext context = new CommandContext("join earth al");
        context.setArg(nativeArguments[0].getId(), "earth", "earth");
        context.setArg(nativeArguments[1].getId(), "al", "al");
        Suggestion suggestion = new Suggestion("join earth al", 11, 2);

        nativeArguments[1].getSuggestionCallback().apply(sender, context, suggestion);

        assertEquals("earth", preceding.get());
        assertEquals(List.of("alpha", "alpine"), suggestion.getEntries().stream().map(entry -> entry.getEntry()).toList());
    }

    @Test
    void rejectsAmbiguousAndUnsupportedRelayGrammarWithDiagnostics() {
        Argument<String> player = Argument.required("player", ArgumentTypes.STRING);
        Argument<java.time.Duration> arena = Argument.required("arena", ArgumentTypes.DURATION);
        Command ambiguous = CommandBuilder.<CommandSender>literal("inspect").signature(player).signature(arena).build();
        Argument<String> unsupportedArgument = Argument.required("custom", new DefaultArgumentType<>("custom", String.class, new StringParser()));
        Command numericOverlap = CommandBuilder.<CommandSender>literal("number").signature(Argument.required("integer", ArgumentTypes.INTEGER)).signature(Argument.required("long", ArgumentTypes.LONG)).build();
        Command unsupported = CommandBuilder.<CommandSender>literal("custom").signature(unsupportedArgument).build();
        MinestomCommandCompiler<CommandSender> compiler = compiler(invocation -> CommandDispatchResult.success(invocation.command(), invocation.signature()), new DefaultCommandAccessResolver<>(), (invocation, result) -> { });

        MinestomCommandCompilationException ambiguousFailure = assertThrows(MinestomCommandCompilationException.class, () -> compiler.compile(ambiguous));
        MinestomCommandCompilationException numericFailure = assertThrows(MinestomCommandCompilationException.class, () -> compiler.compile(numericOverlap));
        MinestomCommandCompilationException unsupportedFailure = assertThrows(MinestomCommandCompilationException.class, () -> compiler.compile(unsupported));

        assertTrue(ambiguousFailure.getMessage().contains("Ambiguous native signatures"));
        assertTrue(ambiguousFailure.getMessage().contains("argument position 1"));
        assertTrue(numericFailure.getMessage().contains("Ambiguous native signatures"));
        assertTrue(unsupportedFailure.getMessage().contains("No Minestom argument adapter"));
        assertTrue(unsupportedFailure.getMessage().contains("custom"));
    }

    @Test
    void rejectsInvalidNativeCommandAndOptionLiterals() {
        Command uppercase = CommandBuilder.<CommandSender>literal("Inspect").noArgs().build();
        Command slash = CommandBuilder.<CommandSender>literal("/inspect").noArgs().build();
        Command spacedOption = CommandBuilder.<CommandSender>literal("inspect").noArgs().flag(new DefaultCommandFlag("bad option", "", List.of())).build();
        MinestomCommandCompiler<CommandSender> compiler = compiler(invocation -> CommandDispatchResult.success(invocation.command(), invocation.signature()), new DefaultCommandAccessResolver<>(), (invocation, result) -> { });

        MinestomCommandCompilationException uppercaseFailure = assertThrows(MinestomCommandCompilationException.class, () -> compiler.compile(uppercase));
        MinestomCommandCompilationException slashFailure = assertThrows(MinestomCommandCompilationException.class, () -> compiler.compile(slash));
        MinestomCommandCompilationException optionFailure = assertThrows(MinestomCommandCompilationException.class, () -> compiler.compile(spacedOption));

        assertTrue(uppercaseFailure.getMessage().contains("must be lowercase"));
        assertTrue(slashFailure.getMessage().contains("must not include the command slash"));
        assertTrue(optionFailure.getMessage().contains("contain no whitespace"));
    }


    @Test
    void rawAndNativeBackendsProduceEquivalentResolvedInvocation() throws Exception {
        Argument<Integer> amount = Argument.required("amount", ArgumentTypes.INTEGER);
        Argument<String> noteValue = Argument.required("note", ArgumentTypes.STRING);
        var silent = new DefaultCommandFlag("silent", "", List.of("s"));
        var note = new DefaultCommandOption<>("note", "", List.of("n"), noteValue);
        Command pay = CommandBuilder.<CommandSender>literal("pay").signature(amount).flag(silent).option(note).build();
        Command root = CommandBuilder.<CommandSender>literal("economy").subcommand(pay).build();
        AtomicReference<io.github.silentdevelopment.relay.command.context.CommandContext<CommandSender>> rawContext = new AtomicReference<>();
        DefaultCommandDispatcher<CommandSender> dispatcher = new DefaultCommandDispatcher<>();
        dispatcher.registerRoot(root);
        dispatcher.bind(pay, rawContext::set);
        CommandSender sender = new CommandManager().getConsoleSender();
        dispatcher.dispatch(sender, "economy", "pay 5 --silent --note test");

        AtomicReference<CommandInvocation<CommandSender>> nativeInvocation = new AtomicReference<>();
        MinestomCommandCompiler<CommandSender> compiler = compiler(invocation -> {
            nativeInvocation.set(invocation);
            return CommandDispatchResult.success(invocation.command(), invocation.signature());
        }, new DefaultCommandAccessResolver<>(), (invocation, result) -> { });
        net.minestom.server.command.builder.Command nativePay = compiler.compile(root).getSubcommands().getFirst();
        CommandSyntax nativeSyntax = nativePay.getSyntaxes().stream().filter(syntax -> syntax.getArguments().length == 2).findFirst().orElseThrow();
        var nativeArguments = nativeSyntax.getArguments();
        CommandContext context = new CommandContext("economy pay 5 --silent --note test");
        context.setArg(nativeArguments[0].getId(), nativeArguments[0].parse(sender, "5"), "5");
        context.setArg(nativeArguments[1].getId(), nativeArguments[1].parse(sender, "--silent --note test"), "--silent --note test");
        nativeSyntax.getExecutor().apply(sender, context);

        assertSame(rawContext.get().command(), nativeInvocation.get().command());
        assertSame(rawContext.get().signature(), nativeInvocation.get().signature());
        assertEquals(rawContext.get().get(amount), nativeInvocation.get().get(amount));
        assertEquals(rawContext.get().hasFlag(silent), nativeInvocation.get().hasOption(silent));
        assertEquals(rawContext.get().getOptionValue(note), nativeInvocation.get().getOptionValue(note));
    }

    @Test
    void completesOptionNamesAndResolvedOptionValues() {
        Argument<String> world = Argument.required("world", ArgumentTypes.STRING);
        Argument<String> modeValue = Argument.required("mode", ArgumentTypes.STRING);
        var silent = new DefaultCommandFlag("silent", "", List.of("s"));
        var mode = new DefaultCommandOption<>("mode", "", List.of("m"), modeValue);
        AtomicReference<ResolvedSuggestionContext<CommandSender>> resolved = new AtomicReference<>();
        ResolvedSuggestionProvider<CommandSender> provider = context -> {
            resolved.set(context);
            return List.of("alpha", "alpine", "beta");
        };
        Command command = CommandBuilder.<CommandSender>literal("configure").signature(world).flag(silent).option(mode).suggest(modeValue, provider).build();
        CommandSyntax syntax = compiler(invocation -> CommandDispatchResult.success(invocation.command(), invocation.signature()), new DefaultCommandAccessResolver<>(), (invocation, result) -> { }).compile(command).getSyntaxes().stream().filter(candidate -> candidate.getArguments()[candidate.getArguments().length - 1] instanceof RelayOptionsArgument).findFirst().orElseThrow();
        var nativeArguments = syntax.getArguments();
        var nativeWorld = nativeArguments[0];
        RelayOptionsArgument options = (RelayOptionsArgument) nativeArguments[1];
        CommandSender sender = new CommandManager().getConsoleSender();
        CommandContext optionContext = new CommandContext("configure earth --s");
        optionContext.setArg(nativeWorld.getId(), "earth", "earth");
        optionContext.setArg(options.getId(), MinestomResolvedOptions.empty(), "--s");
        Suggestion optionSuggestion = new Suggestion("configure earth --s", 16, 3);

        options.getSuggestionCallback().apply(sender, optionContext, optionSuggestion);

        assertEquals(List.of("--silent"), optionSuggestion.getEntries().stream().map(entry -> entry.getEntry()).toList());

        CommandContext valueContext = new CommandContext("configure earth --mode al");
        valueContext.setArg(nativeWorld.getId(), "earth", "earth");
        valueContext.setArg(options.getId(), MinestomResolvedOptions.empty(), "--mode al");
        Suggestion valueSuggestion = new Suggestion("configure earth --mode al", 23, 2);

        options.getSuggestionCallback().apply(sender, valueContext, valueSuggestion);

        assertEquals(List.of("alpha", "alpine"), valueSuggestion.getEntries().stream().map(entry -> entry.getEntry()).toList());
        assertEquals("earth", resolved.get().get(world));
        assertTrue(resolved.get().hasOption(mode));
        assertFalse(resolved.get().hasOption(silent));

        CommandContext terminatedContext = new CommandContext("configure earth -- ");
        terminatedContext.setArg(nativeWorld.getId(), "earth", "earth");
        terminatedContext.setArg(options.getId(), MinestomResolvedOptions.empty(), "-- ");
        Suggestion terminatedSuggestion = new Suggestion("configure earth -- ", 19, 0);

        options.getSuggestionCallback().apply(sender, terminatedContext, terminatedSuggestion);

        assertTrue(terminatedSuggestion.getEntries().isEmpty());
    }

    @Test
    void enforcesOptionCompilationPoliciesAndPermutationBounds() {
        Argument<String> target = Argument.required("target", ArgumentTypes.STRING);
        var silent = new DefaultCommandFlag("silent", "", List.of("s"));
        Command command = CommandBuilder.<CommandSender>literal("deploy").signature(target).flag(silent).build();
        Command greedy = CommandBuilder.<CommandSender>literal("say").signature(Argument.greedyRequired("message", ArgumentTypes.GREEDY_STRING)).flag(silent).build();
        MinestomCommandCompiler<CommandSender> rejectCompiler = compiler(new MinestomCommandConfiguration(MinestomOptionCompilationPolicy.REJECT_OPTIONS));
        MinestomCommandCompiler<CommandSender> trailingCompiler = compiler(MinestomCommandConfiguration.defaults());
        MinestomCommandCompiler<CommandSender> permutationCompiler = compiler(new MinestomCommandConfiguration(MinestomOptionCompilationPolicy.GENERATE_SAFE_PERMUTATIONS, 16));
        MinestomCommandCompiler<CommandSender> boundedCompiler = compiler(new MinestomCommandConfiguration(MinestomOptionCompilationPolicy.GENERATE_SAFE_PERMUTATIONS, 1));

        MinestomCommandCompilationException rejected = assertThrows(MinestomCommandCompilationException.class, () -> rejectCompiler.compile(command));
        MinestomCommandCompilationException greedyFailure = assertThrows(MinestomCommandCompilationException.class, () -> trailingCompiler.compile(greedy));
        net.minestom.server.command.builder.Command nativeCommand = permutationCompiler.compile(command);
        MinestomCommandCompilationException boundFailure = assertThrows(MinestomCommandCompilationException.class, () -> boundedCompiler.compile(command));

        assertTrue(rejected.getMessage().contains("REJECT_OPTIONS"));
        assertTrue(greedyFailure.getMessage().contains("Trailing options cannot follow greedy positional argument"));
        assertTrue(boundFailure.getMessage().contains("exceeding the configured limit"));
        assertTrue(nativeCommand.getSyntaxes().stream().anyMatch(candidate -> candidate.getArguments().length == 2 && candidate.getArguments()[0] instanceof net.minestom.server.command.builder.arguments.ArgumentLiteral));
        assertTrue(nativeCommand.getSyntaxes().stream().anyMatch(candidate -> candidate.getArguments().length == 2 && candidate.getArguments()[1] instanceof net.minestom.server.command.builder.arguments.ArgumentLiteral));
    }

    @Test
    void generatedPermutationInvokesStaticFlagAndTypedOptionValue() throws Exception {
        Argument<String> target = Argument.required("target", ArgumentTypes.STRING);
        Argument<Integer> amountValue = Argument.required("amount", ArgumentTypes.INTEGER);
        var silent = new DefaultCommandFlag("silent", "", List.of());
        var amount = new DefaultCommandOption<>("amount", "", List.of(), amountValue);
        Command command = CommandBuilder.<CommandSender>literal("deploy").signature(target).flag(silent).option(amount).build();
        AtomicReference<CommandInvocation<CommandSender>> captured = new AtomicReference<>();
        MinestomCommandCompiler<CommandSender> compiler = compiler(invocation -> {
            captured.set(invocation);
            return CommandDispatchResult.success(invocation.command(), invocation.signature());
        }, new DefaultCommandAccessResolver<>(), new MinestomCommandConfiguration(MinestomOptionCompilationPolicy.GENERATE_SAFE_PERMUTATIONS, 64), (invocation, result) -> { });
        CommandSyntax syntax = compiler.compile(command).getSyntaxes().stream().filter(candidate -> candidate.getArguments().length == 4 && candidate.getArguments()[0] instanceof net.minestom.server.command.builder.arguments.ArgumentLiteral && candidate.getArguments()[2] instanceof net.minestom.server.command.builder.arguments.ArgumentLiteral).findFirst().orElseThrow();
        var nativeArguments = syntax.getArguments();
        CommandSender sender = new CommandManager().getConsoleSender();
        CommandContext context = new CommandContext("deploy --silent lobby --amount 4");

        for (int index = 0; index < nativeArguments.length; index++) {
            String raw = switch (index) {
                case 0 -> "--silent";
                case 1 -> "lobby";
                case 2 -> "--amount";
                case 3 -> "4";
                default -> throw new IllegalStateException();
            };
            context.setArg(nativeArguments[index].getId(), nativeArguments[index].parse(sender, raw), raw);
        }

        syntax.getExecutor().apply(sender, context);

        assertEquals("lobby", captured.get().get(target));
        assertEquals(Set.of(silent, amount), captured.get().options());
        assertEquals(4, captured.get().getOptionValue(amount));
    }

    private MinestomCommandCompiler<CommandSender> compiler(CommandInvoker<CommandSender> invoker, CommandAccessResolver<CommandSender> accessResolver, io.github.silentdevelopment.relay.minestom.text.MinestomCommandResultHandler<CommandSender> resultHandler) {
        return new MinestomCommandCompiler<>(invoker, accessResolver, sender -> sender, new DefaultMinestomArgumentAdapterRegistry(), MinestomCommandConfiguration.defaults(), resultHandler);
    }

    private MinestomCommandCompiler<CommandSender> compiler(MinestomCommandConfiguration configuration) {
        return compiler(invocation -> CommandDispatchResult.success(invocation.command(), invocation.signature()), new DefaultCommandAccessResolver<>(), configuration, (invocation, result) -> { });
    }

    private MinestomCommandCompiler<CommandSender> compiler(CommandInvoker<CommandSender> invoker, CommandAccessResolver<CommandSender> accessResolver, MinestomCommandConfiguration configuration, io.github.silentdevelopment.relay.minestom.text.MinestomCommandResultHandler<CommandSender> resultHandler) {
        return new MinestomCommandCompiler<>(invoker, accessResolver, sender -> sender, new DefaultMinestomArgumentAdapterRegistry(), configuration, resultHandler);
    }

}
