package com.team10.tetris.p2p;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.PieceSnapshot;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.net.P2pRole;

/**
 * 요구사항 8-24(같은 LAN에서 키 입력 → 화면 표시 200ms 이하) 측정용 한쪽 PC.
 *
 * <p>게임과 같은 경로를 쓴다: 실제 {@link P2pMatch}와 소켓 채널, 게임 화면처럼 약 60fps(16ms)로 {@code advance}를 부르는 프레임 루프,
 * 50ms 주기 보드 전송. 상대가 보낸 보드에서 블럭 위치가 바뀐 것을 <b>다음 프레임</b>에서 발견한 시각을 「상대 화면에 표시된 시각」으로 본다.
 *
 * <p>두 PC의 시계는 맞지 않으므로, 상대는 발견하자마자 {@link Ack}를 돌려보내고 이쪽은 「입력 → Ack 도착」 왕복 시간을 잰다.
 * 실제 「입력 → 상대 화면」 시간은 이 왕복보다 반드시 짧으므로 왕복값은 보수적인 상한이다.
 * 한 JVM에서 두 쪽을 함께 돌리면(자동 테스트) 같은 시계를 쓰므로 편도 시간도 바로 잴 수 있다.
 */
final class P2pLatencyProbe implements AutoCloseable {
    /** 게임 화면 프레임 간격에 맞춘 값(약 60fps). */
    static final int FRAME_MS = 16;

    /** 상대 블럭 위치 변화를 발견한 프레임에서 보내는 응답. {@code detectedNanos}는 같은 JVM일 때만 의미가 있다. */
    record Ack(int col, long detectedNanos) implements NetMessage { }

    /** 이쪽 측정이 끝났다는 알림. 양쪽 다 끝나야 연결을 닫는다. */
    record Done() implements NetMessage { }

    /** 측정 한 번. 시각은 이 PC의 {@link System#nanoTime()}. */
    record Sample(int index, long inputNanos, long ackNanos, long remoteDetectNanos, long pingMs) {
        double roundTripMs() { return (ackNanos - inputNanos) / 1_000_000.0; }
        /** 같은 JVM에서만 맞는 값: 입력 → 상대 프레임에서 발견. */
        double sameClockOneWayMs() { return (remoteDetectNanos - inputNanos) / 1_000_000.0; }
    }

    private final ScheduledExecutorService ui;
    private final ConnectionChannel channel;
    private final CountDownLatch connected = new CountDownLatch(1);
    private final CountDownLatch peerDone = new CountDownLatch(1);
    private P2pMatch match;
    private long lastFrameNanos;
    private int lastSeenOpponentCol = Integer.MIN_VALUE;
    private boolean moveLeftNext = true;
    private int pendingCol;
    private long pendingInputNanos;
    private int pendingIndex;
    private CompletableFuture<Sample> pending;

    /** {@code open}은 받은 executor를 콜백 실행기로 쓰는 채널을 만든다(서버 listen 또는 클라이언트 connect). */
    P2pLatencyProbe(String name, Function<ScheduledExecutorService, ConnectionChannel> open) {
        ui = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, name + "-ui");
            thread.setDaemon(true);
            return thread;
        });
        channel = open.apply(ui);
        channel.setOnStateChanged(state -> {
            if (state == ConnectionState.CONNECTED) connected.countDown();
        });
        ui.execute(() -> {
            if (channel.state() == ConnectionState.CONNECTED) connected.countDown();
        });
    }

    boolean awaitConnected(long timeoutMs) throws InterruptedException {
        return connected.await(timeoutMs, TimeUnit.MILLISECONDS);
    }

    /** 연결 뒤 호출: 대전을 설치하고 프레임 루프를 시작한다. 자동 낙하는 사실상 끄고 키 입력만 본다. */
    void start(P2pRole role) throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        ui.execute(() -> {
            try {
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                GameEngine engine = P2pMatch.engineFor(config);
                engine.setBaseDropIntervalMs(60_000);
                match = new P2pMatch(new AckInterceptingChannel(channel), role, config, engine);
                match.install();
                lastFrameNanos = System.nanoTime();
                ui.scheduleAtFixedRate(this::frame, FRAME_MS, FRAME_MS, TimeUnit.MILLISECONDS);
                started.complete(null);
            } catch (Throwable failure) {
                started.completeExceptionally(failure);
            }
        });
        started.get(5, TimeUnit.SECONDS);
    }

    /** 상대 보드를 한 번이라도 받을 때까지 기다린다(측정 시작 전 준비). */
    boolean awaitOpponentBoard(long timeoutMs) throws Exception {
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        while (System.nanoTime() < deadline) {
            CompletableFuture<Boolean> ready = new CompletableFuture<>();
            ui.execute(() -> ready.complete(lastSeenOpponentCol != Integer.MIN_VALUE));
            if (ready.get(5, TimeUnit.SECONDS)) return true;
            Thread.sleep(20);
        }
        return false;
    }

    /** 내 블럭을 좌우로 한 칸 움직이고, 상대가 그 위치를 발견했다는 Ack가 올 때까지 기다린다. 시간 초과면 null. */
    Sample measureOnce(int index, long timeoutMs) throws Exception {
        CompletableFuture<Sample> result = new CompletableFuture<>();
        ui.execute(() -> {
            GameCommand command = moveLeftNext ? GameCommand.LEFT : GameCommand.RIGHT;
            moveLeftNext = !moveLeftNext;
            pending = result;
            pendingIndex = index;
            pendingInputNanos = System.nanoTime();
            match.handle(command);
            pendingCol = match.mySnapshot().currentBlock().col();
        });
        try {
            return result.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException timeout) {
            ui.execute(() -> pending = null);
            return null;
        }
    }

    long latencyMs() {
        return channel.latencyMs();
    }

    void sendDone() {
        ui.execute(() -> channel.send(new Done()));
    }

    boolean awaitPeerDone(long timeoutMs) throws InterruptedException {
        return peerDone.await(timeoutMs, TimeUnit.MILLISECONDS);
    }

    private void frame() {
        long now = System.nanoTime();
        int elapsed = (int) Math.max(0, (now - lastFrameNanos) / 1_000_000L);
        lastFrameNanos = now;
        match.advance(elapsed);
        PieceSnapshot opponentBlock = match.opponentSnapshot().map(snapshot -> snapshot.currentBlock()).orElse(null);
        if (opponentBlock == null) return;
        if (lastSeenOpponentCol == Integer.MIN_VALUE) {
            lastSeenOpponentCol = opponentBlock.col();
        } else if (opponentBlock.col() != lastSeenOpponentCol) {
            lastSeenOpponentCol = opponentBlock.col();
            channel.send(new Ack(opponentBlock.col(), now));
        }
    }

    private void onAck(Ack ack) {
        if (pending == null || ack.col() != pendingCol) return;
        CompletableFuture<Sample> done = pending;
        pending = null;
        done.complete(new Sample(pendingIndex, pendingInputNanos, System.nanoTime(), ack.detectedNanos(),
                channel.latencyMs()));
    }

    @Override
    public void close() {
        channel.close();
        ui.shutdownNow();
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
