package io.github.silentdevelopment.relay.minestom.option;

import io.github.silentdevelopment.relay.argument.parser.ParseResult;
import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.option.CommandOption;
import io.github.silentdevelopment.relay.command.option.ValueCommandOption;
import io.github.silentdevelopment.relay.core.argument.reader.DefaultArgumentReader;
import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.exception.ArgumentSyntaxException;
import net.minestom.server.network.NetworkBuffer;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class RelayOptionsArgument extends net.minestom.server.command.builder.arguments.Argument<MinestomResolvedOptions> {

    private static final int UNKNOWN_OPTION = 720;
    private static final int DUPLICATE_OPTION = 721;
    private static final int MISSING_OPTION_VALUE = 722;
    private static final int INVALID_OPTION_VALUE = 723;
    private static final int TERMINATED_TRAILING_INPUT = 724;

    private final Command command;
    private final Map<String, CommandOption> optionsByLiteral;

    public RelayOptionsArgument(String nativeIdentifier, Command command) {
        super(nativeIdentifier, true, true);
        this.command = Objects.requireNonNull(command, "command");
        this.optionsByLiteral = buildOptionIndex(command);
    }

    @Override
    public MinestomResolvedOptions parse(CommandSender sender, String input) throws ArgumentSyntaxException {
        DefaultArgumentReader reader;

        try {
            reader = DefaultArgumentReader.of(input);
        } catch (IllegalArgumentException exception) {
            throw new ArgumentSyntaxException(exception.getMessage(), input, INVALID_OPTION_VALUE);
        }

        Set<CommandOption> present = new LinkedHashSet<>();
        Map<ValueCommandOption<?>, Object> values = new LinkedHashMap<>();

        while (reader.hasNext()) {
            String token = reader.read();

            if (token.equals("--")) {
                if (reader.hasNext()) {
                    throw new ArgumentSyntaxException("Trailing positional input is not representable after '--' in Minestom's trailing-options syntax.", input, TERMINATED_TRAILING_INPUT);
                }

                break;
            }

            CommandOption option = this.optionsByLiteral.get(normalize(token));

            if (option == null) {
                throw new ArgumentSyntaxException("Unknown option: " + token, input, UNKNOWN_OPTION);
            }

            if (!present.add(option)) {
                throw new ArgumentSyntaxException("Duplicate option: " + token, input, DUPLICATE_OPTION);
            }

            if (!(option instanceof ValueCommandOption<?> valueOption)) {
                continue;
            }

            if (!reader.hasNext()) {
                throw new ArgumentSyntaxException("Missing value for option: " + token, input, MISSING_OPTION_VALUE);
            }

            int valueCursor = reader.getCursor();
            ParseResult<?> result = valueOption.getArgument().type().parser().parse(reader);

            if (!result.isSuccess()) {
                reader.setCursor(valueCursor);
                throw new ArgumentSyntaxException("Invalid value for option '" + token + "': " + result.getError(), input, INVALID_OPTION_VALUE);
            }

            values.put(valueOption, result.getValue());
        }

        return new MinestomResolvedOptions(present, values);
    }

    @Override
    public ArgumentParserType parser() {
        return ArgumentParserType.STRING;
    }

    @Override
    public byte[] nodeProperties() {
        return NetworkBuffer.makeArray(NetworkBuffer.VAR_INT, 2);
    }

    public Command command() {
        return this.command;
    }

    public Map<String, CommandOption> optionsByLiteral() {
        return this.optionsByLiteral;
    }

    private static Map<String, CommandOption> buildOptionIndex(Command command) {
        Map<String, CommandOption> index = new LinkedHashMap<>();

        for (CommandOption option : command.options()) {
            addLiteral(index, command.flagLiteral(option.getName()), option);

            for (String alias : option.getAliases()) {
                addLiteral(index, command.flagLiteral(alias), option);
            }
        }

        return Map.copyOf(index);
    }

    private static void addLiteral(Map<String, CommandOption> index, String literal, CommandOption option) {
        CommandOption existing = index.putIfAbsent(normalize(literal), option);

        if (existing == null || existing == option) {
            return;
        }

        throw new IllegalStateException("Duplicate option literal for Minestom compilation: " + literal);
    }

    private static String normalize(String literal) {
        return literal.toLowerCase(Locale.ROOT);
    }

}
