package io.github.silentdevelopment.relay.minestom.text;

import io.github.silentdevelopment.relay.text.help.CommandHelpEntry;
import io.github.silentdevelopment.relay.text.help.CommandHelpOption;
import io.github.silentdevelopment.relay.text.help.CommandHelpRenderer;
import io.github.silentdevelopment.relay.text.help.CommandHelpUsage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.List;
import java.util.Objects;

public final class MinestomCommandHelpRenderer implements CommandHelpRenderer<Component> {

    @Override
    public Component render(CommandHelpEntry entry) {
        Objects.requireNonNull(entry, "entry");
        Component result = Component.text(entry.path(), NamedTextColor.GOLD);

        if (!entry.description().isBlank()) {
            result = result.append(Component.text(" — " + entry.description(), NamedTextColor.GRAY));
        }

        for (CommandHelpUsage usage : entry.usages()) {
            result = result.append(Component.newline()).append(Component.text("  " + usage.usage(), NamedTextColor.YELLOW));

            if (!usage.description().isBlank() && !usage.description().equals(entry.description())) {
                result = result.append(Component.text(" — " + usage.description(), NamedTextColor.GRAY));
            }
        }

        for (CommandHelpOption option : entry.options()) {
            result = result.append(Component.newline()).append(Component.text("  " + option.usage(), NamedTextColor.AQUA));

            if (!option.aliases().isEmpty()) {
                result = result.append(Component.text(" aliases: " + String.join(", ", option.aliases()), NamedTextColor.DARK_GRAY));
            }

            if (!option.description().isBlank()) {
                result = result.append(Component.text(" — " + option.description(), NamedTextColor.GRAY));
            }
        }

        if (!entry.subcommands().isEmpty()) {
            result = result.append(Component.newline()).append(Component.text("  Subcommands: " + String.join(", ", entry.subcommands()), NamedTextColor.GRAY));
        }

        return result;
    }

    @Override
    public Component renderAll(List<CommandHelpEntry> entries) {
        Objects.requireNonNull(entries, "entries");
        Component result = Component.empty();

        for (int index = 0; index < entries.size(); index++) {
            if (index > 0) {
                result = result.append(Component.newline()).append(Component.newline());
            }

            result = result.append(render(entries.get(index)));
        }

        return result;
    }

}
