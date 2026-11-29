package com.team10.tetris.net;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;

/** localhost에서 실제 소켓으로 접속·송수신·끊김을 확인한다. (P-10 접속 과정 자동 테스트) */
@Timeout(20)
class SocketConnectionChannelTest {

    private static final long WAIT_MS = 5_000;

    private record Text(String value) implements NetMessage { }

    private record StartGame(VersusConfig config) implements NetMessage { }

    /** 허용 목록에 없는 타입(java.net.URI)을 담은 메시지. */
    private record Forbidden(Object payload) implements NetMessage { }

    /** 같은 객체를 바꿔 다시 보내는 상황을 만들기 위한 가변 메시지. */
    private static final class Counter implements NetMessage {
        int value;
    }

    /** FX 스레드 대신 콜백을 하나씩 실행하는 단일 스레드. */
    private ExecutorService ui;
    private final List<SocketConnectionChannel> opened = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ui = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "test-ui");
            thread.setDaemon(true);
            return thread;
        });
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        opened.forEach(SocketConnectionChannel::close);
        ui.shutdown();
        ui.awaitTermination(2, TimeUnit.SECONDS);
    }

    private SocketConnectionChannel server() throws IOException {
        SocketConnectionChannel channel = SocketConnectionChannel.listen(0, ui);
        opened.add(channel);
        return channel;
    }

    private SocketConnectionChannel client(int port) {
        SocketConnectionChannel channel = SocketConnectionChannel.connect("127.0.0.1", port, 2_000, ui);
        opened.add(channel);
        return channel;
    }

    @Test void dedicatedClientToleratesMoreThan32QueuedMessagesButStillHasABound() throws Exception {
        try (ServerSocket waiting = new ServerSocket(0)) {
            var channel = SocketConnectionChannel.connectDedicated("127.0.0.1", waiting.getLocalPort(), 2000, false, ui);
            opened.add(channel);
            // 서버 인사 없이 쓰기 스레드가 시작되지 않는 동안에도 큐 제한을 적용한다.
            for (int i = 0; i < 64; i++) channel.send(new Text("queued"));
            assertNotEquals(ConnectionState.DISCONNECTED, channel.state());
            for (int i = 64; i < 1025; i++) channel.send(new Text("queued"));
            assertEquals(ConnectionState.DISCONNECTED, channel.state());
        }
    }

    @Test void dedicatedServerStillClosesASlowPeersQueueAt32() throws Exception {
        try (ServerSocket waiting = new ServerSocket(0);
                var peer = new java.net.Socket("127.0.0.1", waiting.getLocalPort())) {
            var channel = SocketConnectionChannel.acceptedDedicated(waiting.accept(), ui);
            opened.add(channel);
            for (int i = 0; i < 33; i++) channel.send(new Text("queued"));
            assertEquals(ConnectionState.DISCONNECTED, channel.state());
        }
    }

    /** 연결된 서버·클라이언트 한 쌍. [0]=서버, [1]=클라이언트 */
    private SocketConnectionChannel[] connectedPair() throws Exception {
        SocketConnectionChannel server = server();
        SocketConnectionChannel client = client(server.localPort());
        awaitState(server, ConnectionState.CONNECTED);
        awaitState(client, ConnectionState.CONNECTED);
        return new SocketConnectionChannel[] {server, client};
    }

    @Test
    void aStrayConnectionDoesNotKeepTheRealOpponentOut() throws Exception {
        SocketConnectionChannel server = server();
        try (java.net.Socket stray = new java.net.Socket("127.0.0.1", server.localPort())) {
            stray.getOutputStream().write(new byte[] {1, 2, 3, 4, 5, 6});
        }
        SocketConnectionChannel client = client(server.localPort());
        awaitState(server, ConnectionState.CONNECTED);
        awaitState(client, ConnectionState.CONNECTED);
    }

    @Test
    void anOversizedMessageDisconnects() throws Exception {
        SocketConnectionChannel[] pair = connectedPair();
        pair[1].send(new Text("x".repeat(2_000_000)));
        awaitState(pair[0], ConnectionState.DISCONNECTED);
    }

    /** 정상 크기의 메시지 하나(약 11KB, 참조 약 1000개). */
    private record Bulk(java.util.List<String> items) implements NetMessage { }

    /** 수신 한도는 메시지 하나마다 적용된다: 정상 메시지 여러 개의 합계가 한도(1MB·참조 10만)를 넘어도 연결이 유지된다. */
    @Test
    void manyNormalMessagesWhoseTotalExceedsTheLimitsKeepTheConnection() throws Exception {
        SocketConnectionChannel[] pair = connectedPair();
        BlockingQueue<NetMessage> atServer = new LinkedBlockingQueue<>();
        pair[0].setOnMessage(atServer::add);
        int count = 300; // 합계 약 3MB, 참조 약 30만 개
        for (int i = 0; i < count; i++) {
            java.util.List<String> items = new ArrayList<>();
            for (int k = 0; k < 1_000; k++) items.add("m" + i + "-" + k);
            pair[1].send(new Bulk(items));
        }
        for (int i = 0; i < count; i++) {
            Bulk bulk = (Bulk) next(atServer);
            assertEquals("m" + i + "-0", bulk.items().get(0));
        }
        assertEquals(ConnectionState.CONNECTED, pair[0].state(), "누적 합계 때문에 끊기면 안 된다");
        assertEquals(ConnectionState.CONNECTED, pair[1].state());
    }

    /** 한 메시지가 참조 한도를 넘으면 여전히 끊는다. */
    @Test
    void aSingleMessageWithTooManyReferencesStillDisconnects() throws Exception {
        SocketConnectionChannel[] pair = connectedPair();
        java.util.List<String> items = new ArrayList<>();
        for (int k = 0; k < 150_000; k++) items.add("r" + k);
        pair[1].send(new Bulk(items));
        awaitState(pair[0], ConnectionState.DISCONNECTED);
    }

    private static void await(BooleanSupplier condition, String description) throws InterruptedException {
        long deadline = System.currentTimeMillis() + WAIT_MS;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) fail("시간 안에 확인되지 않음: " + description);
            Thread.sleep(10);
        }
    }

    private static void awaitState(ConnectionChannel channel, ConnectionState expected) throws InterruptedException {
        await(() -> channel.state() == expected, expected + " 상태");
    }

    private static NetMessage next(BlockingQueue<NetMessage> received) throws InterruptedException {
        NetMessage message = received.poll(WAIT_MS, TimeUnit.MILLISECONDS);
        assertNotNull(message, "메시지가 도착하지 않음");
        return message;
    }

    private static GameSnapshot playedSnapshot() {
        GameEngine engine = new GameEngine(new GameConfig(GameMode.ITEM, Difficulty.NORMAL));
        engine.moveLeft();
        engine.hardDrop();
        engine.moveRight();
        return engine.snapshot();
    }

    @Test
    void serverWaitsAsConnectingAndOpensRequestedPort() throws Exception {
        SocketConnectionChannel server = server();
        assertEquals(ConnectionState.CONNECTING, server.state());
        assertTrue(server.localPort() > 0);
        assertEquals(-1, server.latencyMs());
    }

    @Test
    void connectsAndDeliversMessagesInOrderBothWays() throws Exception {
        SocketConnectionChannel[] pair = connectedPair();
        BlockingQueue<NetMessage> atServer = new LinkedBlockingQueue<>();
        BlockingQueue<NetMessage> atClient = new LinkedBlockingQueue<>();
        pair[0].setOnMessage(atServer::add);
        pair[1].setOnMessage(atClient::add);

        for (int i = 0; i < 50; i++) {
            pair[0].send(new Text("s" + i));
            pair[1].send(new Text("c" + i));
        }
        for (int i = 0; i < 50; i++) {
            assertEquals(new Text("c" + i), next(atServer));
            assertEquals(new Text("s" + i), next(atClient));
        }
    }

    @Test
    void stateChangesAreReportedThroughCallback() throws Exception {
        List<ConnectionState> serverStates = new CopyOnWriteArrayList<>();
        SocketConnectionChannel server = server();
        server.setOnStateChanged(serverStates::add);
        SocketConnectionChannel client = client(server.localPort());

        await(() -> serverStates.contains(ConnectionState.CONNECTED), "서버 CONNECTED 콜백");
        client.close();
        await(() -> serverStates.contains(ConnectionState.DISCONNECTED), "서버 DISCONNECTED 콜백");
        assertEquals(List.of(ConnectionState.CONNECTED, ConnectionState.DISCONNECTED), serverStates);
    }

    @Test
    void messagesSentBeforeConnectionAreDeliveredAfterConnecting() throws Exception {
        SocketConnectionChannel server = server();
        server.send(new Text("early"));
        SocketConnectionChannel client = client(server.localPort());
        BlockingQueue<NetMessage> atClient = new LinkedBlockingQueue<>();
        client.setOnMessage(atClient::add);

        assertEquals(new Text("early"), next(atClient));
    }

    @Test
    void messagesArrivingWithoutHandlerAreKeptInOrder() throws Exception {
        SocketConnectionChannel[] pair = connectedPair();
        pair[0].send(new Text("1"));
        pair[0].send(new Text("2"));
        pair[0].send(new Text("3"));
        await(() -> pair[1].bufferedMessageCount() == 3, "핸들러 없이 3개 보관");

        BlockingQueue<NetMessage> atClient = new LinkedBlockingQueue<>();
        pair[1].setOnMessage(atClient::add);
        assertEquals(new Text("1"), next(atClient));
        assertEquals(new Text("2"), next(atClient));
        assertEquals(new Text("3"), next(atClient));
    }

    @Test
    void handlerInstalledDuringStartReceivesFirstBoardState() throws Exception {
        SocketConnectionChannel[] pair = connectedPair();
        SocketConnectionChannel client = pair[1];
        List<NetMessage> lobbyReceived = new CopyOnWriteArrayList<>();
        BlockingQueue<NetMessage> gameReceived = new LinkedBlockingQueue<>();
        P2pGameLauncher launcher = (channel, role, config, exit) -> channel.setOnMessage(gameReceived::add);
        P2pGameLauncher.Exit exit = new P2pGameLauncher.Exit() {
            @Override public void returnToLobby() { }
            @Override public void returnToP2pStart() { }
        };
        client.setOnMessage(message -> {
            lobbyReceived.add(message);
            if (message instanceof StartGame start) launcher.start(client, P2pRole.CLIENT, start.config(), exit);
        });

        VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
        pair[0].send(new StartGame(config));
        pair[0].send(new BoardStateMessage(1, playedSnapshot()));

        assertInstanceOf(BoardStateMessage.class, next(gameReceived));
        assertEquals(List.of(new StartGame(config)), lobbyReceived);
    }

    @Test
    void gameMessagesArriveUnchanged() throws Exception {
        SocketConnectionChannel[] pair = connectedPair();
        BlockingQueue<NetMessage> atClient = new LinkedBlockingQueue<>();
        pair[1].setOnMessage(atClient::add);

        GameSnapshot snapshot = playedSnapshot();
        List<Boolean> row = new ArrayList<>(Collections.nCopies(Board.WIDTH, true));
        row.set(3, false);
        AttackLines lines = new AttackLines(List.of(row));
        pair[0].send(new BoardStateMessage(7, snapshot));
        pair[0].send(new AttackMessage(lines));

        var board = (BoardStateMessage) next(atClient);
        assertEquals(7, board.sequence());
        assertEquals(snapshot, board.snapshot());
        assertEquals(new AttackMessage(lines), next(atClient));
    }

    @Test
    void resendingSameObjectDeliversLatestContent() throws Exception {
        SocketConnectionChannel[] pair = connectedPair();
        BlockingQueue<NetMessage> atClient = new LinkedBlockingQueue<>();
        pair[1].setOnMessage(atClient::add);

        Counter counter = new Counter();
        counter.value = 1;
        pair[0].send(counter);
        assertEquals(1, ((Counter) next(atClient)).value);

        counter.value = 2;
        pair[0].send(counter);
        assertEquals(2, ((Counter) next(atClient)).value);
    }

    @Test
    void closingOneSideDisconnectsPeerAndLaterSendsAreIgnored() throws Exception {
        SocketConnectionChannel[] pair = connectedPair();
        pair[1].close();
        awaitState(pair[0], ConnectionState.DISCONNECTED);
        assertEquals(ConnectionState.DISCONNECTED, pair[1].state());

        assertDoesNotThrow(() -> pair[0].send(new Text("after")));
        assertDoesNotThrow(() -> pair[1].send(new Text("after")));
        assertDoesNotThrow(pair[1]::close);
    }

    @Test
    void connectingToClosedPortEndsDisconnected() throws Exception {
        int unusedPort;
        try (ServerSocket probe = new ServerSocket(0)) {
            unusedPort = probe.getLocalPort();
        }
        // 실제 화면처럼 UI 스레드가 바쁜 동안(생성 직후) 핸들러를 등록하면 상태 콜백을 놓치지 않는다.
        var registered = new java.util.concurrent.CountDownLatch(1);
        ui.execute(() -> {
            try {
                registered.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        List<ConnectionState> states = new CopyOnWriteArrayList<>();
        SocketConnectionChannel client = client(unusedPort);
        client.setOnStateChanged(states::add);
        registered.countDown();

        awaitState(client, ConnectionState.DISCONNECTED);
        await(() -> states.contains(ConnectionState.DISCONNECTED), "DISCONNECTED 콜백");
    }

    @Test
    void closingServerBeforeAnyoneConnectsStopsListening() throws Exception {
        SocketConnectionChannel server = server();
        int port = server.localPort();
        server.close();
        assertEquals(ConnectionState.DISCONNECTED, server.state());

        SocketConnectionChannel client = client(port);
        awaitState(client, ConnectionState.DISCONNECTED);
    }

    @Test
    void forbiddenTypeIsRejectedAndConnectionCloses() throws Exception {
        SocketConnectionChannel[] pair = connectedPair();
        List<NetMessage> atClient = new CopyOnWriteArrayList<>();
        pair[1].setOnMessage(atClient::add);

        pair[0].send(new Forbidden(URI.create("http://example.invalid")));

        awaitState(pair[1], ConnectionState.DISCONNECTED);
        awaitState(pair[0], ConnectionState.DISCONNECTED);
        assertTrue(atClient.isEmpty());
    }

    @Test
    void rejectsInvalidArguments() {
        assertThrows(NullPointerException.class, () -> SocketConnectionChannel.connect(null, 1, 1, ui));
        assertThrows(IllegalArgumentException.class, () -> SocketConnectionChannel.connect("127.0.0.1", 1, 0, ui));
    }
}
