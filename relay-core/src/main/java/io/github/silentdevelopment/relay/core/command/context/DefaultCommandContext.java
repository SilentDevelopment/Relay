package io.github.silentdevelopment.relay.core.command.context;

import io.github.silentdevelopment.relay.argument.Argument;
import io.github.silentdevelopment.relay.command.Command;
import io.github.silentdevelopment.relay.command.Signature;
import io.github.silentdevelopment.relay.command.context.CommandContext;
import io.github.silentdevelopment.relay.command.option.CommandFlag;
import io.github.silentdevelopment.relay.command.option.CommandOption;
import io.github.silentdevelopment.relay.command.option.ValueCommandOption;
import io.github.silentdevelopment.relay.invocation.CommandInvocation;
import io.github.silentdevelopment.relay.match.CommandMatch;
import io.github.silentdevelopment.relay.text.CommandText;

import java.util.Objects;
import java.util.Optional;

public final class DefaultCommandContext<S> implements CommandContext<S> {

    private final CommandInvocation<S> invocation;
    private final ExecutionState executionState;

    public DefaultCommandContext(CommandInvocation<S> invocation) {
        this.invocation = Objects.requireNonNull(invocation, "invocation");
        this.executionState = new ExecutionState();
    }

    public DefaultCommandContext(S source, String label, String rawInput, CommandMatch match) {
        this(new CommandInvocation<>(source, label, rawInput, match.getPath(), match.getCommand(), match.getSignature(), match.getValues(), match.getOptions(), match.getOptionValues()));
    }

    @Override
    public S source() {
        return this.invocation.source();
    }

    @Override
    public String label() {
        return this.invocation.label();
    }

    @Override
    public String rawInput() {
        return this.invocation.rawInput();
    }

    @Override
    public Command command() {
        return this.invocation.command();
    }

    @Override
    public Signature signature() {
        return this.invocation.signature();
    }

    @Override
    public boolean has(Argument<?> argument) {
        return this.invocation.has(argument);
    }

    @Override
    public <T> T get(Argument<T> argument) {
        return this.invocation.get(argument);
    }

    @Override
    public boolean hasFlag(CommandFlag flag) {
        return this.invocation.hasOption(flag);
    }

    @Override
    public boolean hasOption(CommandOption option) {
        return this.invocation.hasOption(option);
    }

    @Override
    public <T> T getOptionValue(ValueCommandOption<T> option) {
        return this.invocation.getOptionValue(option);
    }

    @Override
    public boolean abort() {
        return this.executionState.abort();
    }

    @Override
    public boolean abortIf(boolean condition) {
        return this.executionState.abortIf(condition);
    }

    @Override
    public boolean abort(CommandText message) {
        return this.executionState.abort(message);
    }

    @Override
    public boolean abortIf(boolean condition, CommandText message) {
        return this.executionState.abortIf(condition, message);
    }

    @Override
    public boolean isAborted() {
        return this.executionState.isAborted();
    }

    public Optional<CommandText> abortMessage() {
        return this.executionState.abortMessage();
    }

    private static final class ExecutionState {

        private boolean aborted;
        private CommandText abortMessage;

        private boolean abort() {
            this.aborted = true;
            return true;
        }

        private boolean abortIf(boolean condition) {
            if (!condition) {
                return false;
            }

            return abort();
        }

        private boolean abort(CommandText message) {
            this.aborted = true;

            if (this.abortMessage == null) {
                this.abortMessage = Objects.requireNonNull(message, "message");
            }

            return true;
        }

        private boolean abortIf(boolean condition, CommandText message) {
            if (!condition) {
                return false;
            }

            return abort(message);
        }

        private boolean isAborted() {
            return this.aborted;
        }

        private Optional<CommandText> abortMessage() {
            return Optional.ofNullable(this.abortMessage);
        }

    }

}
