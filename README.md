# Relay

Relay is a typed command framework for Java with generic raw dispatch plus native Paper and Minestom integrations.

Relay keeps one platform-neutral command model for:

- typed positional arguments
- subcommands and aliases
- multiple signatures and optional arguments
- flags and value options
- requirements
- handler bindings and typed `CommandContext`
- dynamic suggestions
- structured help and response rendering

## Modules

| Module | Purpose | Java |
| --- | --- | --- |
| `relay-api` | Stable command, invocation, registry, suggestion, help, and rendering contracts | 21 |
| `relay-core` | Default readers, parsers, matcher, registry, invoker, dispatcher, builder, and help implementation | 21 |
| `relay-paper` | Paper registration, contexts, arguments, and Adventure rendering | 25 |
| `relay-minestom` | Native Minestom command-tree compilation, argument adapters, conditions, suggestions, sources, and Adventure rendering | 25 |

`relay-minestom` targets Minestom `2026.07.22-26.2`, whose published runtime requires Java 25. Relay API and core remain Java 21.

## Maven

Generic core:

```xml
<dependency>
    <groupId>io.github.silentdevelopment.relay</groupId>
    <artifactId>relay-core</artifactId>
    <version>1.1.0</version>
</dependency>
```

Minestom:

```xml
<dependency>
    <groupId>io.github.silentdevelopment.relay</groupId>
    <artifactId>relay-minestom</artifactId>
    <version>1.1.0</version>
</dependency>
```

The Minestom dependency is `provided` by `relay-minestom`; the application must already depend on the matching Minestom runtime.

## Generic dispatch architecture

The generic dispatcher keeps Relay's existing grammar, including options appearing anywhere in the remaining token stream:

```text
raw input
    → Relay CommandMatcher
    → CommandInvocation
    → DefaultCommandInvoker
    → requirements, context, handler, result
```

`DefaultCommandInvoker` is the authoritative implementation for requirement checks, handler lookup, typed context construction, abort handling, and dispatch-result construction.

## Native Minestom architecture

Minestom registration compiles Relay definitions before the command is exposed:

```text
Relay definitions
    → platform-neutral registry
    → Minestom representability validation
    → native Minestom commands and syntaxes
    → Minestom parses once
    → Relay-backed native arguments produce typed values once
    → CommandInvocation
    → DefaultCommandInvoker invokes once
```

Native Minestom execution does **not** call Relay's raw `CommandMatcher` or `CommandDispatcher.dispatch(...)`. The generic `dispatch(...)` method remains available only when an application explicitly wants Relay's raw backend.

## Basic Minestom setup

```java
import io.github.silentdevelopment.relay.argument.Argument;
import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.core.argument.ArgumentTypes;
import io.github.silentdevelopment.relay.core.command.builder.CommandBuilder;
import io.github.silentdevelopment.relay.minestom.MinestomRelayCommandManager;
import io.github.silentdevelopment.relay.minestom.source.MinestomCommandSource;
import net.minestom.server.MinecraftServer;

Argument<String> arena = Argument.required("arena", ArgumentTypes.STRING);
Argument<Integer> duration = Argument.optional("duration", ArgumentTypes.INTEGER);

Command rotate = CommandBuilder.<MinestomCommandSource>literal("rotate")
        .alias("r")
        .signature(arena, duration)
        .build();

Command root = CommandBuilder.<MinestomCommandSource>literal("arena")
        .alias("arenas")
        .subcommand(rotate)
        .build();

MinestomRelayCommandManager<MinestomCommandSource> commands = MinestomRelayCommandManager.create(MinecraftServer.getCommandManager());
commands.registerRoot(root);
commands.bind(rotate, context -> {
    String arenaId = context.get(arena);
    Integer seconds = context.has(duration) ? context.get(duration) : 30;
    context.source().sender().sendMessage("Rotating " + arenaId + " for " + seconds + " seconds.");
});
```

The client receives the native tree:

```text
arena
└── rotate
    ├── <arena>
    └── <arena> [duration]
```

It does not receive a single `/arena <arguments...>` greedy fallback.

## Player and console sources

The default source is `MinestomCommandSource`:

```java
MinestomCommandSource source = context.source();

if (source.isPlayer()) {
    UUID playerId = source.playerId().orElseThrow();
    // Resolve long-lived application state by UUID rather than retaining Player.
}

if (source.isConsole()) {
    // Console-specific behavior.
}

source.sender().sendMessage("Immediate response");
```

`sender()` and `player()` are intended for immediate command handling. Persist stable identifiers such as `playerId()` instead of retaining Minestom entity references.

Applications can provide a different source type with `MinestomCommandSourceFactory<S>` through the full `MinestomRelayCommandManager` constructor.

## Positional argument support

Relay's standard types are compiled into native Minestom nodes when their consumption semantics are safe:

- string
- greedy string
- integer
- long
- double
- float
- boolean
- UUID
- duration
- `BigDecimal`
- enums

Relay's parser remains the semantic parser inside the native argument adapter. A value is not parsed by Minestom and then parsed again by Relay.

Required, trailing optional, and terminal greedy arguments are supported. Greedy arguments must remain terminal. Custom argument types require a registered `MinestomArgumentAdapter<T>` whose native token consumption matches the Relay argument.

## Dynamic suggestions

Existing `SuggestionProvider<S>` implementations continue to work. Native integrations can use `ResolvedSuggestionProvider<S>` when completion depends on already parsed values, the resolved path, options, or option values:

```java
Argument<String> world = Argument.required("world", ArgumentTypes.STRING);
Argument<String> arena = Argument.required("arena", ArgumentTypes.STRING);

ResolvedSuggestionProvider<MinestomCommandSource> arenas = context -> {
    String worldId = context.get(world);
    return arenaService.namesIn(worldId);
};

Command join = CommandBuilder.<MinestomCommandSource>literal("join")
        .signature(world, arena)
        .suggest(arena, arenas)
        .build();
```

The resolved suggestion context contains:

- source
- resolved command path
- candidate signature
- current argument
- already parsed positional values
- full partial input and current token
- present options
- parsed option values

The Minestom adapter does not invoke the full raw matcher to calculate suggestions.

## Requirements

```java
Command secure = CommandBuilder.<MinestomCommandSource>literal("secure")
        .noArgs()
        .requirement(new PredicateCommandRequirement<>(source -> source.isConsole(), "Console only."))
        .build();
```

Requirements are mapped to Minestom command conditions so inaccessible commands are normally omitted from the sender's command tree and suggestions. `DefaultCommandInvoker` evaluates the same requirements again immediately before the handler executes. This authoritative recheck is intentional and protects against dynamic permission changes, stale client trees, and malicious packets.

## Options on Minestom

Relay's generic backend permits options anywhere. Minestom syntax is positional, so the adapter keeps option representability as a platform policy rather than weakening Relay's generic grammar.

```java
MinestomCommandConfiguration configuration = new MinestomCommandConfiguration(MinestomOptionCompilationPolicy.REQUIRE_TRAILING);
MinestomRelayCommandManager<MinestomCommandSource> commands = MinestomRelayCommandManager.create(MinecraftServer.getCommandManager(), configuration);
```

Policies:

- `REQUIRE_TRAILING` — default. Positional arguments stay native; options are accepted only after all positional arguments.
- `GREEDY_OPTIONS_TAIL` — explicit name for the same trailing-tail representation.
- `GENERATE_SAFE_PERMUTATIONS` — generates bounded native syntaxes for safe option placements. The configuration limit prevents command-tree explosion.
- `REJECT_OPTIONS` — rejects every Relay command that declares options.

Under the default policy:

```text
/arena rotate lobby 30 --silent --reason maintenance   valid
/arena rotate --silent lobby 30                        not representable natively
```

Flags and value options receive native completion. Duplicate options, unknown options, missing values, invalid values, and trailing input after `--` are rejected. A greedy positional argument cannot be followed by a trailing options tail.

## Representability diagnostics

A definition can be valid Relay grammar but invalid native Minestom grammar. Registration fails before the command is exposed, with a diagnostic identifying the command path and correction.

Examples include:

- no adapter for an argument type
- Relay/native greedy-consumption mismatch
- a non-terminal greedy argument
- options rejected by the configured policy
- a trailing-options tail after a greedy positional argument
- duplicate root, child, alias, or option literals
- generated option permutations exceeding the configured bound
- signatures Minestom cannot distinguish

For example, these unrestricted string-like signatures are ambiguous natively:

```text
inspect <player>
inspect <arena>
```

Use distinguishing literals:

```text
inspect player <player>
inspect arena <arena>
```

Relay core does not reject the original definitions because its raw matcher, or another backend, may support them.

## Help and response rendering

`MinestomCommandResponseRenderer` renders invalid usage, requirement failures, missing handlers, abort messages, and suggestions as Adventure components. `DefaultMinestomCommandResultHandler` sends those components to the immediate sender and intentionally does not render successful results; handlers own successful application responses.

Structured help can be rendered with `MinestomCommandHelpRenderer`:

```java
DefaultCommandHelpProvider<MinestomCommandSource> helpProvider = new DefaultCommandHelpProvider<>();
MinestomCommandHelpRenderer helpRenderer = new MinestomCommandHelpRenderer();

var entries = helpProvider.build(source, root, "arena");
source.sender().sendMessage(helpRenderer.renderAll(entries));
```

Both response and result handling are replaceable through the full manager constructor.

## Compatibility

Relay `1.1.0` preserves existing command definitions, builders, handlers, `CommandContext`, Paper integration, raw dispatch, and options-anywhere behavior. The new registry and invocation contracts separate matching from execution without changing existing consumer authoring APIs.
