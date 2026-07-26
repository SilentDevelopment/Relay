package io.github.silentdevelopment.relay.minestom.compile;

import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.exception.ArgumentSyntaxException;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;

final class OptionLiteralRejectingArgument<T> extends net.minestom.server.command.builder.arguments.Argument<T> {

    private static final int OPTION_BEFORE_POSITIONAL = 730;

    private final net.minestom.server.command.builder.arguments.Argument<T> delegate;
    private final Set<String> optionLiterals;

    OptionLiteralRejectingArgument(net.minestom.server.command.builder.arguments.Argument<T> delegate, Set<String> optionLiterals) {
        super(delegate.getId(), delegate.allowSpace(), delegate.useRemaining());
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.optionLiterals = Set.copyOf(Objects.requireNonNull(optionLiterals, "optionLiterals"));
    }

    @Override
    public T parse(CommandSender sender, String input) throws ArgumentSyntaxException {
        if (this.optionLiterals.contains(input.toLowerCase(Locale.ROOT))) {
            throw new ArgumentSyntaxException("Relay options must follow positional arguments for the configured Minestom option policy.", input, OPTION_BEFORE_POSITIONAL);
        }

        return this.delegate.parse(sender, input);
    }

    @Override
    public ArgumentParserType parser() {
        return this.delegate.parser();
    }

    @Override
    public byte[] nodeProperties() {
        return this.delegate.nodeProperties();
    }
}
