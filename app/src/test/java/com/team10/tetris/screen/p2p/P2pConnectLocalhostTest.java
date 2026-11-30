package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.team10.tetris.net.P2pRole;
import com.team10.tetris.screen.p2p.P2pConnectFlow.Step;

/** 실제 소켓(localhost)으로 서버 흐름과 클라이언트 흐름이 연결 완료까지 가는지 확인한다. (P-10) */
@Timeout(20)
class P2pConnectLocalhostTest {

    /** FX 스레드처럼 흐름 호출과 콜백을 한 스레드에서 처리한다. */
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

    private void awaitStep(P2pConnectFlow flow, Step expected) throws Exception {
        long deadline = System.currentTimeMillis() + 5_000;
        while (onUi(flow::step) != expected) {
            if (System.currentTimeMillis() > deadline) fail(expected + " 단계가 되지 않음. 현재: " + onUi(flow::step));
            Thread.sleep(10);
        }
    }

    @Test
    void serverAndClientScreensReachConnectedOverLocalhost() throws Exception {
        P2pConnectFlow server = new P2pConnectFlow(P2pConnector.socket(0, ui));
        onUi(() -> { server.openServer(); return null; });
        assertEquals(Step.HOSTING, onUi(server::step));
        int port = onUi(server::hostingPort);
        System.out.printf("[8-28·8-29] 서버: 포트 %d 열기 → 단계 %s(접속 대기 화면)%n", port, onUi(server::step));

        P2pConnectFlow client = new P2pConnectFlow(P2pConnector.socket(port, ui));
        onUi(() -> { client.chooseClient(); client.connect("127.0.0.1"); return null; });
        System.out.printf("[8-28·8-29] 클라이언트: 127.0.0.1:%d 접속 시도 → 단계 %s · 안내 \"%s\"%n", port, onUi(client::step), onUi(client::notice));

        awaitStep(server, Step.CONNECTED);
        awaitStep(client, Step.CONNECTED);
        System.out.printf("[8-28·8-29] 접속 완료 → 서버 단계 %s(역할 %s) · 클라이언트 단계 %s(역할 %s) → 양쪽 \"연결 완료\" 화면%n",
                onUi(server::step), onUi(server::role), onUi(client::step), onUi(client::role));
        assertEquals(P2pRole.SERVER, onUi(server::role));
        assertEquals(P2pRole.CLIENT, onUi(client::role));

        onUi(() -> { client.disconnect(); return null; });
        awaitStep(server, Step.CHOOSE);
        System.out.printf("[8-26·8-27] 클라이언트가 연결을 끊음 → 서버 단계 %s · 안내 \"%s\"%n", onUi(server::step), onUi(server::notice));
        assertEquals(P2pConnectFlow.CONNECTION_LOST, onUi(server::notice));
        onUi(() -> { server.close(); return null; });
    }

    @Test
    void clientShowsFailureWhenNoServerIsRunning() throws Exception {
        int unusedPort;
        try (var probe = new java.net.ServerSocket(0)) {
            unusedPort = probe.getLocalPort();
        }
        P2pConnectFlow client = new P2pConnectFlow(P2pConnector.socket(unusedPort, ui));
        onUi(() -> { client.chooseClient(); client.connect("127.0.0.1"); return null; });

        awaitStep(client, Step.CLIENT_INPUT);
        System.out.printf("[8-28·8-29] 서버가 없는 포트 %d에 접속 → 단계 %s(주소 입력으로 복귀) · 안내 \"%s\"%n",
                unusedPort, onUi(client::step), onUi(client::notice));
        assertEquals(P2pConnectFlow.CONNECT_FAILED, onUi(client::notice));
    }
}
