package io.github.silentdevelopment.relay.minestom.compile;

import io.github.silentdevelopment.relay.argument.Argument;
import io.github.silentdevelopment.relay.argument.reader.ArgumentReader;
import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.Signature;
import io.github.silentdevelopment.relay.command.SuggestibleCommand;
import io.github.silentdevelopment.relay.command.option.CommandOption;
import io.github.silentdevelopment.relay.command.option.ValueCommandOption;
import io.github.silentdevelopment.relay.core.argument.reader.DefaultArgumentReader;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchResult;
import io.github.silentdevelopment.relay.invocation.CommandInvocation;
import io.github.silentdevelopment.relay.invocation.CommandInvoker;
import io.github.silentdevelopment.relay.minestom.MinestomCommandConfiguration;
import io.github.silentdevelopment.relay.minestom.MinestomOptionCompilationPolicy;
import io.github.silentdevelopment.relay.minestom.argument.MinestomArgumentAdapter;
import io.github.silentdevelopment.relay.minestom.argument.MinestomArgumentAdapterRegistry;
import io.github.silentdevelopment.relay.minestom.argument.MinestomArgumentShape;
import io.github.silentdevelopment.relay.minestom.option.MinestomResolvedOptions;
import io.github.silentdevelopment.relay.minestom.option.RelayOptionsArgument;
import io.github.silentdevelopment.relay.minestom.source.MinestomCommandSourceFactory;
import io.github.silentdevelopment.relay.minestom.text.MinestomCommandResultHandler;
import io.github.silentdevelopment.relay.requirement.CommandAccessResolver;
import io.github.silentdevelopment.relay.requirement.RequirementResult;
import io.github.silentdevelopment.relay.suggestion.ResolvedSuggestionContext;
import io.github.silentdevelopment.relay.suggestion.ResolvedSuggestionProvider;
import io.github.silentdevelopment.relay.suggestion.SuggestingArgumentType;
import io.github.silentdevelopment.relay.suggestion.SuggestionProvider;
import io.github.silentdevelopment.relay.text.CommandTexts;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.CommandContext;
import net.minestom.server.command.builder.arguments.ArgumentLiteral;
import net.minestom.server.command.builder.suggestion.Suggestion;
import net.minestom.server.command.builder.suggestion.SuggestionEntry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class MinestomCommandCompiler<S> {

    private final CommandInvoker<S> invoker;
    private final CommandAccessResolver<S> accessResolver;
    private final MinestomCommandSourceFactory<S> sourceFactory;
    private final MinestomArgumentAdapterRegistry adapterRegistry;
    private final MinestomCommandConfiguration configuration;
    private final MinestomCommandResultHandler<S> resultHandler;

    public MinestomCommandCompiler(CommandInvoker<S> invoker, CommandAccessResolver<S> accessResolver, MinestomCommandSourceFactory<S> sourceFactory, MinestomArgumentAdapterRegistry adapterRegistry, MinestomCommandConfiguration configuration, MinestomCommandResultHandler<S> resultHandler) {
        this.invoker = Objects.requireNonNull(invoker, "invoker");
        this.accessResolver = Objects.requireNonNull(accessResolver, "accessResolver");
        this.sourceFactory = Objects.requireNonNull(sourceFactory, "sourceFactory");
        this.adapterRegistry = Objects.requireNonNull(adapterRegistry, "adapterRegistry");
        this.configuration = Objects.requireNonNull(configuration, "configuration");
        this.resultHandler = Objects.requireNonNull(resultHandler, "resultHandler");
    }

    public net.minestom.server.command.builder.Command compile(Command root) {
        Objects.requireNonNull(root, "root");
        validateTree(root, List.of());
        return compileCommand(root, List.of(root));
    }

    private net.minestom.server.command.builder.Command compileCommand(Command command, List<Command> path) {
        net.minestom.server.command.builder.Command nativeCommand = new net.minestom.server.command.builder.Command(command.name(), command.aliases().toArray(String[]::new));
        nativeCommand.setCondition((sender, commandString) -> canAccess(sender, commandString, path));

        List<SignatureExpansion> expansions = expand(command, path);
        validateAmbiguity(command, path, expansions);
        SignatureExpansion emptyExpansion = expansions.stream().filter(expansion -> expansion.arguments().isEmpty()).findFirst().orElse(null);
        nativeCommand.setDefaultExecutor((sender, context) -> executeDefault(sender, context, path, command, emptyExpansion));

        for (SignatureExpansion expansion : expansions) {
            compileExpansion(nativeCommand, path, expansion);
        }

        for (Command subcommand : command.subCommands()) {
            List<Command> childPath = append(path, subcommand);
            nativeCommand.addSubcommand(compileCommand(subcommand, childPath));
        }

        return nativeCommand;
    }

    private void compileExpansion(net.minestom.server.command.builder.Command nativeCommand, List<Command> path, SignatureExpansion expansion) {
        List<ArgumentBinding<?>> positionalBindings = adaptArguments(path, expansion);

        if (!expansion.command().options().isEmpty() && usesTrailingOptionsPolicy()) {
            positionalBindings = guardPositionalOptionLiterals(expansion.command(), positionalBindings);
        }

        attachPositionalSuggestions(path, expansion.signature(), positionalBindings);

        if (expansion.command().options().isEmpty()) {
            addSyntaxIfPresent(nativeCommand, path, expansion, positionalBindings, null, Set.of(), Map.of(), nativeArguments(positionalBindings));
            return;
        }

        MinestomOptionCompilationPolicy policy = this.configuration.optionCompilationPolicy();

        if (policy == MinestomOptionCompilationPolicy.REJECT_OPTIONS) {
            throw compilationFailure(path, "Command declares options, but the Minestom option policy is REJECT_OPTIONS.");
        }

        if (policy == MinestomOptionCompilationPolicy.GENERATE_SAFE_PERMUTATIONS) {
            compileSafePermutations(nativeCommand, path, expansion, positionalBindings);
            return;
        }

        if (!positionalBindings.isEmpty() && positionalBindings.getLast().shape().greedy()) {
            throw compilationFailure(path, "Trailing options cannot follow greedy positional argument '" + positionalBindings.getLast().relayArgument().name() + "'. Use GENERATE_SAFE_PERMUTATIONS or redesign the command with a distinguishing subcommand.");
        }

        List<net.minestom.server.command.builder.arguments.Argument<?>> baseArguments = nativeArguments(positionalBindings);
        addSyntaxIfPresent(nativeCommand, path, expansion, positionalBindings, null, Set.of(), Map.of(), baseArguments);

        RelayOptionsArgument optionsArgument = new RelayOptionsArgument(nativeIdentifier(path, "options", expansion.signature().hashCode()), expansion.command());
        attachOptionSuggestions(optionsArgument, path, expansion.signature(), positionalBindings);
        List<net.minestom.server.command.builder.arguments.Argument<?>> withOptions = new ArrayList<>(baseArguments);
        withOptions.add(optionsArgument);
        addSyntaxIfPresent(nativeCommand, path, expansion, positionalBindings, optionsArgument, Set.of(), Map.of(), withOptions);
    }


    private boolean usesTrailingOptionsPolicy() {
        MinestomOptionCompilationPolicy policy = this.configuration.optionCompilationPolicy();
        return policy == MinestomOptionCompilationPolicy.REQUIRE_TRAILING || policy == MinestomOptionCompilationPolicy.GREEDY_OPTIONS_TAIL;
    }

    private List<ArgumentBinding<?>> guardPositionalOptionLiterals(Command command, List<ArgumentBinding<?>> bindings) {
        Set<String> optionLiterals = new LinkedHashSet<>();

        for (CommandOption option : command.options()) {
            optionLiterals.add(command.flagLiteral(option.getName()).toLowerCase(Locale.ROOT));

            for (String alias : option.getAliases()) {
                optionLiterals.add(command.flagLiteral(alias).toLowerCase(Locale.ROOT));
            }
        }

        List<ArgumentBinding<?>> guarded = new ArrayList<>(bindings.size());

        for (ArgumentBinding<?> binding : bindings) {
            guarded.add(guardPositionalOptionLiterals(binding, optionLiterals));
        }

        return List.copyOf(guarded);
    }

    private <T> ArgumentBinding<T> guardPositionalOptionLiterals(ArgumentBinding<T> binding, Set<String> optionLiterals) {
        net.minestom.server.command.builder.arguments.Argument<T> guarded = new OptionLiteralRejectingArgument<>(binding.nativeArgument(), optionLiterals);
        return new ArgumentBinding<>(binding.relayArgument(), guarded, binding.shape());
    }

    private void compileSafePermutations(net.minestom.server.command.builder.Command nativeCommand, List<Command> path, SignatureExpansion expansion, List<ArgumentBinding<?>> positionalBindings) {
        List<OptionVariant> variants = optionVariants(path, expansion.command());
        List<PermutationSyntax> syntaxes = new ArrayList<>();
        enumeratePermutations(expansion.command(), positionalBindings, variants, 0, newIdentitySet(), new ArrayList<>(), new LinkedHashSet<>(), new LinkedHashMap<>(), syntaxes, false);

        if (syntaxes.size() > this.configuration.maxGeneratedOptionSyntaxes()) {
            throw compilationFailure(path, "Safe option permutation generation produced " + syntaxes.size() + " syntaxes, exceeding the configured limit of " + this.configuration.maxGeneratedOptionSyntaxes() + ". Use REQUIRE_TRAILING, reduce aliases/options, or raise the explicit limit.");
        }

        for (PermutationSyntax syntax : syntaxes) {
            addSyntaxIfPresent(nativeCommand, path, expansion, positionalBindings, null, syntax.options(), syntax.valueArguments(), syntax.arguments());
        }
    }

    private void enumeratePermutations(Command command, List<ArgumentBinding<?>> positionalBindings, List<OptionVariant> variants, int positionalIndex, Set<CommandOption> usedOptions, List<net.minestom.server.command.builder.arguments.Argument<?>> arguments, Set<CommandOption> presentOptions, Map<ValueCommandOption<?>, net.minestom.server.command.builder.arguments.Argument<?>> valueArguments, List<PermutationSyntax> output, boolean terminal) {
        if (output.size() > this.configuration.maxGeneratedOptionSyntaxes()) {
            return;
        }

        if (positionalIndex == positionalBindings.size()) {
            output.add(new PermutationSyntax(List.copyOf(arguments), Set.copyOf(presentOptions), Map.copyOf(valueArguments)));
        }

        if (terminal) {
            return;
        }

        if (positionalIndex < positionalBindings.size()) {
            ArgumentBinding<?> binding = positionalBindings.get(positionalIndex);
            arguments.add(binding.nativeArgument());
            enumeratePermutations(command, positionalBindings, variants, positionalIndex + 1, usedOptions, arguments, presentOptions, valueArguments, output, binding.shape().greedy());
            arguments.removeLast();
        }

        for (OptionVariant variant : variants) {
            if (usedOptions.contains(variant.option())) {
                continue;
            }

            if (variant.valueBinding() != null && variant.valueBinding().shape().greedy()) {
                if (positionalIndex != positionalBindings.size()) {
                    continue;
                }
            }

            usedOptions.add(variant.option());
            presentOptions.add(variant.option());
            arguments.add(variant.literalArgument());

            if (variant.valueBinding() != null) {
                arguments.add(variant.valueBinding().nativeArgument());
                valueArguments.put((ValueCommandOption<?>) variant.option(), variant.valueBinding().nativeArgument());
            }

            boolean optionTerminal = variant.valueBinding() != null && variant.valueBinding().shape().greedy();
            enumeratePermutations(command, positionalBindings, variants, positionalIndex, usedOptions, arguments, presentOptions, valueArguments, output, optionTerminal);

            if (variant.valueBinding() != null) {
                valueArguments.remove((ValueCommandOption<?>) variant.option());
                arguments.removeLast();
            }

            arguments.removeLast();
            presentOptions.remove(variant.option());
            usedOptions.remove(variant.option());
        }
    }

    private List<OptionVariant> optionVariants(List<Command> path, Command command) {
        List<OptionVariant> variants = new ArrayList<>();
        int index = 0;

        for (CommandOption option : command.options()) {
            List<String> literals = new ArrayList<>();
            literals.add(command.flagLiteral(option.getName()));

            for (String alias : option.getAliases()) {
                literals.add(command.flagLiteral(alias));
            }

            ArgumentBinding<?> valueBinding = null;

            if (option instanceof ValueCommandOption<?> valueOption) {
                valueBinding = adaptArgument(valueOption.getArgument(), path, "option_" + option.getName(), index++);
                attachSingleSuggestion(path, fallbackSignature(command), valueBinding, List.of());
            }

            for (String literal : literals) {
                variants.add(new OptionVariant(option, new ArgumentLiteral(literal), valueBinding));
            }
        }

        return List.copyOf(variants);
    }

    private void addSyntaxIfPresent(net.minestom.server.command.builder.Command nativeCommand, List<Command> path, SignatureExpansion expansion, List<ArgumentBinding<?>> positionalBindings, RelayOptionsArgument optionsArgument, Set<CommandOption> staticOptions, Map<ValueCommandOption<?>, net.minestom.server.command.builder.arguments.Argument<?>> staticOptionValues, List<net.minestom.server.command.builder.arguments.Argument<?>> nativeArguments) {
        if (nativeArguments.isEmpty()) {
            return;
        }

        nativeCommand.addSyntax((sender, context) -> execute(sender, context, path, expansion, positionalBindings, optionsArgument, staticOptions, staticOptionValues), nativeArguments.toArray(net.minestom.server.command.builder.arguments.Argument<?>[]::new));
    }

    private void executeDefault(CommandSender sender, CommandContext context, List<Command> path, Command command, SignatureExpansion emptyExpansion) {
        if (emptyExpansion == null || DefaultArgumentReader.ofLenient(context.getInput()).size() != path.size()) {
            renderInvalidUsage(sender, context, path, command);
            return;
        }

        execute(sender, context, path, emptyExpansion, List.of(), null, Set.of(), Map.of());
    }

    private void execute(CommandSender sender, CommandContext context, List<Command> path, SignatureExpansion expansion, List<ArgumentBinding<?>> positionalBindings, RelayOptionsArgument optionsArgument, Set<CommandOption> staticOptions, Map<ValueCommandOption<?>, net.minestom.server.command.builder.arguments.Argument<?>> staticOptionValues) {
        S source = this.sourceFactory.create(sender);
        Map<Argument<?>, Object> values = resolvedArguments(context, positionalBindings);
        Set<CommandOption> options = new LinkedHashSet<>(staticOptions);
        Map<ValueCommandOption<?>, Object> optionValues = new LinkedHashMap<>();

        for (var entry : staticOptionValues.entrySet()) {
            optionValues.put(entry.getKey(), context.get(entry.getValue()));
        }

        if (optionsArgument != null) {
            MinestomResolvedOptions resolvedOptions = context.get(optionsArgument);
            options.addAll(resolvedOptions.options());
            optionValues.putAll(resolvedOptions.values());
        }

        CommandInvocation<S> invocation = invocation(source, context, path, expansion.command(), expansion.signature(), values, options, optionValues);
        CommandDispatchResult result = this.invoker.invoke(invocation);
        this.resultHandler.handle(invocation, result);
    }

    private boolean canAccess(CommandSender sender, String commandString, List<Command> path) {
        S source = this.sourceFactory.create(sender);

        for (Command command : path) {
            RequirementResult result = this.accessResolver.evaluate(source, command);

            if (result.isAllowed()) {
                continue;
            }

            if (commandString != null) {
                Signature signature = fallbackSignature(path.getLast());
                CommandInvocation<S> invocation = invocation(source, commandString, path, path.getLast(), signature, Map.of(), Set.of(), Map.of());
                this.resultHandler.handle(invocation, CommandDispatchResult.requirementFailed(command, signature, result.getText().orElseGet(() -> CommandTexts.requirementFailed("You cannot use this command."))));
            }

            return false;
        }

        return true;
    }

    private void renderInvalidUsage(CommandSender sender, CommandContext context, List<Command> path, Command command) {
        S source = this.sourceFactory.create(sender);
        Signature signature = fallbackSignature(command);
        CommandInvocation<S> invocation = invocation(source, context, path, command, signature, Map.of(), Set.of(), Map.of());
        this.resultHandler.handle(invocation, CommandDispatchResult.invalidUsage(command, signature, CommandTexts.invalidUsage("The native Minestom syntax did not match any registered Relay signature.")));
    }

    private List<SignatureExpansion> expand(Command command, List<Command> path) {
        List<SignatureExpansion> expansions = new ArrayList<>();

        for (Signature signature : command.signatures()) {
            int required = 0;

            for (Argument<?> argument : signature.arguments()) {
                if (argument.required()) {
                    required++;
                }
            }

            for (int count = required; count <= signature.arguments().size(); count++) {
                List<Argument<?>> arguments = signature.arguments().subList(0, count);
                List<MinestomArgumentShape> shapes = new ArrayList<>();

                for (int index = 0; index < arguments.size(); index++) {
                    Argument<?> argument = arguments.get(index);
                    MinestomArgumentShape shape = shape(argument, path);
                    validateConsumption(path, signature, argument, shape, index, arguments.size());
                    shapes.add(shape);
                }

                expansions.add(new SignatureExpansion(command, signature, List.copyOf(arguments), List.copyOf(shapes)));
            }
        }

        return List.copyOf(expansions);
    }

    private void validateAmbiguity(Command command, List<Command> path, List<SignatureExpansion> expansions) {
        for (int leftIndex = 0; leftIndex < expansions.size(); leftIndex++) {
            SignatureExpansion left = expansions.get(leftIndex);

            for (int rightIndex = leftIndex + 1; rightIndex < expansions.size(); rightIndex++) {
                SignatureExpansion right = expansions.get(rightIndex);

                if (left.shapes().size() != right.shapes().size()) {
                    continue;
                }

                boolean distinguishable = false;
                int conflictPosition = 0;

                for (int position = 0; position < left.shapes().size(); position++) {
                    if (!left.shapes().get(position).indistinguishableFrom(right.shapes().get(position))) {
                        distinguishable = true;
                        break;
                    }

                    conflictPosition = position;
                }

                if (distinguishable) {
                    continue;
                }

                String positionText = left.shapes().isEmpty() ? "the empty syntax" : "argument position " + (conflictPosition + 1);
                String shapeText = left.shapes().isEmpty() ? "no native arguments" : left.shapes().get(conflictPosition).diagnosticName();
                throw compilationFailure(path, "Ambiguous native signatures for command '" + command.name() + "': '" + usage(left.signature()) + "' conflicts with '" + usage(right.signature()) + "' at " + positionText + " (" + shapeText + "). Minestom cannot choose by trial-parsing Relay semantics. Add distinguishing subcommand literals, remove the overlap, or use structurally different native argument types.");
            }
        }
    }

    private List<ArgumentBinding<?>> adaptArguments(List<Command> path, SignatureExpansion expansion) {
        List<ArgumentBinding<?>> bindings = new ArrayList<>();

        for (int index = 0; index < expansion.arguments().size(); index++) {
            bindings.add(adaptArgument(expansion.arguments().get(index), path, "argument", index));
        }

        return List.copyOf(bindings);
    }

    private ArgumentBinding<?> adaptArgument(Argument<?> argument, List<Command> path, String role, int index) {
        return adaptTyped(argument, path, role, index);
    }

    private <T> ArgumentBinding<T> adaptTyped(Argument<T> argument, List<Command> path, String role, int index) {
        MinestomArgumentAdapter<T> adapter = this.adapterRegistry.find(argument.type()).orElseThrow(() -> compilationFailure(path, "No Minestom argument adapter is registered for Relay argument type '" + argument.type().identifier() + "' used by '" + argument.name() + "'. Register an adapter whose token-consumption semantics are native-safe."));
        MinestomArgumentShape shape = adapter.shape(argument);
        validateConsumption(path, null, argument, shape, index, index + 1);
        String identifier = nativeIdentifier(path, role + "_" + argument.name() + "_" + argument.type().identifier(), index);
        net.minestom.server.command.builder.arguments.Argument<T> nativeArgument;

        try {
            nativeArgument = adapter.create(argument, identifier);
        } catch (RuntimeException exception) {
            throw new MinestomCommandCompilationException("Failed to adapt Relay argument '" + argument.name() + "' at /" + pathString(path) + ": " + exception.getMessage(), exception);
        }

        return new ArgumentBinding<>(argument, nativeArgument, shape);
    }

    private MinestomArgumentShape shape(Argument<?> argument, List<Command> path) {
        return shapeTyped(argument, path);
    }

    private <T> MinestomArgumentShape shapeTyped(Argument<T> argument, List<Command> path) {
        MinestomArgumentAdapter<T> adapter = this.adapterRegistry.find(argument.type()).orElseThrow(() -> compilationFailure(path, "No Minestom argument adapter is registered for Relay argument type '" + argument.type().identifier() + "' used by '" + argument.name() + "'."));
        return adapter.shape(argument);
    }

    private void validateConsumption(List<Command> path, Signature signature, Argument<?> argument, MinestomArgumentShape shape, int index, int total) {
        if (shape.greedy() != argument.greedy()) {
            String signatureText = signature == null ? argument.usage() : usage(signature);
            throw compilationFailure(path, "Argument '" + argument.name() + "' in signature '" + signatureText + "' declares greedy=" + argument.greedy() + ", but its Minestom adapter consumes greedy=" + shape.greedy() + ". Relay parser consumption and the native client node must agree.");
        }

        if (shape.greedy() && index != total - 1) {
            throw compilationFailure(path, "Greedy argument '" + argument.name() + "' is not terminal in the compiled native syntax.");
        }
    }

    private void attachPositionalSuggestions(List<Command> path, Signature signature, List<ArgumentBinding<?>> bindings) {
        for (int index = 0; index < bindings.size(); index++) {
            attachSingleSuggestion(path, signature, bindings.get(index), bindings.subList(0, index));
        }
    }

    private void attachSingleSuggestion(List<Command> path, Signature signature, ArgumentBinding<?> target, List<ArgumentBinding<?>> precedingBindings) {
        SuggestionProvider<S> provider = suggestionProvider(path.getLast(), target.relayArgument());

        if (provider == null) {
            List<String> builtIn = builtInSuggestions(target.relayArgument());

            if (builtIn.isEmpty()) {
                return;
            }

            target.nativeArgument().setSuggestionCallback((sender, context, suggestion) -> addSuggestions(suggestion, builtIn, currentToken(context, target.nativeArgument(), suggestion.getInput())));
            return;
        }

        target.nativeArgument().setSuggestionCallback((sender, context, suggestion) -> {
            S source = this.sourceFactory.create(sender);
            Map<Argument<?>, Object> values = resolvedArguments(context, precedingBindings);
            String currentToken = currentToken(context, target.nativeArgument(), suggestion.getInput());
            ResolvedSuggestionContext<S> resolvedContext = new ResolvedSuggestionContext<>(source, path, path.getLast(), signature, target.relayArgument(), values, suggestion.getInput(), currentToken, Set.of(), Map.of());
            List<String> suggestions = resolveSuggestions(provider, resolvedContext);
            addSuggestions(suggestion, suggestions, currentToken);
        });
    }

    private void attachOptionSuggestions(RelayOptionsArgument optionsArgument, List<Command> path, Signature signature, List<ArgumentBinding<?>> positionalBindings) {
        optionsArgument.setSuggestionCallback((sender, context, suggestion) -> {
            S source = this.sourceFactory.create(sender);
            String rawTail = context.getRaw(optionsArgument);
            OptionSuggestionState state = optionSuggestionState(optionsArgument, rawTail == null ? "" : rawTail);
            Map<Argument<?>, Object> positionalValues = resolvedArguments(context, positionalBindings);

            if (state.terminated()) {
                return;
            }

            if (state.valueOption() != null) {
                Argument<?> valueArgument = state.valueOption().getArgument();
                SuggestionProvider<S> provider = suggestionProvider(path.getLast(), valueArgument);
                List<String> values;

                if (provider == null) {
                    values = builtInSuggestions(valueArgument);
                } else {
                    ResolvedSuggestionContext<S> resolvedContext = new ResolvedSuggestionContext<>(source, path, path.getLast(), signature, valueArgument, positionalValues, suggestion.getInput(), state.currentToken(), state.options(), state.optionValues());
                    values = resolveSuggestions(provider, resolvedContext);
                }

                addSuggestions(suggestion, values, state.currentToken());
                return;
            }

            List<String> options = new ArrayList<>();

            for (var entry : optionsArgument.optionsByLiteral().entrySet()) {
                if (!state.options().contains(entry.getValue())) {
                    options.add(entry.getKey());
                }
            }

            if (state.options().isEmpty()) {
                options.add("--");
            }

            addSuggestions(suggestion, options, state.currentToken());
        });
    }

    private OptionSuggestionState optionSuggestionState(RelayOptionsArgument optionsArgument, String rawTail) {
        ArgumentReader reader = DefaultArgumentReader.ofLenient(rawTail);
        boolean endsWithWhitespace = !rawTail.isEmpty() && Character.isWhitespace(rawTail.charAt(rawTail.length() - 1));
        Set<CommandOption> options = new LinkedHashSet<>();
        Map<ValueCommandOption<?>, Object> values = new LinkedHashMap<>();
        String currentToken = "";
        ValueCommandOption<?> pendingValue = null;
        boolean terminated = false;

        while (reader.hasNext()) {
            String token = reader.read();

            if (token.equals("--")) {
                terminated = true;
                break;
            }

            CommandOption option = optionsArgument.optionsByLiteral().get(token.toLowerCase(Locale.ROOT));

            if (option == null) {
                if (!reader.hasNext() && !endsWithWhitespace) {
                    currentToken = token;
                }

                break;
            }

            options.add(option);

            if (!(option instanceof ValueCommandOption<?> valueOption)) {
                continue;
            }

            if (!reader.hasNext()) {
                pendingValue = valueOption;
                currentToken = "";
                break;
            }

            if (reader.getCursor() == reader.size() - 1 && !endsWithWhitespace) {
                pendingValue = valueOption;
                currentToken = reader.read();
                break;
            }

            int valueCursor = reader.getCursor();
            var result = valueOption.getArgument().type().parser().parse(reader);

            if (!result.isSuccess()) {
                reader.setCursor(valueCursor);
                pendingValue = valueOption;
                currentToken = reader.readRemaining();
                break;
            }

            values.put(valueOption, result.getValue());
        }

        return new OptionSuggestionState(Set.copyOf(options), Map.copyOf(values), pendingValue, currentToken, terminated);
    }

    private List<String> resolveSuggestions(SuggestionProvider<S> provider, ResolvedSuggestionContext<S> context) {
        if (!(provider instanceof ResolvedSuggestionProvider<?> resolvedProvider)) {
            return provider.suggest(context.basic());
        }

        @SuppressWarnings("unchecked")
        ResolvedSuggestionProvider<S> typedProvider = (ResolvedSuggestionProvider<S>) resolvedProvider;
        return typedProvider.suggestResolved(context);
    }

    private SuggestionProvider<S> suggestionProvider(Command command, Argument<?> argument) {
        if (command instanceof SuggestibleCommand<?> suggestibleCommand) {
            @SuppressWarnings("unchecked")
            SuggestionProvider<S> provider = (SuggestionProvider<S>) suggestibleCommand.getSuggestionProviders().get(argument);

            if (provider != null) {
                return provider;
            }
        }

        if (argument.type() instanceof SuggestingArgumentType<?, ?> suggestingType) {
            @SuppressWarnings("unchecked")
            SuggestionProvider<S> provider = (SuggestionProvider<S>) suggestingType.getSuggestionProvider();
            return provider;
        }

        return null;
    }

    private List<String> builtInSuggestions(Argument<?> argument) {
        if (argument.type().type() == Boolean.class) {
            return List.of("true", "false");
        }

        if (argument.type().type().isEnum()) {
            List<String> values = new ArrayList<>();

            for (Object constant : argument.type().type().getEnumConstants()) {
                values.add(((Enum<?>) constant).name().toLowerCase(Locale.ROOT).replace('_', '-'));
            }

            return List.copyOf(values);
        }

        return List.of();
    }

    private void addSuggestions(Suggestion suggestion, List<String> values, String currentToken) {
        if (values == null || values.isEmpty()) {
            return;
        }

        String normalized = currentToken == null ? "" : currentToken.toLowerCase(Locale.ROOT);
        Set<String> unique = new LinkedHashSet<>();

        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }

            if (!value.toLowerCase(Locale.ROOT).startsWith(normalized)) {
                continue;
            }

            if (unique.add(value)) {
                suggestion.addEntry(new SuggestionEntry(value));
            }
        }
    }

    private String currentToken(CommandContext context, net.minestom.server.command.builder.arguments.Argument<?> nativeArgument, String input) {
        String raw = context.getRaw(nativeArgument);

        if (raw != null) {
            return raw;
        }

        if (input == null || input.isBlank() || Character.isWhitespace(input.charAt(input.length() - 1))) {
            return "";
        }

        int separator = input.lastIndexOf(' ');
        return separator < 0 ? input : input.substring(separator + 1);
    }

    private Map<Argument<?>, Object> resolvedArguments(CommandContext context, List<ArgumentBinding<?>> bindings) {
        Map<Argument<?>, Object> values = new LinkedHashMap<>();

        for (ArgumentBinding<?> binding : bindings) {
            if (context.has(binding.nativeArgument())) {
                values.put(binding.relayArgument(), context.get(binding.nativeArgument()));
            }
        }

        return Map.copyOf(values);
    }

    private CommandInvocation<S> invocation(S source, CommandContext context, List<Command> path, Command command, Signature signature, Map<Argument<?>, Object> values, Set<CommandOption> options, Map<ValueCommandOption<?>, Object> optionValues) {
        return invocation(source, context.getInput(), path, command, signature, values, options, optionValues);
    }

    private CommandInvocation<S> invocation(S source, String input, List<Command> path, Command command, Signature signature, Map<Argument<?>, Object> values, Set<CommandOption> options, Map<ValueCommandOption<?>, Object> optionValues) {
        String normalized = input == null ? "" : input.trim();
        int separator = normalized.indexOf(' ');
        String label = separator < 0 ? normalized : normalized.substring(0, separator);
        String rawInput = separator < 0 ? "" : normalized.substring(separator + 1);

        if (label.isBlank()) {
            label = path.getFirst().name();
        }

        return new CommandInvocation<>(source, label, rawInput, path, command, signature, values, options, optionValues);
    }

    private void validateTree(Command command, List<Command> ancestors) {
        List<Command> path = append(ancestors, command);
        validateLiteral(command.name(), "command name", path);
        Set<String> names = new LinkedHashSet<>();
        addUnique(names, command.name(), "command", path);

        for (String alias : command.aliases()) {
            validateLiteral(alias, "command alias", path);
            addUnique(names, alias, "command alias", path);
        }

        Set<String> childNames = new LinkedHashSet<>();

        for (Command child : command.subCommands()) {
            addUnique(childNames, child.name(), "subcommand", path);

            for (String alias : child.aliases()) {
                addUnique(childNames, alias, "subcommand alias", path);
            }

            validateTree(child, path);
        }

        if (!command.options().isEmpty()) {
            Set<String> optionLiterals = new LinkedHashSet<>();

            for (CommandOption option : command.options()) {
                String literal = command.flagLiteral(option.getName());
                validateLiteral(literal, "option", path);
                addUnique(optionLiterals, literal, "option", path);

                for (String alias : option.getAliases()) {
                    String aliasLiteral = command.flagLiteral(alias);
                    validateLiteral(aliasLiteral, "option alias", path);
                    addUnique(optionLiterals, aliasLiteral, "option alias", path);
                }
            }
        }
    }

    private void validateLiteral(String literal, String kind, List<Command> path) {
        if (literal == null || literal.isBlank() || literal.chars().anyMatch(Character::isWhitespace)) {
            throw compilationFailure(path, "Invalid Minestom " + kind + ": '" + literal + "'. Native command literals must be non-blank and contain no whitespace.");
        }

        if (literal.startsWith("/")) {
            throw compilationFailure(path, "Invalid Minestom " + kind + ": '" + literal + "'. Native command literals must not include the command slash.");
        }

        if (!literal.equals(literal.toLowerCase(Locale.ROOT))) {
            throw compilationFailure(path, "Invalid Minestom " + kind + ": '" + literal + "'. Native command literals must be lowercase.");
        }
    }

    private void addUnique(Set<String> values, String literal, String kind, List<Command> path) {
        String normalized = literal.toLowerCase(Locale.ROOT);

        if (!values.add(normalized)) {
            throw compilationFailure(path, "Duplicate " + kind + " literal: " + literal);
        }
    }

    private Signature fallbackSignature(Command command) {
        return command.signatures().isEmpty() ? Signature.of() : command.signatures().getFirst();
    }

    private List<net.minestom.server.command.builder.arguments.Argument<?>> nativeArguments(List<ArgumentBinding<?>> bindings) {
        List<net.minestom.server.command.builder.arguments.Argument<?>> arguments = new ArrayList<>(bindings.size());

        for (ArgumentBinding<?> binding : bindings) {
            arguments.add(binding.nativeArgument());
        }

        return List.copyOf(arguments);
    }

    private String nativeIdentifier(List<Command> path, String role, int index) {
        String value = "relay_" + pathString(path) + "_" + role + "_" + index;
        return value.replaceAll("[^A-Za-z0-9_]", "_");
    }

    private String pathString(List<Command> path) {
        return String.join("_", path.stream().map(Command::name).toList());
    }

    private String usage(Signature signature) {
        return signature.arguments().isEmpty() ? "<empty>" : signature.usage();
    }

    private MinestomCommandCompilationException compilationFailure(List<Command> path, String detail) {
        return new MinestomCommandCompilationException("Cannot compile Relay command /" + String.join(" ", path.stream().map(Command::name).toList()) + " to native Minestom syntax: " + detail);
    }

    private List<Command> append(List<Command> path, Command command) {
        List<Command> result = new ArrayList<>(path);
        result.add(command);
        return List.copyOf(result);
    }

    private Set<CommandOption> newIdentitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    private record SignatureExpansion(Command command, Signature signature, List<Argument<?>> arguments, List<MinestomArgumentShape> shapes) {
    }

    private record ArgumentBinding<T>(Argument<T> relayArgument, net.minestom.server.command.builder.arguments.Argument<T> nativeArgument, MinestomArgumentShape shape) {
    }

    private record OptionVariant(CommandOption option, ArgumentLiteral literalArgument, ArgumentBinding<?> valueBinding) {
    }

    private record PermutationSyntax(List<net.minestom.server.command.builder.arguments.Argument<?>> arguments, Set<CommandOption> options, Map<ValueCommandOption<?>, net.minestom.server.command.builder.arguments.Argument<?>> valueArguments) {
    }

    private record OptionSuggestionState(Set<CommandOption> options, Map<ValueCommandOption<?>, Object> optionValues, ValueCommandOption<?> valueOption, String currentToken, boolean terminated) {
    }

}
