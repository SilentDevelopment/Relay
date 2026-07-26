package io.github.silentdevelopment.relay.minestom.option;

import io.github.silentdevelopment.relay.argument.Argument;
import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.option.CommandFlag;
import io.github.silentdevelopment.relay.command.option.ValueCommandOption;
import io.github.silentdevelopment.relay.core.argument.ArgumentTypes;
import io.github.silentdevelopment.relay.core.command.builder.CommandBuilder;
import io.github.silentdevelopment.relay.core.command.option.DefaultCommandFlag;
import io.github.silentdevelopment.relay.core.command.option.DefaultCommandOption;
import net.minestom.server.command.CommandManager;
import net.minestom.server.command.builder.exception.ArgumentSyntaxException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RelayOptionsArgumentTest {

    @Test
    void parsesFlagsAndTypedOptionValues() throws Exception {
        CommandFlag silent = new DefaultCommandFlag("silent", "", List.of("s"));
        ValueCommandOption<Integer> amount = new DefaultCommandOption<>("amount", "", List.of("a"), Argument.required("value", ArgumentTypes.INTEGER));
        Command command = CommandBuilder.<String>literal("give").noArgs().flag(silent).option(amount).build();
        RelayOptionsArgument argument = new RelayOptionsArgument("options", command);

        MinestomResolvedOptions result = argument.parse(new CommandManager().getConsoleSender(), "--silent --amount 12");

        assertTrue(result.options().contains(silent));
        assertTrue(result.options().contains(amount));
        assertEquals(12, result.values().get(amount));
    }

    @Test
    void rejectsDuplicateUnknownAndMissingValueOptions() {
        CommandFlag silent = new DefaultCommandFlag("silent", "", List.of());
        ValueCommandOption<Integer> amount = new DefaultCommandOption<>("amount", "", List.of(), Argument.required("value", ArgumentTypes.INTEGER));
        Command command = CommandBuilder.<String>literal("give").noArgs().flag(silent).option(amount).build();
        RelayOptionsArgument argument = new RelayOptionsArgument("options", command);
        var sender = new CommandManager().getConsoleSender();

        assertThrows(ArgumentSyntaxException.class, () -> argument.parse(sender, "--silent --silent"));
        assertThrows(ArgumentSyntaxException.class, () -> argument.parse(sender, "--unknown"));
        assertThrows(ArgumentSyntaxException.class, () -> argument.parse(sender, "--amount"));
    }

    @Test
    void supportsTerminalDoubleDashAndRejectsTrailingInputAfterIt() throws Exception {
        Command command = CommandBuilder.<String>literal("ping").noArgs().flag(new DefaultCommandFlag("silent", "", List.of())).build();
        RelayOptionsArgument argument = new RelayOptionsArgument("options", command);
        var sender = new CommandManager().getConsoleSender();

        MinestomResolvedOptions result = argument.parse(sender, "--");

        assertTrue(result.options().isEmpty());
        assertThrows(ArgumentSyntaxException.class, () -> argument.parse(sender, "-- leftover"));
    }

}
