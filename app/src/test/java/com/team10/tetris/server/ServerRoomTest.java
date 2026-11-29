package com.team10.tetris.server;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.*;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.server.OnlineProtocol.*;

class ServerRoomTest {
    @TempDir Path dir;

    @Test void authoritativeMatchRequiresReadyAndUnanimousRematch() throws Exception {
        var accounts = new AccountRepository(dir.resolve("accounts.bin"));
        UUID a = accounts.register(UUID.randomUUID(), "one").id();
        UUID b = accounts.register(UUID.randomUUID(), "two").id();
        List<NetMessage> first = new ArrayList<>(), second = new ArrayList<>();
        var room = new ServerRoom("ABCDEF", "test", Mode.RANKED,
                VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), accounts);
        room.join(a, first::add); room.join(b, second::add);
        assertThrows(IllegalStateException.class, () -> room.start(a));
        assertThrows(IllegalStateException.class, () -> room.start(b));
        room.ready(b, true); room.start(a);
        assertTrue(room.info().inGame());
        for (int i = 0; i < 100 && room.info().inGame(); i++) room.play(a, GameCommand.HARD_DROP);
        assertFalse(room.info().inGame());
        assertEquals(984, accounts.get(a).rating());
        assertEquals(1016, accounts.get(b).rating());
        assertEquals(1, accounts.get(b).rankedGames());
        room.advance(1000);
        assertEquals(1, accounts.get(b).rankedGames(), "The same result is not recorded twice");
        room.rematch(a, true);
        assertFalse(room.info().inGame());
        room.rematch(b, true);
        assertTrue(room.info().inGame());
    }

    @Test void serverSurvivesOwnerLeavingAndTimeLimitedScoresAreFinal() throws Exception {
        var accounts = new AccountRepository(dir.resolve("accounts.bin"));
        UUID a = accounts.register(UUID.randomUUID(), "one").id();
        UUID b = accounts.register(UUID.randomUUID(), "two").id();
        UUID c = accounts.register(UUID.randomUUID(), "three").id();
        var room = new ServerRoom("ABCDEF", "test", Mode.FRIENDLY,
                new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 1), accounts);
        List<NetMessage> messages = new ArrayList<>();
        room.join(a, messages::add); room.join(b, messages::add); room.join(c, messages::add);
        room.leave(a);
        assertEquals(2, room.info().players());
        room.ready(c, true); room.start(b);
        room.play(b, GameCommand.HARD_DROP);
        room.advance(1000);
        assertFalse(room.info().inGame());
        assertEquals(1000, accounts.get(b).rating());
        assertTrue(accounts.get(b).coins() > 0);
        assertTrue(messages.stream().filter(RoomState.class::isInstance).map(RoomState.class::cast)
                .anyMatch(state -> !state.results().isEmpty()));
    }

    @Test void failedResultSaveBlocksRematchAndRetriesBeforeChangingMmr() throws Exception {
        Path file = dir.resolve("accounts.bin");
        var accounts = new AccountRepository(file);
        UUID a = accounts.register(UUID.randomUUID(), "one").id();
        UUID b = accounts.register(UUID.randomUUID(), "two").id();
        var room = new ServerRoom("ABCDEF", "test", Mode.RANKED,
                VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), accounts);
        room.join(a, message -> {}); room.join(b, message -> {});
        room.ready(b, true); room.start(a);
        java.nio.file.Files.delete(file); java.nio.file.Files.createDirectory(file);
        Path blocker = file.resolve("blocker"); java.nio.file.Files.writeString(blocker, "keep");
        for (int i = 0; i < 100 && room.info().inGame(); i++) room.play(a, GameCommand.HARD_DROP);
        assertEquals(1000, accounts.get(a).rating());
        assertThrows(IllegalStateException.class, () -> room.rematch(a, true));
        assertThrows(RequestFailure.class, () -> room.start(a));
        assertThrows(RequestFailure.class, () -> room.join(UUID.randomUUID(), message -> {}));
        java.nio.file.Files.delete(blocker); java.nio.file.Files.delete(file);
        room.advance(50);
        assertEquals(984, accounts.get(a).rating());
        assertEquals(1016, accounts.get(b).rating());
        room.rematch(a, true); room.rematch(b, true);
        assertTrue(room.info().inGame());
    }
}
