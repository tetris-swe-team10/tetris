package com.team10.tetris.net;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** 실제 소켓으로 핑/퐁, 랙 전환·해제, 무응답 끊김을 확인한다. 기준 시간은 테스트용으로 짧게 둔다. */
@Timeout(30)
class SocketConnectionChannelHealthTest {

    /** 핑 100ms, 랙 150ms 초과, 2번 연속 정상이면 해제, 무응답 1.2초 */
    private static final ConnectionHealth.Settings FAST = new ConnectionHealth.Settings(100, 150, 2, 1_200);

    private final ExecutorService ui = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "test-ui");
        thread.setDaemon(true);
        return thread;
    });
    private final List<AutoCloseable> toClose = new CopyOnWriteArrayList<>();

    @AfterEach
    void tearDown() throws Exception {
        for (AutoCloseable closeable : toClose) {
            try { closeable.close(); } catch (Exception ignored) { }
        }
        ui.shutdownNow();
    }

    private static void await(BooleanSupplier condition, String what) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5_000;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) fail("시간 안에 확인되지 않음: " + what);
            Thread.sleep(10);
        }
    }

    /** 테스트용 상대: 핑을 받으면 {@code delayMs} 뒤에 퐁을 보낸다. 음수면 아무것도 보내지 않는다. */
    private static final class ScriptedPeer implements AutoCloseable {
        final ServerSocket server = new ServerSocket(0);
        volatile long delayMs;
        volatile Socket socket;

        ScriptedPeer(long delayMs) throws Exception {
            this.delayMs = delayMs;
            Thread thread = new Thread(this::run, "scripted-peer");
            thread.setDaemon(true);
            thread.start();
        }

        int port() {
            return server.getLocalPort();
        }

        private void run() {
            try {
                socket = server.accept();
                ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
                out.flush();
                ObjectInputStream in = new ObjectInputStream(socket.getInputStream());
                while (true) {
                    Object received = in.readObject();
                    if (received instanceof ConnectionHealth.Ping ping && delayMs >= 0) {
                        Thread.sleep(delayMs);
                        out.writeObject(new ConnectionHealth.Pong(ping.sentNanos()));
                        out.reset();
                        out.flush();
                    }
                }
            } catch (Exception ended) {
                // 테스트가 끝나 소켓이 닫히면 종료
            }
        }

        @Override
        public void close() throws Exception {
            server.close();
            if (socket != null) socket.close();
        }
    }

    @Test
    void realPairMeasuresLatencyAndKeepsPingsInsideChannel() throws Exception {
        SocketConnectionChannel server = SocketConnectionChannel.listen(0, ui, FAST);
        toClose.add(server);
        SocketConnectionChannel client = SocketConnectionChannel.connect("127.0.0.1", server.localPort(), 2_000, ui, FAST);
        toClose.add(client);
        List<NetMessage> atServer = new CopyOnWriteArrayList<>();
        List<NetMessage> atClient = new CopyOnWriteArrayList<>();
        server.setOnMessage(atServer::add);
        client.setOnMessage(atClient::add);

        await(() -> client.latencyMs() >= 0 && server.latencyMs() >= 0, "양쪽 지연 측정");
        Thread.sleep(500);
        System.out.printf("[8-25] real socket (127.0.0.1) round trip: client %dms | server %dms | state %s / %s%n",
                client.latencyMs(), server.latencyMs(), client.state(), server.state());
        assertEquals(ConnectionState.CONNECTED, client.state());
        assertEquals(ConnectionState.CONNECTED, server.state());
        assertTrue(client.latencyMs() < 150, "localhost 지연: " + client.latencyMs());
        assertTrue(atServer.isEmpty() && atClient.isEmpty(), "핑/퐁은 핸들러에 전달되지 않음");

        server.send(new LobbyState(com.team10.tetris.game.versus.VersusConfig.of(
                com.team10.tetris.game.versus.VersusRule.NORMAL, com.team10.tetris.game.Difficulty.NORMAL), false, false, true));
        await(() -> atClient.size() == 1, "일반 메시지는 그대로 전달");
    }

    @Test
    void slowAnswersBecomeLaggingAndRecover() throws Exception {
        ScriptedPeer peer = new ScriptedPeer(300);
        toClose.add(peer);
        List<ConnectionState> states = new CopyOnWriteArrayList<>();
        SocketConnectionChannel client = SocketConnectionChannel.connect("127.0.0.1", peer.port(), 2_000, ui, FAST);
        toClose.add(client);
        client.setOnStateChanged(states::add);
        long started = System.currentTimeMillis();

        await(() -> client.state() == ConnectionState.LAGGING, "느린 응답 → 랙");
        System.out.printf("[8-25] peer answers 300ms late (test limit 150ms) -> state %2$s after %1$dms | latency %3$s%n",
                System.currentTimeMillis() - started, client.state(), client.latencyMs() < 0 ? "waiting for answer" : client.latencyMs() + "ms");
        assertTrue(client.latencyMs() >= 150 || client.latencyMs() == -1);

        peer.delayMs = 0;
        long recovering = System.currentTimeMillis();
        await(() -> client.state() == ConnectionState.CONNECTED, "빨라지면 정상으로 복귀");
        System.out.printf("[8-25] peer answers at once -> state %2$s after %1$dms | latency %3$dms | state changes %4$s%n",
                System.currentTimeMillis() - recovering, client.state(), client.latencyMs(), states);
        await(() -> states.contains(ConnectionState.LAGGING) && states.get(states.size() - 1) == ConnectionState.CONNECTED,
                "상태 콜백 LAGGING → CONNECTED");
        assertTrue(client.latencyMs() < 150);
    }

    @Test
    void silentPeerIsDisconnectedAfterTimeout() throws Exception {
        ScriptedPeer peer = new ScriptedPeer(-1);
        toClose.add(peer);
        List<ConnectionState> states = new CopyOnWriteArrayList<>();
        SocketConnectionChannel client = SocketConnectionChannel.connect("127.0.0.1", peer.port(), 2_000, ui, FAST);
        toClose.add(client);
        client.setOnStateChanged(states::add);

        await(() -> client.state() == ConnectionState.CONNECTED || client.state() == ConnectionState.LAGGING, "연결");
        long connectedAt = System.currentTimeMillis();
        await(() -> client.state() == ConnectionState.DISCONNECTED, "무응답 → 끊김");
        System.out.printf("[8-26] peer sends nothing -> state %2$s %1$dms after connecting (test limit: 1200ms silence) | state changes %3$s%n",
                System.currentTimeMillis() - connectedAt, client.state(), states);
        assertTrue(System.currentTimeMillis() - connectedAt >= 1_000, "기준 시간 전에는 끊지 않음");
        await(() -> states.contains(ConnectionState.DISCONNECTED), "끊김 콜백");
    }
}
