package com.team10.tetris.p2p;

import java.nio.file.Files;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.settings.SettingsManager;
import com.team10.tetris.ui.BlockPalette;
import com.team10.tetris.ui.BoardRenderer;
import com.team10.tetris.ui.CanvasBoardRenderer;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

/**
 * 요구사항 8-24(같은 LAN에서 키 입력 → 화면 표시 200ms 이하) 측정용 한쪽 PC.
 *
 * <p><b>실제 P2P 게임 화면을 그대로 띄운다</b>: 실제 {@link P2pGameView}(AnimationTimer 프레임, 키 이벤트 처리, Canvas 그리기),
 * 실제 {@link P2pMatch}와 소켓 채널, 채널 콜백은 게임처럼 JavaFX 스레드({@code Platform::runLater})에서 실행한다.
 * 입력은 게임 화면에 실제 키 이벤트(누름·뗌)를 보내 넣는다.
 *
 * <p>「상대 화면에 표시된 시각」: 상대 보드를 그리는 {@link BoardRenderer#drawBoard} 호출이 바뀐 블럭 위치로 Canvas에 그린 뒤,
 * 그 프레임의 레이아웃이 끝나 렌더링으로 넘어가는 시점(post-layout pulse). 모니터가 실제로 화면을 갱신하는 시간(약 한 프레임)은 포함하지 않는다.
 *
 * <p>두 PC의 시계는 맞지 않으므로, 상대는 그 시점에 {@link Ack}를 돌려보내고 이쪽은 「키 입력 → Ack 도착」 왕복을 잰다.
 * 실제 「입력 → 상대 화면」은 왕복보다 짧으므로 왕복값은 보수적인 상한이다.
 * 한 JVM에서 두 화면을 함께 띄우면(자동 테스트) 같은 시계라 편도도 바로 잰다.
 */
final class P2pLatencyProbe implements AutoCloseable {

    /** 상대 화면에 바뀐 블럭이 그려진 프레임에서 보내는 응답. {@code detectedNanos}는 같은 JVM일 때만 의미가 있다. */
    record Ack(int col, long detectedNanos) implements NetMessage { }

    /** 이쪽 측정이 끝났다는 알림. 양쪽 다 끝나야 연결을 닫는다. */
    record Done() implements NetMessage { }

    /** 측정 한 번. 시각은 이 PC의 {@link System#nanoTime()}. */
    record Sample(int index, long inputNanos, long ackNanos, long remoteDetectNanos, long pingMs) {
        double roundTripMs() { return (ackNanos - inputNanos) / 1_000_000.0; }
        /** 같은 JVM에서만 맞는 값: 키 입력 → 상대 화면 Canvas에 그려진 프레임. */
        double sameClockOneWayMs() { return (remoteDetectNanos - inputNanos) / 1_000_000.0; }
    }

    private final ConnectionChannel channel;
    private final CountDownLatch connected = new CountDownLatch(1);
    private final CountDownLatch peerDone = new CountDownLatch(1);
    private Stage stage;
    private P2pGameView view;
    private P2pMatch match;
    private int lastDrawnOpponentCol = Integer.MIN_VALUE;
    private Integer ackColAfterThisFrame;
    private boolean moveLeftNext = true;
    private int pendingCol;
    private long pendingInputNanos;
    private int pendingIndex;
    private CompletableFuture<Sample> pending;

    /** JavaFX를 한 번만 띄운다(이미 떠 있으면 그대로 쓴다). */
    static void startFx() {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException alreadyStarted) {
            // 이미 실행 중
        }
    }

    /** {@code open}은 받은 executor(JavaFX 스레드)를 콜백 실행기로 쓰는 채널을 만든다(서버 listen 또는 클라이언트 connect). */
    P2pLatencyProbe(Function<Executor, ConnectionChannel> open) {
        startFx();
        channel = open.apply(Platform::runLater);
        channel.setOnStateChanged(state -> {
            if (state == ConnectionState.CONNECTED) connected.countDown();
        });
        Platform.runLater(() -> {
            if (channel.state() == ConnectionState.CONNECTED) connected.countDown();
        });
    }

    boolean awaitConnected(long timeoutMs) throws InterruptedException {
        return connected.await(timeoutMs, TimeUnit.MILLISECONDS);
    }

    /** 연결 뒤 호출: 게임과 같은 순서로 대전을 설치하고 실제 P2P 게임 화면을 창으로 띄운다. 자동 낙하는 사실상 끄고 키 입력만 본다. */
    void start(P2pRole role, String windowTitle, double windowX) throws Exception {
        // 측정용 설정: 사용자 설정 파일(~/.team10-tetris)을 건드리지 않도록 임시 폴더에 만든다. 기본값(기본 키, 색맹 OFF)이다.
        GameSettings settings = new GameSettings(new SettingsManager(
                Files.createTempDirectory("p2p-bench").resolve("settings.properties")));
        onFx(() -> {
            VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
            GameEngine engine = P2pMatch.engineFor(config);
            engine.setBaseDropIntervalMs(60_000);
            match = new P2pMatch(new AckInterceptingChannel(channel), role, config, engine);
            match.install();
            CanvasBoardRenderer renderer = new CanvasBoardRenderer();
            view = new P2pGameView(match, new RecordingRenderer(renderer), settings,
                    mode -> { }, // 측정 중에는 화면 모드를 바꾸지 않는다
                    () -> { }, () -> { });
            Scene scene = new Scene(view, 960, 640);
            scene.addPostLayoutPulseListener(this::afterLayoutPulse);
            stage = new Stage();
            stage.setTitle(windowTitle);
            stage.setX(windowX);
            stage.setY(40);
            stage.setScene(scene);
            stage.show();
            return null;
        });
    }

    /** 상대 보드가 화면에 한 번이라도 그려질 때까지 기다린다(측정 시작 전 준비). */
    boolean awaitOpponentDrawn(long timeoutMs) throws Exception {
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        while (System.nanoTime() < deadline) {
            if (onFx(() -> lastDrawnOpponentCol != Integer.MIN_VALUE)) return true;
            Thread.sleep(20);
        }
        return false;
    }

    /**
     * 게임 화면에 좌우 키 이벤트를 보내 내 블럭을 한 칸 움직이고, 상대 화면에 그 위치가 그려졌다는 Ack가 올 때까지 기다린다.
     * 시간 초과면 null.
     */
    Sample measureOnce(int index, long timeoutMs) throws Exception {
        CompletableFuture<Sample> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            KeyCode key = moveLeftNext ? KeyCode.LEFT : KeyCode.RIGHT;
            moveLeftNext = !moveLeftNext;
            pending = result;
            pendingIndex = index;
            pendingInputNanos = System.nanoTime();
            view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false));
            view.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", key, false, false, false, false));
            pendingCol = match.mySnapshot().currentBlock().col();
        });
        try {
            return result.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeout) {
            Platform.runLater(() -> pending = null);
            return null;
        }
    }

    /**
     * 측정 완료를 상대에게 알린다. 채널의 보낼 메시지 줄에 바로 넣는다(JavaFX 줄을 거치면 상대 완료를 먼저 받고 연결을 닫을 때 빠질 수 있다).
     * 닫기 전에 실제로 나가도록 {@link #close()}가 잠시 기다린다.
     */
    void sendDone() {
        channel.send(new Done());
    }

    boolean awaitPeerDone(long timeoutMs) throws InterruptedException {
        return peerDone.await(timeoutMs, TimeUnit.MILLISECONDS);
    }

    /** 이번 프레임에 상대 보드가 바뀐 위치로 그려졌으면, 레이아웃이 끝나 렌더링으로 넘어가는 지금 Ack를 보낸다. */
    private void afterLayoutPulse() {
        if (ackColAfterThisFrame == null) return;
        channel.send(new Ack(ackColAfterThisFrame, System.nanoTime()));
        ackColAfterThisFrame = null;
    }

    private void onAck(Ack ack) {
        if (pending == null || ack.col() != pendingCol) return;
        CompletableFuture<Sample> done = pending;
        pending = null;
        done.complete(new Sample(pendingIndex, pendingInputNanos, System.nanoTime(), ack.detectedNanos(),
                channel.latencyMs()));
    }

    private <T> T onFx(Supplier<T> body) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { result.complete(body.get()); } catch (Throwable failure) { result.completeExceptionally(failure); }
        });
        return result.get(10, TimeUnit.SECONDS);
    }

    @Override
    public void close() {
        try {
            Thread.sleep(500); // 마지막에 넣은 완료 알림이 소켓으로 나갈 시간
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        channel.close();
        CountDownLatch closed = new CountDownLatch(1);
        Platform.runLater(() -> {
            if (stage != null) stage.close();
            closed.countDown();
        });
        try { closed.await(5, TimeUnit.SECONDS); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    }

    /** 실제 렌더러에 그리기를 맡기고, 상대 보드가 바뀐 블럭 위치로 그려진 순간을 기록한다. */
    private final class RecordingRenderer implements BoardRenderer {
        private final BoardRenderer delegate;

        RecordingRenderer(BoardRenderer delegate) {
            this.delegate = Objects.requireNonNull(delegate);
        }

        @Override public void drawBoard(Canvas canvas, GameSnapshot snapshot) {
            delegate.drawBoard(canvas, snapshot);
            boolean opponent = match.opponentSnapshot().filter(drawn -> drawn == snapshot).isPresent();
            if (!opponent || snapshot.currentBlock() == null) return;
            int col = snapshot.currentBlock().col();
            if (lastDrawnOpponentCol == Integer.MIN_VALUE) {
                lastDrawnOpponentCol = col;
            } else if (col != lastDrawnOpponentCol) {
                lastDrawnOpponentCol = col;
                ackColAfterThisFrame = col;
            }
        }

        @Override public void drawNext(Canvas canvas, GameSnapshot snapshot) { delegate.drawNext(canvas, snapshot); }
        @Override public void drawHold(Canvas canvas, GameSnapshot snapshot) { delegate.drawHold(canvas, snapshot); }
        @Override public void drawPendingAttack(Canvas canvas, AttackLines pending) { delegate.drawPendingAttack(canvas, pending); }
        @Override public void setPalette(BlockPalette palette) { delegate.setPalette(palette); }
    }

    /** 게임 메시지는 {@link P2pMatch}에 그대로 넘기고, 측정용 메시지만 가로챈다. */
    private final class AckInterceptingChannel implements ConnectionChannel {
        private final ConnectionChannel delegate;

        AckInterceptingChannel(ConnectionChannel delegate) {
            this.delegate = Objects.requireNonNull(delegate);
        }

        @Override public void send(NetMessage message) { delegate.send(message); }

        @Override public void setOnMessage(Consumer<NetMessage> handler) {
            delegate.setOnMessage(message -> {
                if (message instanceof Ack ack) onAck(ack);
                else if (message instanceof Done) peerDone.countDown();
                else handler.accept(message);
            });
        }

        @Override public void setOnStateChanged(Consumer<ConnectionState> handler) { delegate.setOnStateChanged(handler); }
        @Override public ConnectionState state() { return delegate.state(); }
        @Override public long latencyMs() { return delegate.latencyMs(); }
        @Override public void close() { delegate.close(); }
    }
}
