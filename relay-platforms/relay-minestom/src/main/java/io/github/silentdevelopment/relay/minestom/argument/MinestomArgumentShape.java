package io.github.silentdevelopment.relay.minestom.argument;

import net.minestom.server.command.ArgumentParserType;

import java.util.Objects;
import java.util.Set;

public record MinestomArgumentShape(ArgumentParserType parserType, String discriminator, boolean greedy) {

    private static final Set<ArgumentParserType> NUMERIC_TYPES = Set.of(ArgumentParserType.INTEGER, ArgumentParserType.LONG, ArgumentParserType.FLOAT, ArgumentParserType.DOUBLE);

    public MinestomArgumentShape {
        parserType = Objects.requireNonNull(parserType, "parserType");

        if (discriminator == null || discriminator.isBlank()) {
            throw new IllegalArgumentException("discriminator cannot be null or blank.");
        }
    }

    public boolean indistinguishableFrom(MinestomArgumentShape other) {
        Objects.requireNonNull(other, "other");

        if (this.parserType == ArgumentParserType.STRING || other.parserType == ArgumentParserType.STRING) {
            return true;
        }

        if (NUMERIC_TYPES.contains(this.parserType) && NUMERIC_TYPES.contains(other.parserType)) {
            return true;
        }

        return this.parserType == other.parserType;
    }

    public String diagnosticName() {
        return this.parserType.key().asString() + ":" + this.discriminator + (this.greedy ? ":greedy" : "");
    }

}
