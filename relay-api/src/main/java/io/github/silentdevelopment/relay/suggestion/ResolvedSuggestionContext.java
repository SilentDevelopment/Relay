package io.github.silentdevelopment.relay.suggestion;

import io.github.silentdevelopment.relay.argument.Argument;
import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.Signature;
import io.github.silentdevelopment.relay.command.option.CommandOption;
import io.github.silentdevelopment.relay.command.option.ValueCommandOption;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public record ResolvedSuggestionContext<S>(S source, List<Command> path, Command command, Signature signature, Argument<?> argument, Map<Argument<?>, Object> arguments, String input, String currentToken, Set<CommandOption> options, Map<ValueCommandOption<?>, Object> optionValues) {

    public ResolvedSuggestionContext {
        source = Objects.requireNonNull(source, "source");
        command = Objects.requireNonNull(command, "command");
        signature = Objects.requireNonNull(signature, "signature");
        argument = Objects.requireNonNull(argument, "argument");

        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("path cannot be null or empty.");
        }

        if (path.getLast() != command) {
            throw new IllegalArgumentException("path must end with the suggested command.");
        }

        path = List.copyOf(path);
        arguments = Map.copyOf(Objects.requireNonNull(arguments, "arguments"));
        input = input == null ? "" : input;
        currentToken = currentToken == null ? "" : currentToken;
        options = Set.copyOf(Objects.requireNonNull(options, "options"));
        optionValues = Map.copyOf(Objects.requireNonNull(optionValues, "optionValues"));
    }

    public SuggestionContext<S> basic() {
        return new SuggestionContext<>(this.source, this.command, this.signature, this.argument, this.input, this.currentToken);
    }

    public boolean has(Argument<?> argument) {
        return this.arguments.containsKey(Objects.requireNonNull(argument, "argument"));
    }

    public <T> T get(Argument<T> argument) {
        Objects.requireNonNull(argument, "argument");

        if (!this.arguments.containsKey(argument)) {
            throw new IllegalArgumentException("No resolved value exists for argument: " + argument.name());
        }

        return argument.type().type().cast(this.arguments.get(argument));
    }

    public boolean hasOption(CommandOption option) {
        return this.options.contains(Objects.requireNonNull(option, "option"));
    }

    public <T> T getOptionValue(ValueCommandOption<T> option) {
        Objects.requireNonNull(option, "option");

        if (!this.optionValues.containsKey(option)) {
            throw new IllegalArgumentException("No resolved value exists for option: " + option.getName());
        }

        return option.getArgument().type().type().cast(this.optionValues.get(option));
    }

}
