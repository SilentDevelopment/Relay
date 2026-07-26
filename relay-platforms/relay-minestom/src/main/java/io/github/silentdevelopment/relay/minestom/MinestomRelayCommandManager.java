package io.github.silentdevelopment.relay.minestom;

import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.CommandDefinition;
import io.github.silentdevelopment.relay.command.CommandHandler;
import io.github.silentdevelopment.relay.core.argument.reader.DefaultArgumentReaderFactory;
import io.github.silentdevelopment.relay.core.dispatch.DefaultCommandDispatcher;
import io.github.silentdevelopment.relay.core.invocation.DefaultCommandInvoker;
import io.github.silentdevelopment.relay.core.match.DefaultCommandMatcher;
import io.github.silentdevelopment.relay.core.registry.DefaultCommandRegistry;
import io.github.silentdevelopment.relay.core.requirement.DefaultCommandAccessResolver;
import io.github.silentdevelopment.relay.dispatch.CommandDispatchResult;
import io.github.silentdevelopment.relay.dispatch.CommandDispatcher;
import io.github.silentdevelopment.relay.invocation.CommandInvoker;
import io.github.silentdevelopment.relay.minestom.argument.DefaultMinestomArgumentAdapterRegistry;
import io.github.silentdevelopment.relay.minestom.argument.MinestomArgumentAdapterRegistry;
import io.github.silentdevelopment.relay.minestom.compile.MinestomCommandCompiler;
import io.github.silentdevelopment.relay.minestom.source.MinestomCommandSource;
import io.github.silentdevelopment.relay.minestom.source.MinestomCommandSourceFactory;
import io.github.silentdevelopment.relay.minestom.text.DefaultMinestomCommandResultHandler;
import io.github.silentdevelopment.relay.minestom.text.MinestomCommandResponseRenderer;
import io.github.silentdevelopment.relay.minestom.text.MinestomCommandResultHandler;
import io.github.silentdevelopment.relay.registry.CommandRegistry;
import io.github.silentdevelopment.relay.requirement.CommandAccessResolver;
import net.minestom.server.command.CommandManager;

import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class MinestomRelayCommandManager<S> implements CommandDispatcher<S> {

    private final CommandManager nativeManager;
    private final CommandRegistry<S> registry;
    private final CommandInvoker<S> invoker;
    private final CommandAccessResolver<S> accessResolver;
    private final DefaultCommandDispatcher<S> rawDispatcher;
    private final MinestomCommandCompiler<S> compiler;
    private final Map<Command, net.minestom.server.command.builder.Command> nativeCommands = new IdentityHashMap<>();

    public MinestomRelayCommandManager(CommandManager nativeManager, CommandRegistry<S> registry, CommandInvoker<S> invoker, CommandAccessResolver<S> accessResolver, MinestomCommandSourceFactory<S> sourceFactory, MinestomArgumentAdapterRegistry adapterRegistry, MinestomCommandConfiguration configuration, MinestomCommandResultHandler<S> resultHandler) {
        this.nativeManager = Objects.requireNonNull(nativeManager, "nativeManager");
        this.registry = Objects.requireNonNull(registry, "registry");
        this.invoker = Objects.requireNonNull(invoker, "invoker");
        this.accessResolver = Objects.requireNonNull(accessResolver, "accessResolver");
        this.rawDispatcher = new DefaultCommandDispatcher<>(new DefaultCommandMatcher(), new DefaultArgumentReaderFactory(), registry, invoker);
        this.compiler = new MinestomCommandCompiler<>(invoker, accessResolver, Objects.requireNonNull(sourceFactory, "sourceFactory"), Objects.requireNonNull(adapterRegistry, "adapterRegistry"), Objects.requireNonNull(configuration, "configuration"), Objects.requireNonNull(resultHandler, "resultHandler"));
    }

    public static MinestomRelayCommandManager<MinestomCommandSource> create(CommandManager nativeManager) {
        return create(nativeManager, MinestomCommandConfiguration.defaults());
    }

    public static MinestomRelayCommandManager<MinestomCommandSource> create(CommandManager nativeManager, MinestomCommandConfiguration configuration) {
        DefaultCommandRegistry<MinestomCommandSource> registry = new DefaultCommandRegistry<>();
        DefaultCommandAccessResolver<MinestomCommandSource> accessResolver = new DefaultCommandAccessResolver<>();
        DefaultCommandInvoker<MinestomCommandSource> invoker = new DefaultCommandInvoker<>(registry, accessResolver);
        MinestomCommandResponseRenderer<MinestomCommandSource> renderer = new MinestomCommandResponseRenderer<>();
        DefaultMinestomCommandResultHandler<MinestomCommandSource> resultHandler = new DefaultMinestomCommandResultHandler<>(MinestomCommandSource::sender, renderer);
        return new MinestomRelayCommandManager<>(nativeManager, registry, invoker, accessResolver, MinestomCommandSource::of, new DefaultMinestomArgumentAdapterRegistry(), configuration, resultHandler);
    }

    @Override
    public void registerRoot(Command command) {
        registerCompiled(command, this.compiler.compile(command));
    }

    public void register(CommandDefinition<S> definition) {
        Objects.requireNonNull(definition, "definition");
        Command root = definition.command();
        net.minestom.server.command.builder.Command nativeCommand = this.compiler.compile(root);
        ensureNativeLiteralsAvailable(root);
        definition.bind(this);
        this.registry.registerRoot(root);
        this.nativeManager.register(nativeCommand);
        this.nativeCommands.put(root, nativeCommand);
    }

    public void registerAll(Collection<? extends CommandDefinition<S>> definitions) {
        Objects.requireNonNull(definitions, "definitions");

        for (CommandDefinition<S> definition : definitions) {
            register(definition);
        }
    }

    @Override
    public void bind(Command command, CommandHandler<S> handler) {
        this.registry.bind(command, handler);
    }

    public void register(Command command, CommandHandler<S> handler) {
        Objects.requireNonNull(handler, "handler");
        net.minestom.server.command.builder.Command nativeCommand = this.compiler.compile(command);
        ensureNativeLiteralsAvailable(command);
        this.registry.bind(command, handler);
        this.registry.registerRoot(command);
        this.nativeManager.register(nativeCommand);
        this.nativeCommands.put(command, nativeCommand);
    }

    @Override
    public CommandDispatchResult dispatch(S source, String label, String arguments) {
        return this.rawDispatcher.dispatch(source, label, arguments);
    }

    public Optional<net.minestom.server.command.builder.Command> nativeCommand(Command root) {
        return Optional.ofNullable(this.nativeCommands.get(Objects.requireNonNull(root, "root")));
    }

    public CommandManager nativeManager() {
        return this.nativeManager;
    }

    public CommandRegistry<S> registry() {
        return this.registry;
    }

    public CommandInvoker<S> invoker() {
        return this.invoker;
    }

    public CommandAccessResolver<S> accessResolver() {
        return this.accessResolver;
    }

    public MinestomCommandCompiler<S> compiler() {
        return this.compiler;
    }

    private void registerCompiled(Command command, net.minestom.server.command.builder.Command nativeCommand) {
        ensureNativeLiteralsAvailable(command);
        this.registry.registerRoot(command);
        this.nativeManager.register(nativeCommand);
        this.nativeCommands.put(command, nativeCommand);
    }

    private void ensureNativeLiteralsAvailable(Command command) {
        ensureNativeLiteralAvailable(command.name());

        for (String alias : command.aliases()) {
            ensureNativeLiteralAvailable(alias);
        }
    }

    private void ensureNativeLiteralAvailable(String literal) {
        if (this.nativeManager.commandExists(literal)) {
            throw new IllegalStateException("A native Minestom command is already registered for root literal: " + literal);
        }
    }

}
