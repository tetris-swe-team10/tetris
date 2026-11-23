package com.team10.tetris.net;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;

/**
 * 두 PC(또는 터미널 두 개)에서 {@link SocketConnectionChannel} 연결을 직접 확인하는 콘솔 데모.
 * 게임 본체에는 포함되지 않는 수동 확인 도구다. 사용법: docs/p2p-connection-check.md
 *
 * <pre>
 * 서버:       .\gradlew.bat :app:p2pDemo -q --console=plain --args="server"
 * 클라이언트: .\gradlew.bat :app:p2pDemo -q --console=plain --args="client 192.168.0.12"
 * </pre>
 * 연결 후 입력: 글자 → 상대에게 전송, /ping → 왕복 지연(ms), /board → 실제 게임 스냅샷 전송, /quit → 종료
 */
public final class P2pConsoleDemo {

    record Chat(String text) implements NetMessage { }

    record Ping(long sentNanos) implements NetMessage { }

    record Pong(long sentNanos) implements NetMessage { }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private P2pConsoleDemo() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || !(args[0].equals("server") || args[0].equals("client"))
                || args[0].equals("client") && args.length < 2) {
            System.out.println("사용법: server [포트] | client <서버 IP> [포트]");
            return;
        }
        boolean server = args[0].equals("server");
        int port = parsePort(args, server ? 1 : 2);

        ExecutorService callbacks = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "demo-callbacks");
            thread.setDaemon(true);
            return thread;
        });
        CountDownLatch ended = new CountDownLatch(1);
        // FX 스레드처럼: 핸들러를 다 등록할 때까지 콜백 실행을 잠시 막아 첫 상태 변화를 놓치지 않는다.
        CountDownLatch handlersReady = new CountDownLatch(1);
        callbacks.execute(() -> {
            try {
                handlersReady.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        SocketConnectionChannel channel;
        if (server) {
            channel = SocketConnectionChannel.listen(port, callbacks);
            log("서버 대기 중 · 포트 " + channel.localPort());
            log("상대에게 알려 줄 내 IP: " + String.join(", ", localIpv4Addresses()));
        } else {
            log(args[1] + ":" + port + " 에 접속 시도 중...");
            channel = SocketConnectionChannel.connect(args[1], port,
                    SocketConnectionChannel.DEFAULT_CONNECT_TIMEOUT_MS, callbacks);
        }

        channel.setOnStateChanged(state -> {
            log("연결 상태: " + state);
            if (state == ConnectionState.CONNECTED) {
                log("입력: 글자 → 전송, /ping → 지연 측정, /board → 게임 스냅샷 전송, /quit → 종료");
            }
            if (state == ConnectionState.DISCONNECTED) ended.countDown();
        });
        channel.setOnMessage(message -> {
            if (message instanceof Chat chat) {
                log("상대: " + chat.text());
            } else if (message instanceof Ping ping) {
                channel.send(new Pong(ping.sentNanos()));
            } else if (message instanceof Pong pong) {
                log(String.format("왕복 지연: %.1f ms", (System.nanoTime() - pong.sentNanos()) / 1_000_000.0));
            } else if (message instanceof BoardStateMessage board) {
                log("게임 스냅샷 수신 · 번호 " + board.sequence() + " · 점수 " + board.snapshot().score()
                        + " · 모드 " + board.snapshot().config().mode());
            } else {
                log("알 수 없는 메시지: " + message);
            }
        });

        handlersReady.countDown();

        Thread input = new Thread(() -> readInput(channel), "demo-input");
        input.setDaemon(true);
        input.start();

        ended.await();
        log("연결이 끝났습니다. 데모를 종료합니다.");
        channel.close();
        callbacks.shutdown();
    }

    private static void readInput(SocketConnectionChannel channel) {
        long sequence = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.strip();
                if (line.isEmpty()) continue;
                if (line.equals("/quit")) break;
                if (channel.state() != ConnectionState.CONNECTED) {
                    log("아직 연결되지 않았습니다. 현재 상태: " + channel.state());
                    continue;
                }
                switch (line) {
                    case "/ping" -> channel.send(new Ping(System.nanoTime()));
                    case "/board" -> {
                        GameEngine engine = new GameEngine(new GameConfig(GameMode.ITEM, Difficulty.NORMAL));
                        engine.hardDrop();
                        channel.send(new BoardStateMessage(++sequence, engine.snapshot()));
                        log("게임 스냅샷 전송 · 번호 " + sequence);
                    }
                    default -> channel.send(new Chat(line));
                }
            }
        } catch (IOException ignored) {
            // 입력이 닫히면 종료한다.
        }
        channel.close();
    }

    private static int parsePort(String[] args, int index) {
        if (args.length <= index) return SocketConnectionChannel.DEFAULT_PORT;
        return Integer.parseInt(args[index]);
    }

    /** 이 PC의 IPv4 주소 목록(루프백·꺼진 장치 제외). */
    private static List<String> localIpv4Addresses() throws SocketException {
        List<String> addresses = new ArrayList<>();
        for (NetworkInterface device : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!device.isUp() || device.isLoopback() || device.isVirtual()) continue;
            Collections.list(device.getInetAddresses()).stream()
                    .filter(Inet4Address.class::isInstance)
                    .forEach(address -> addresses.add(address.getHostAddress() + " (" + device.getDisplayName() + ")"));
        }
        return addresses.isEmpty() ? List.of("확인 실패 - ipconfig로 확인하세요") : addresses;
    }

    private static synchronized void log(String text) {
        System.out.println("[" + LocalTime.now().format(TIME) + "] " + text);
    }
}
