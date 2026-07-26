package io.github.silentdevelopment.relay.minestom;

import java.util.Objects;

public record MinestomCommandConfiguration(MinestomOptionCompilationPolicy optionCompilationPolicy, int maxGeneratedOptionSyntaxes) {

    public MinestomCommandConfiguration {
        optionCompilationPolicy = Objects.requireNonNull(optionCompilationPolicy, "optionCompilationPolicy");

        if (maxGeneratedOptionSyntaxes < 1) {
            throw new IllegalArgumentException("maxGeneratedOptionSyntaxes must be positive.");
        }
    }

    public MinestomCommandConfiguration(MinestomOptionCompilationPolicy optionCompilationPolicy) {
        this(optionCompilationPolicy, 256);
    }

    public static MinestomCommandConfiguration defaults() {
        return new MinestomCommandConfiguration(MinestomOptionCompilationPolicy.REQUIRE_TRAILING, 256);
    }

}
