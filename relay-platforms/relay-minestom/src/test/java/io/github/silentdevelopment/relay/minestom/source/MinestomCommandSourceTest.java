package io.github.silentdevelopment.relay.minestom.source;

import net.minestom.server.command.CommandManager;
import net.minestom.server.coordinate.Pos;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnvTest
class MinestomCommandSourceTest {

    @Test
    void exposesImmediatePlayerAndStableIdentifier(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));

        MinestomCommandSource source = MinestomCommandSource.of(player);

        assertTrue(source.isPlayer());
        assertFalse(source.isConsole());
        assertEquals(player.getUuid(), source.playerId().orElseThrow());
        assertSame(player, source.player().orElseThrow());
        assertSame(player, source.sender());
    }

    @Test
    void exposesConsoleWithoutPlayerIdentity() {
        var console = new CommandManager().getConsoleSender();

        MinestomCommandSource source = MinestomCommandSource.of(console);

        assertTrue(source.isConsole());
        assertFalse(source.isPlayer());
        assertTrue(source.playerId().isEmpty());
        assertTrue(source.player().isEmpty());
        assertSame(console, source.sender());
    }

}
