package io.github.silentdevelopment.relay.minestom.argument;

import io.github.silentdevelopment.relay.argument.parser.ParseResult;
import io.github.silentdevelopment.relay.core.argument.reader.DefaultArgumentReader;
import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.exception.ArgumentSyntaxException;

import java.util.Arrays;
import java.util.Objects;

final class RelayBackedMinestomArgument<T> extends net.minestom.server.command.builder.arguments.Argument<T> {

    private static final int RELAY_PARSE_ERROR = 700;
    private static final int RELAY_TRAILING_INPUT_ERROR = 701;

    private final io.github.silentdevelopment.relay.argument.Argument<T> relayArgument;
    private final ArgumentParserType parserType;
    private final byte[] nodeProperties;

    RelayBackedMinestomArgument(String nativeIdentifier, io.github.silentdevelopment.relay.argument.Argument<T> relayArgument, ArgumentParserType parserType, byte[] nodeProperties, boolean greedy) {
        super(nativeIdentifier, greedy, greedy);
        this.relayArgument = Objects.requireNonNull(relayArgument, "relayArgument");
        this.parserType = Objects.requireNonNull(parserType, "parserType");
        this.nodeProperties = nodeProperties == null ? null : Arrays.copyOf(nodeProperties, nodeProperties.length);
    }

    @Override
    public T parse(CommandSender sender, String input) throws ArgumentSyntaxException {
        DefaultArgumentReader reader;

        try {
            reader = DefaultArgumentReader.of(input);
        } catch (IllegalArgumentException exception) {
            throw new ArgumentSyntaxException(exception.getMessage(), input, RELAY_PARSE_ERROR);
        }

        ParseResult<T> result = this.relayArgument.type().parser().parse(reader);

        if (!result.isSuccess()) {
            throw new ArgumentSyntaxException(result.getError(), input, RELAY_PARSE_ERROR);
        }

        if (reader.hasNext()) {
            throw new ArgumentSyntaxException("Relay argument parser did not consume the complete native argument input.", input, RELAY_TRAILING_INPUT_ERROR);
        }

        return result.getValue();
    }

    @Override
    public ArgumentParserType parser() {
        return this.parserType;
    }

    @Override
    public byte[] nodeProperties() {
        return this.nodeProperties == null ? null : Arrays.copyOf(this.nodeProperties, this.nodeProperties.length);
    }

}
