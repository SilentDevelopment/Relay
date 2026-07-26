package io.github.silentdevelopment.relay.minestom.argument;

import io.github.silentdevelopment.relay.argument.Argument;
import io.github.silentdevelopment.relay.argument.ArgumentType;
import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.network.NetworkBuffer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class DefaultMinestomArgumentAdapterRegistry implements MinestomArgumentAdapterRegistry {

    private final Map<String, Registration<?>> registrations = new LinkedHashMap<>();

    public DefaultMinestomArgumentAdapterRegistry() {
        registerDefaults();
    }

    @Override
    public <T> void register(String typeIdentifier, Class<T> type, MinestomArgumentAdapter<T> adapter) {
        if (typeIdentifier == null || typeIdentifier.isBlank()) {
            throw new IllegalArgumentException("typeIdentifier cannot be null or blank.");
        }

        Registration<?> previous = this.registrations.putIfAbsent(typeIdentifier, new Registration<>(Objects.requireNonNull(type, "type"), Objects.requireNonNull(adapter, "adapter")));

        if (previous != null) {
            throw new IllegalStateException("A Minestom argument adapter is already registered for Relay type: " + typeIdentifier);
        }
    }

    @Override
    public <T> Optional<MinestomArgumentAdapter<T>> find(ArgumentType<T> type) {
        Objects.requireNonNull(type, "type");
        Registration<?> registration = this.registrations.get(type.identifier());

        if (registration == null && type.identifier().startsWith("enum:") && type.type().isEnum()) {
            return Optional.of(castAdapter(stringAdapter("enum", false)));
        }

        if (registration == null || !registration.type().equals(type.type())) {
            return Optional.empty();
        }

        return Optional.of(castAdapter(registration.adapter()));
    }

    private void registerDefaults() {
        register("string", String.class, stringAdapter("word", false));
        register("greedy_string", String.class, stringAdapter("greedy-string", true));
        register("boolean", Boolean.class, stringAdapter("boolean", false));
        register("integer", Integer.class, adapter(ArgumentParserType.INTEGER, new byte[]{0}, "integer", false));
        register("long", Long.class, adapter(ArgumentParserType.LONG, new byte[]{0}, "long", false));
        register("double", Double.class, adapter(ArgumentParserType.DOUBLE, new byte[]{0}, "double", false));
        register("float", Float.class, adapter(ArgumentParserType.FLOAT, new byte[]{0}, "float", false));
        register("uuid", java.util.UUID.class, adapter(ArgumentParserType.UUID, null, "uuid", false));
        register("duration", java.time.Duration.class, stringAdapter("duration", false));
        register("big_decimal", java.math.BigDecimal.class, stringAdapter("big-decimal", false));
    }

    private <T> MinestomArgumentAdapter<T> stringAdapter(String discriminator, boolean forceGreedy) {
        return new RelayAdapter<>(ArgumentParserType.STRING, forceGreedy ? NetworkBuffer.makeArray(NetworkBuffer.VAR_INT, 2) : NetworkBuffer.makeArray(NetworkBuffer.VAR_INT, 0), discriminator, forceGreedy);
    }

    private <T> MinestomArgumentAdapter<T> adapter(ArgumentParserType parserType, byte[] nodeProperties, String discriminator, boolean forceGreedy) {
        return new RelayAdapter<>(parserType, nodeProperties, discriminator, forceGreedy);
    }

    @SuppressWarnings("unchecked")
    private <T> MinestomArgumentAdapter<T> castAdapter(MinestomArgumentAdapter<?> adapter) {
        return (MinestomArgumentAdapter<T>) adapter;
    }

    private record Registration<T>(Class<T> type, MinestomArgumentAdapter<T> adapter) {
    }

    private static final class RelayAdapter<T> implements MinestomArgumentAdapter<T> {

        private final ArgumentParserType parserType;
        private final byte[] nodeProperties;
        private final String discriminator;
        private final boolean forceGreedy;

        private RelayAdapter(ArgumentParserType parserType, byte[] nodeProperties, String discriminator, boolean forceGreedy) {
            this.parserType = Objects.requireNonNull(parserType, "parserType");
            this.nodeProperties = nodeProperties;
            this.discriminator = Objects.requireNonNull(discriminator, "discriminator");
            this.forceGreedy = forceGreedy;
        }

        @Override
        public net.minestom.server.command.builder.arguments.Argument<T> create(Argument<T> argument, String nativeIdentifier) {
            boolean greedy = this.forceGreedy;
            byte[] properties = this.nodeProperties;

            if (this.parserType == ArgumentParserType.STRING && greedy) {
                properties = NetworkBuffer.makeArray(NetworkBuffer.VAR_INT, 2);
            }

            return new RelayBackedMinestomArgument<>(nativeIdentifier, argument, this.parserType, properties, greedy);
        }

        @Override
        public MinestomArgumentShape shape(Argument<T> argument) {
            boolean greedy = this.forceGreedy;
            return new MinestomArgumentShape(this.parserType, this.discriminator, greedy);
        }

    }

}
