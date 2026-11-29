package com.team10.tetris.server;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.*;
import com.team10.tetris.multi.RoomChat;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.server.OnlineProtocol.*;

@Timeout(30)
class DedicatedServerChatTest {
    @TempDir Path dir;
    @Test void realSocketsIsolateRoomsAndKeepChatWhilePlaying() throws Exception {
        ExecutorService callbacks = Executors.newSingleThreadExecutor();
        List<OnlineClient> connections = new ArrayList<>();
        try (var server = DedicatedServer.open(0, dir.resolve("accounts.bin"))) {
            class Client {
                final OnlineClient connection = OnlineClient.connect("127.0.0.1", server.port(), false, callbacks);
                final List<NetMessage> messages = new CopyOnWriteArrayList<>();
                volatile List<RoomChat.Event> chat = List.of();
                volatile RoomChat.Failure failure;
                Client() {
                    connections.add(connection); connection.onMessage(messages::add);
                    connection.chat().setOnUpdate(() -> { chat = connection.chat().entries(); failure = connection.chat().failure().orElse(null); });
                }
                <T> T last(Class<T> type) {
                    for (int i = messages.size() - 1; i >= 0; i--) if (type.isInstance(messages.get(i))) return type.cast(messages.get(i));
                    return null;
                }
                void send(NetMessage message) { connection.send(message); }
                void register(String name) throws Exception { send(new Register(UUID.randomUUID(), name)); await(() -> last(Registered.class) != null); }
            }
            Client a = new Client(), b = new Client(), c = new Client();
            a.send(new RoomChat.Send("unauthenticated", null));
            await(() -> a.last(OnlineProtocol.Error.class) != null);
            assertEquals("AUTH_REQUIRED", a.last(OnlineProtocol.Error.class).code());
            a.register("first"); b.register("second"); c.register("third");
            var config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
            a.send(new CreateRoom("one", Mode.FRIENDLY, config));
            c.send(new CreateRoom("two", Mode.FRIENDLY, config));
            await(() -> a.last(RoomState.class) != null && c.last(RoomState.class) != null);
            b.send(new JoinRoom(a.last(RoomState.class).room().code()));
            await(() -> a.last(RoomState.class).players().size() == 2);
            a.connection.chat().sendText(" 안\n녕 ");
            await(() -> a.chat.size() == 1 && b.chat.size() == 1);
            long firstSent = System.nanoTime();
            assertEquals("안녕", b.chat.get(0).text());
            assertEquals("first", b.chat.get(0).nickname());
            assertEquals(a.last(RoomState.class).myId(), b.chat.get(0).senderId());
            a.connection.chat().sendEmoji("FIRE");
            await(() -> a.failure != null);
            assertEquals("CHAT_TOO_FAST", a.failure.code());
            callbacks.submit(() -> b.connection.chat().setMuted(true)).get(3, TimeUnit.SECONDS);
            b.connection.chat().sendEmoji("SMILE");
            await(() -> a.chat.size() == 2 && b.chat.size() == 2);
            long secondSent = System.nanoTime();
            assertEquals("laugh", b.chat.get(1).emoji(), "Own echo remains visible while muted");
            c.connection.chat().sendText("private room"); await(() -> c.chat.size() == 1);
            assertEquals(2, a.chat.size());
            a.send(new RoomChat.Event(100, b.last(RoomState.class).myId(), "forged", "fake", null));
            await(() -> a.last(OnlineProtocol.Error.class).code().equals("INVALID_REQUEST"));
            b.send(new Ready(true)); await(() -> a.last(RoomState.class).players().stream().anyMatch(p -> !p.host() && p.ready()));
            a.send(new Start()); await(() -> a.last(RoomState.class).room().inGame());
            // 실제 서버 단조 시계의 1초 제한이 지난 뒤 게임 중에도 같은 채팅 통로를 쓴다.
            await(() -> System.nanoTime() - firstSent > 1_100_000_000L);
            a.connection.onMessage(a.messages::add);
            a.connection.chat().sendText("during game"); await(() -> a.chat.size() == 3);
            assertEquals(2, b.chat.size(), "Muted peer chat is not recorded");
            assertEquals(1, c.chat.size(), "No cross-room chat");
            a.send(new LeaveRoom()); await(() -> a.last(LeftRoom.class) != null);
            assertTrue(a.chat.isEmpty(), "Leaving clears old room history");
            await(() -> System.nanoTime() - secondSent > 1_100_000_000L);
            b.connection.chat().sendText("after match"); await(() -> b.chat.size() == 3);
            assertTrue(a.chat.isEmpty()); assertEquals(1, c.chat.size());
        } finally {
            connections.forEach(OnlineClient::close); callbacks.shutdown(); callbacks.awaitTermination(3, TimeUnit.SECONDS);
        }
    }
    private static void await(BooleanSupplier ready) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (!ready.getAsBoolean()) { if (System.nanoTime() > until) fail("Chat server event timed out"); Thread.sleep(10); }
    }
}
