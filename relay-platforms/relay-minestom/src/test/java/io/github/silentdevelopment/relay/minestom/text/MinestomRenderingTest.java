package io.github.silentdevelopment.relay.minestom.text;

import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.core.command.builder.CommandBuilder;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchResult;
import io.github.silentdevelopment.relay.invocation.CommandInvocation;
import io.github.silentdevelopment.relay.text.CommandText;
import io.github.silentdevelopment.relay.text.help.CommandHelpEntry;
import io.github.silentdevelopment.relay.text.help.CommandHelpOption;
import io.github.silentdevelopment.relay.text.help.CommandHelpUsage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minestom.server.command.CommandManager;
import net.minestom.server.command.CommandSender;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MinestomRenderingTest {

    @Test
    void rendersAdventureResponses() {
        MinestomCommandResponseRenderer<String> renderer = new MinestomCommandResponseRenderer<>();

        Component invalidUsage = Component.text("Invalid usage: ", NamedTextColor.RED)
                .append(Component.text("Try again.", NamedTextColor.RED))
                .append(Component.newline())
                .append(Component.text("Valid usages:", NamedTextColor.GRAY))
                .append(Component.newline())
                .append(Component.text(" - /arena rotate <arena>", NamedTextColor.YELLOW));

        assertEquals(Component.text("Unknown command.", NamedTextColor.RED), renderer.renderUnknownCommand("source"));
        assertEquals(Component.text("No handler is bound for this command.", NamedTextColor.RED), renderer.renderNoHandler("source"));
        assertEquals(Component.text("Access denied: ", NamedTextColor.RED).append(Component.text("Denied.", NamedTextColor.RED)), renderer.renderRequirementFailure("source", CommandText.of("Denied.")));
        assertEquals(Component.text("Stopped.", NamedTextColor.RED), renderer.renderAbort("source", CommandText.of("Stopped.")));
        assertEquals(invalidUsage, renderer.renderInvalidUsage("source", CommandText.of("Try again."), List.of("/arena rotate <arena>")));
    }

    @Test
    void rendersStructuredAdventureHelp() {
        CommandHelpEntry entry = new CommandHelpEntry("/arena", "Arena commands.", List.of(new CommandHelpUsage("/arena rotate <arena>", "/arena rotate ", "Rotate an arena.")), List.of("rotate"), List.of(new CommandHelpOption("--silent", List.of("-s"), "Suppress output.", "")));
        Component expected = Component.text("/arena", NamedTextColor.GOLD)
                .append(Component.text(" — Arena commands.", NamedTextColor.GRAY))
                .append(Component.newline())
                .append(Component.text("  /arena rotate <arena>", NamedTextColor.YELLOW))
                .append(Component.text(" — Rotate an arena.", NamedTextColor.GRAY))
                .append(Component.newline())
                .append(Component.text("  [--silent]", NamedTextColor.AQUA))
                .append(Component.text(" aliases: -s", NamedTextColor.DARK_GRAY))
                .append(Component.text(" — Suppress output.", NamedTextColor.GRAY))
                .append(Component.newline())
                .append(Component.text("  Subcommands: rotate", NamedTextColor.GRAY));

        assertEquals(expected, new MinestomCommandHelpRenderer().render(entry));
        assertEquals(Component.empty(), new MinestomCommandHelpRenderer().renderAll(List.of()));
    }

    @Test
    void resultHandlerSuppressesSuccessAndMessageLessAbort() {
        Command command = CommandBuilder.<CommandSender>literal("ping").noArgs().build();
        var signature = command.signatures().getFirst();
        CommandSender sender = new CommandManager().getConsoleSender();
        CommandInvocation<CommandSender> invocation = new CommandInvocation<>(sender, "ping", "", List.of(command), command, signature, Map.of(), Set.of(), Map.of());
        AtomicInteger rendered = new AtomicInteger();
        MinestomCommandResponseRenderer<CommandSender> renderer = new MinestomCommandResponseRenderer<>() {
            @Override
            public Component renderNoHandler(CommandSender source) {
                rendered.incrementAndGet();
                return Component.text("missing");
            }
        };
        DefaultMinestomCommandResultHandler<CommandSender> handler = new DefaultMinestomCommandResultHandler<>(source -> source, renderer);

        handler.handle(invocation, CommandDispatchResult.success(command, signature));
        handler.handle(invocation, CommandDispatchResult.aborted(command, signature));
        handler.handle(invocation, CommandDispatchResult.noHandler(command, signature));

        assertEquals(1, rendered.get());
    }

}
