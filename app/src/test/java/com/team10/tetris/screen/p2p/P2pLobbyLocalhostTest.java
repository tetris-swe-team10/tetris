package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.P2pGameLauncher;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.SocketConnectionChannel;

/** localhost 실제 소켓: 연결 → 설정 → 양쪽 준비 → 시작 → 복귀 → 재경기. (P-4, P-6, P-10) */
@Timeout(30)
class P2pLobbyLocalhostTest {

    private static final class RecordingLauncher implements P2pGameLauncher {
        final List<VersusConfig> started = new CopyOnWriteArrayList<>();
        volatile Exit exit;

        @Override
        public void start(ConnectionChannel channel, P2pRole role, VersusConfig config, Exit exit) {
            channel.setOnMessage(message -> { });
            started.add(config);
            this.exit = exit;
        }
    }

    private final ExecutorService ui = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "test-ui");
        thread.setDaemon(true);
        return thread;
    });

    @AfterEach
    void tearDown() throws InterruptedException {
        ui.shutdownNow();
        ui.awaitTermination(2, TimeUnit.SECONDS);
    }

    private <T> T onUi(Callable<T> task) throws Exception {
        return ui.submit(task).get(5, TimeUnit.SECONDS);
    }

    private void run(Runnable task) throws Exception {
        onUi(() -> { task.run(); return null; });
    }

    private void await(BooleanSupplier condition, String what) throws Exception {
        long deadline = System.currentTimeMillis() + 5_000;
        while (!onUi(condition::getAsBoolean)) {
            if (System.currentTimeMillis() > deadline) fail("시간 안에 확인되지 않음: " + what);
            Thread.sleep(10);
        }
    }

    @Test
    void lobbyStartsGameReturnsAndRematchesOverLocalhost() throws Exception {
        SocketConnectionChannel serverChannel = onUi(() -> SocketConnectionChannel.listen(0, ui));
        SocketConnectionChannel clientChannel = SocketConnectionChannel.connect("127.0.0.1", serverChannel.localPort(), 2_000, ui);
        await(() -> serverChannel.state() == ConnectionState.CONNECTED && clientChannel.state() == ConnectionState.CONNECTED, "연결");

        RecordingLauncher serverGame = new RecordingLauncher();
        RecordingLauncher clientGame = new RecordingLauncher();
        P2pLobbyFlow server = new P2pLobbyFlow(serverChannel, P2pRole.SERVER, serverGame);
        P2pLobbyFlow client = new P2pLobbyFlow(clientChannel, P2pRole.CLIENT, clientGame);
        run(() -> { server.start(); client.start(); });

        VersusConfig itemHard = VersusConfig.of(VersusRule.ITEM, Difficulty.HARD);
        run(() -> { server.selectRule(VersusRule.ITEM); server.selectDifficulty(Difficulty.HARD); });
        await(() -> client.config().equals(itemHard), "클라이언트에 설정 반영");

        run(client::toggleReady);
        await(() -> server.peerReady() && client.myReady(), "클라이언트 준비 반영");
        assertTrue(serverGame.started.isEmpty());

        run(server::toggleReady);
        await(() -> serverGame.started.size() == 1 && clientGame.started.size() == 1, "양쪽 게임 시작");
        assertEquals(List.of(itemHard), clientGame.started);

        // 각자 버튼으로 돌아온다(D-012). 클라이언트가 먼저 돌아오면 서버가 올 때까지 준비할 수 없다.
        run(() -> clientGame.exit.returnToLobby());
        Thread.sleep(200);
        assertFalse(onUi(client::canToggleReady), "서버가 아직 게임 화면");
        run(client::toggleReady);
        run(() -> serverGame.exit.returnToLobby());
        await(() -> server.peerInLobby() && client.peerInLobby(), "양쪽 대기실 복귀 확인");
        assertFalse(onUi(client::myReady));
        assertFalse(onUi(server::peerReady));

        run(client::toggleReady);
        await(server::peerReady, "재경기 준비");
        run(server::toggleReady);
        await(() -> serverGame.started.size() == 2 && clientGame.started.size() == 2, "재경기 시작");

        run(() -> { serverChannel.close(); clientChannel.close(); });
    }
}
