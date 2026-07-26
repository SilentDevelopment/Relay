package io.github.silentdevelopment.relay.core.registry;

import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.CommandHandler;
import io.github.silentdevelopment.relay.core.command.builder.CommandBuilder;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DefaultCommandRegistryTest {

    @Test
    void registersRootAliasesAndHandlerBindings() {
        Command command = CommandBuilder.<String>literal("status").aliases("st", "state").noArgs().build();
        CommandHandler<String> handler = context -> { };
        DefaultCommandRegistry<String> registry = new DefaultCommandRegistry<>();

        registry.registerRoot(command);
        registry.bind(command, handler);

        assertSame(command, registry.root("status").orElseThrow());
        assertSame(command, registry.root("ST").orElseThrow());
        assertSame(command, registry.root("state").orElseThrow());
        assertEquals(List.of(command), registry.roots());
        assertSame(handler, registry.handler(command).orElseThrow());
    }

    @Test
    void rejectsRootLiteralCollisions() {
        Command first = CommandBuilder.<String>literal("first").alias("shared").noArgs().build();
        Command second = CommandBuilder.<String>literal("shared").noArgs().build();
        DefaultCommandRegistry<String> registry = new DefaultCommandRegistry<>();
        registry.registerRoot(first);

        assertThrows(IllegalStateException.class, () -> registry.registerRoot(second));
    }

}
