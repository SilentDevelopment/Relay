package io.github.silentdevelopment.relay.minestom.text;

import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.Signature;
import io.github.silentdevelopment.relay.text.CommandResponseRenderer;
import io.github.silentdevelopment.relay.text.CommandText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.List;
import java.util.StringJoiner;

public class MinestomCommandResponseRenderer<S> implements CommandResponseRenderer<S, Component> {

    @Override
    public Component renderUnknownCommand(S source) {
        return Component.text("Unknown command.", NamedTextColor.RED);
    }

    @Override
    public Component renderNoHandler(S source) {
        return Component.text("No handler is bound for this command.", NamedTextColor.RED);
    }

    @Override
    public Component renderInvalidUsage(S source, CommandText message, List<String> usages) {
        Component rendered = Component.text("Invalid usage: ", NamedTextColor.RED).append(renderText(message));

        if (usages.isEmpty()) {
            return rendered;
        }

        Component result = rendered.append(Component.newline()).append(Component.text("Valid usages:", NamedTextColor.GRAY));

        for (String usage : usages) {
            result = result.append(Component.newline()).append(Component.text(" - " + usage, NamedTextColor.YELLOW));
        }

        return result;
    }

    @Override
    public Component renderInvalidUsage(S source, CommandText message, String path, Command command) {
        return renderInvalidUsage(source, message, command.signatures().stream().map(signature -> usage(path, signature)).toList());
    }

    @Override
    public Component renderRequirementFailure(S source, CommandText message) {
        return Component.text("Access denied: ", NamedTextColor.RED).append(renderText(message));
    }

    @Override
    public Component renderAbort(S source, CommandText message) {
        return renderText(message);
    }

    @Override
    public Component renderSuggestions(S source, List<String> suggestions) {
        StringJoiner joiner = new StringJoiner(", ");
        suggestions.forEach(joiner::add);
        return Component.text("Suggestions: [" + joiner + "]", NamedTextColor.GRAY);
    }

    protected Component renderText(CommandText text) {
        String value = text.fallback();

        for (int index = 0; index < text.arguments().size(); index++) {
            value = value.replace("{" + index + "}", String.valueOf(text.arguments().get(index)));
        }

        for (var entry : text.placeholders().entrySet()) {
            value = value.replace("{" + entry.getKey() + "}", String.valueOf(entry.getValue()));
        }

        return Component.text(value, NamedTextColor.RED);
    }

    private String usage(String path, Signature signature) {
        if (signature.arguments().isEmpty()) {
            return path;
        }

        return path + " " + signature.usage();
    }

}
