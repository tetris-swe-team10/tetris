package com.team10.tetris.server;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.*;
import com.team10.tetris.net.*;
import com.team10.tetris.server.OnlineProtocol.*;

@Timeout(40)
class DedicatedServerTest {
    @TempDir Path dir;
    private final ExecutorService callbacks = Executors.newSingleThreadExecutor();
    private final List<Client> clients = new ArrayList<>();
    private DedicatedServer server;
    private final class Client {
        final List<NetMessage> messages = new CopyOnWriteArrayList<>();
        final OnlineClient connection;
        Client() {
            connection = OnlineClient.connect("127.0.0.1", server.port(), false, callbacks);
            connection.onMessage(messages::add); clients.add(this);
        }
        <T> T latest(Class<T> type) {
            for (int i = messages.size() - 1; i >= 0; i--) if (type.isInstance(messages.get(i))) return type.cast(messages.get(i));
            return null;
        }
        void send(NetMessage message) { connection.send(message); }
        Registered register(String name) throws Exception {
            send(new Register(UUID.randomUUID(), name));
            await(() -> latest(Registered.class) != null);
            return latest(Registered.class);
        }
    }
    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) fail("Timed out waiting for server event");
            Thread.sleep(10);
        }
    }
    @AfterEach void close() throws Exception {
        for (Client c : clients) c.connection.close();
        if (server != null) server.close();
        callbacks.shutdown(); callbacks.awaitTermination(2, TimeUnit.SECONDS);
    }

    @Test void twoRealClientsUseCodesPlayRankedRematchAndCannotForgeResults() throws Exception {
        server = DedicatedServer.open(0, dir.resolve("accounts.bin"));
        Client a = new Client(), b = new Client();
        a.send(new ListRooms());
        await(() -> a.latest(OnlineProtocol.Error.class) != null);
        assertEquals("AUTH_REQUIRED", a.latest(OnlineProtocol.Error.class).code());
        Registered first = a.register("one"), second = b.register("two");
        a.send(new CreateRoom("ranked", Mode.RANKED, VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL)));
        await(() -> a.latest(RoomState.class) != null);
        String code = a.latest(RoomState.class).room().code();
        assertTrue(code.matches("[A-HJ-NP-Z2-9]{6}"));
        b.send(new JoinRoom(code));
        await(() -> a.latest(RoomState.class).players().size() == 2);
        b.send(new Ready(true));
        await(() -> a.latest(RoomState.class).players().stream().anyMatch(p -> !p.host() && p.ready()));
        a.send(new Start());
        await(() -> a.latest(RoomState.class).room().inGame() && a.latest(RoomState.class).boards().size() == 2);
        b.send(new com.team10.tetris.multi.MultiProtocol.ToppedOut(999999));
        await(() -> b.latest(OnlineProtocol.Error.class) != null);
        assertTrue(a.latest(RoomState.class).results().isEmpty(), "Client result claims cannot end a match");
        for (int i = 0; i < 100 && a.latest(RoomState.class).results().isEmpty(); i++) {
            a.send(new Play(GameCommand.HARD_DROP)); Thread.sleep(30);
        }
        await(() -> !a.latest(RoomState.class).results().isEmpty());
        assertTrue(a.latest(RoomState.class).myLandingCount() > 0, "서버가 착지 횟수를 전송해 공유 화면의 착지음을 유지한다");
        await(() -> a.latest(Profile.class) != null && a.latest(Profile.class).account().rankedGames() == 1);
        assertEquals(984, a.latest(Profile.class).account().rating());
        assertEquals(1016, b.latest(Profile.class).account().rating());
        b.send(new Leaderboard(10));
        await(() -> b.latest(Ranking.class) != null);
        assertEquals("two", b.latest(Ranking.class).rows().get(0).nickname());
        a.send(new Rematch(true));
        Thread.sleep(100);
        assertFalse(a.latest(RoomState.class).room().inGame());
        b.send(new Rematch(true));
        await(() -> a.latest(RoomState.class).room().inGame() && a.latest(RoomState.class).results().isEmpty());
        a.send(new LeaveRoom());
        await(() -> a.latest(LeftRoom.class) != null);
        await(() -> b.latest(RoomState.class).players().size() == 1);
        assertTrue(b.latest(RoomState.class).players().get(0).host());
        assertFalse(server.closed(), "Player departure does not stop the server process");
        b.send(new BuySkin("armin"));
        await(() -> b.latest(Profile.class).account().profile().ownedSkins().contains("armin"));
        b.send(new EquipSkin("armin"));
        await(() -> b.latest(Profile.class).account().profile().equippedSkin().equals("armin"));
        assertEquals(0, b.latest(Profile.class).account().coins());
        Client impostor = new Client();
        impostor.send(new Login(first.id(), "wrong-token"));
        await(() -> impostor.latest(OnlineProtocol.Error.class) != null);
        assertEquals("AUTH_REQUIRED", impostor.latest(OnlineProtocol.Error.class).code());
        for (Client c : clients) c.connection.close();
        server.close();
        server = DedicatedServer.open(0, dir.resolve("accounts.bin"));
        Client restored = new Client(); restored.send(new Login(second.id(), second.token()));
        await(() -> restored.latest(Profile.class) != null);
        assertEquals("armin", restored.latest(Profile.class).account().profile().equippedSkin());
        assertEquals(2, restored.latest(Profile.class).account().rankedGames());
    }

    @Test void missingRoomAndRemotePlaintextAreRejected() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> DedicatedServer.open(
                new InetSocketAddress("0.0.0.0", 0), dir.resolve("a.bin"), false));
        assertThrows(IllegalArgumentException.class, () -> OnlineClient.connect("192.0.2.1", 52012, false, callbacks));
        server = DedicatedServer.open(0, dir.resolve("accounts.bin"));
        Client c = new Client(); c.register("one");
        c.send(new JoinRoom("MISSING"));
        await(() -> c.latest(OnlineProtocol.Error.class) != null);
        assertEquals("ROOM_NOT_FOUND", c.latest(OnlineProtocol.Error.class).code());
    }
}
