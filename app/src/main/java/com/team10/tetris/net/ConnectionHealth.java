package com.team10.tetris.net;

import java.util.concurrent.TimeUnit;

/**
 * 연결 상태 판정(핑 주기·랙·무응답 끊김). 시간을 인자로 받는 순수 로직이라 소켓 없이 테스트한다. (역할 B, D-013)
 *
 * <ul>
 *   <li>{@link Settings#pingIntervalMs()}마다 핑을 하나 보낸다. 응답(퐁)을 기다리는 동안에는 새 핑을 보내지 않는다.</li>
 *   <li>왕복 지연이 {@link Settings#lagThresholdMs()}를 넘거나, 퐁을 그보다 오래 기다리면 랙이다.</li>
 *   <li>랙 상태에서 {@link Settings#recoveryCount()}번 연속 기준 이하이면 정상으로 돌아온다.</li>
 *   <li>{@link Settings#timeoutMs()} 동안 어떤 메시지도 받지 못하면 끊김이다.</li>
 * </ul>
 * 모든 메서드는 동기화되어 수신 스레드와 점검 스레드에서 함께 부를 수 있다.
 */
final class ConnectionHealth {

    /** 판정 기준. */
    record Settings(long pingIntervalMs, long lagThresholdMs, int recoveryCount, long timeoutMs) {
        /** D-013: 핑 1초, 200ms 초과 랙, 2번 연속 정상이면 해제, 5초 무응답 끊김. */
        static final Settings DEFAULT = new Settings(
                SocketConnectionChannel.PING_INTERVAL_MS, SocketConnectionChannel.LAG_THRESHOLD_MS,
                SocketConnectionChannel.LAG_RECOVERY_COUNT, SocketConnectionChannel.NO_RESPONSE_TIMEOUT_MS);

        Settings {
            if (pingIntervalMs <= 0 || lagThresholdMs <= 0 || recoveryCount <= 0 || timeoutMs <= 0) {
                throw new IllegalArgumentException("health settings must be positive");
            }
        }

        /** 점검 주기: 랙 판정이 늦지 않도록 기준 시간의 절반 이하. */
        long checkEveryMs() {
            return Math.max(10, Math.min(pingIntervalMs, lagThresholdMs) / 2);
        }
    }

    /** 채널 안에서만 쓰는 핑. 핸들러에는 전달하지 않는다. */
    record Ping(long sentNanos) implements NetMessage {
    }

    /** 핑에 대한 응답. 받은 핑의 시각을 그대로 돌려준다. */
    record Pong(long sentNanos) implements NetMessage {
    }

    private final long intervalNanos;
    private final long thresholdNanos;
    private final int recoveryCount;
    private final long timeoutNanos;

    private long lastReceived;
    private long lastPingSent;
    private boolean waitingPong;
    private long pendingSent;
    private boolean lagging;
    private int goodInRow;
    private long latencyMs = -1;

    ConnectionHealth(Settings settings) {
        this.intervalNanos = TimeUnit.MILLISECONDS.toNanos(settings.pingIntervalMs());
        this.thresholdNanos = TimeUnit.MILLISECONDS.toNanos(settings.lagThresholdMs());
        this.recoveryCount = settings.recoveryCount();
        this.timeoutNanos = TimeUnit.MILLISECONDS.toNanos(settings.timeoutMs());
    }

    /** 연결된 시각. 첫 핑은 바로 보낸다. */
    synchronized void start(long now) {
        lastReceived = now;
        lastPingSent = now - intervalNanos;
    }

    /** 어떤 메시지든 받았을 때. */
    synchronized void received(long now) {
        lastReceived = now;
    }

    /** 퐁을 받았을 때. 왕복 지연을 반영하고 랙 여부를 갱신한다. */
    synchronized void pong(long sentNanos, long now) {
        lastReceived = now;
        long rtt = Math.max(0, now - sentNanos);
        latencyMs = TimeUnit.NANOSECONDS.toMillis(rtt);
        if (waitingPong && sentNanos == pendingSent) waitingPong = false;
        if (rtt > thresholdNanos) {
            lagging = true;
            goodInRow = 0;
        } else if (lagging && ++goodInRow >= recoveryCount) {
            lagging = false;
            goodInRow = 0;
        }
    }

    /**
     * 주기 점검. 보낼 핑이 있으면 그 시각을 돌려주고, 없으면 null.
     * 퐁을 기준 시간보다 오래 기다리는 중이면 랙으로 본다.
     */
    synchronized Long tick(long now) {
        if (waitingPong && now - pendingSent > thresholdNanos) {
            lagging = true;
            goodInRow = 0;
        }
        if (!waitingPong && now - lastPingSent >= intervalNanos) {
            waitingPong = true;
            pendingSent = now;
            lastPingSent = now;
            return now;
        }
        return null;
    }

    /** 기준 시간 동안 아무것도 받지 못했는지. */
    synchronized boolean timedOut(long now) {
        return now - lastReceived > timeoutNanos;
    }

    synchronized boolean lagging() {
        return lagging;
    }

    /** 마지막 왕복 지연(ms). 측정 전이면 -1. */
    synchronized long latencyMs() {
        return latencyMs;
    }
}
