package com.team10.tetris.net;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** 연결 점검 판정 (D-013). 시간을 직접 넣어 소켓 없이 확인한다. */
class ConnectionHealthTest {

    private static final long MS = 1_000_000L;

    private final ConnectionHealth health = new ConnectionHealth(ConnectionHealth.Settings.DEFAULT);

    @Test
    void defaultsFollowDecisionD013() {
        var settings = ConnectionHealth.Settings.DEFAULT;
        System.out.printf("[8-25/8-26] health rules: ping every %dms | round trip over %dms = LAGGING | cleared after %d normal answers in a row | no message for %dms = DISCONNECTED%n",
                settings.pingIntervalMs(), settings.lagThresholdMs(), settings.recoveryCount(), settings.timeoutMs());
        assertEquals(1_000, settings.pingIntervalMs());
        assertEquals(200, settings.lagThresholdMs());
        assertEquals(2, settings.recoveryCount());
        assertEquals(5_000, settings.timeoutMs());
        assertEquals(100, settings.checkEveryMs());
    }

    @Test
    void sendsFirstPingRightAwayAndOneAtATime() {
        health.start(0);
        assertEquals(0L, health.tick(0));
        assertNull(health.tick(1_500 * MS), "응답을 기다리는 동안 새 핑을 보내지 않음");
        health.pong(0, 1_600 * MS);
        assertEquals(1_700 * MS, health.tick(1_700 * MS));
    }

    @Test
    void waitsPingIntervalAfterAnswer() {
        health.start(0);
        health.tick(0);
        health.pong(0, 5 * MS);
        assertNull(health.tick(500 * MS));
        assertEquals(1_000 * MS, health.tick(1_000 * MS));
    }

    @Test
    void measuresLatency() {
        assertEquals(-1, health.latencyMs());
        health.start(0);
        health.tick(0);
        health.pong(0, 7 * MS);
        assertEquals(7, health.latencyMs());
        assertFalse(health.lagging());
    }

    @Test
    void slowAnswerIsLagAndTwoGoodAnswersRecover() {
        health.start(0);
        health.tick(0);
        health.pong(0, 250 * MS);
        System.out.printf("[8-25] answer #1 round trip %dms -> %s%n", health.latencyMs(), health.lagging() ? "LAGGING (warning shown)" : "normal");
        assertTrue(health.lagging(), "200ms 초과");

        health.tick(1_250 * MS);
        health.pong(1_250 * MS, 1_260 * MS);
        System.out.printf("[8-25] answer #2 round trip %dms -> %s%n", health.latencyMs(), health.lagging() ? "LAGGING (warning kept, 1 normal answer)" : "normal");
        assertTrue(health.lagging(), "한 번 정상으로는 아직 랙");

        health.tick(2_260 * MS);
        health.pong(2_260 * MS, 2_270 * MS);
        System.out.printf("[8-25] answer #3 round trip %dms -> %s%n", health.latencyMs(), health.lagging() ? "LAGGING" : "normal (2 normal answers in a row -> warning cleared)");
        assertFalse(health.lagging(), "2번 연속 정상이면 해제");
    }

    @Test
    void exactlyThresholdIsNotLag() {
        health.start(0);
        health.tick(0);
        health.pong(0, 200 * MS);
        assertFalse(health.lagging());
    }

    @Test
    void slowAnswerInBetweenResetsRecovery() {
        health.start(0);
        health.tick(0);
        health.pong(0, 300 * MS);
        health.tick(1_300 * MS);
        health.pong(1_300 * MS, 1_310 * MS);
        health.tick(2_310 * MS);
        health.pong(2_310 * MS, 2_600 * MS);
        health.tick(3_600 * MS);
        health.pong(3_600 * MS, 3_610 * MS);
        assertTrue(health.lagging(), "다시 느려지면 연속 횟수가 처음부터");
    }

    @Test
    void waitingTooLongForAnswerIsLag() {
        health.start(0);
        health.tick(0);
        health.tick(150 * MS);
        assertFalse(health.lagging());
        health.tick(201 * MS);
        assertTrue(health.lagging(), "응답을 200ms 넘게 기다리면 랙");
    }

    @Test
    void noMessageForFiveSecondsIsTimeout() {
        health.start(0);
        System.out.printf("[8-26] 5000ms after last message -> disconnected: %s | 5001ms -> disconnected: %s%n",
                health.timedOut(5_000 * MS) ? "YES" : "NO", health.timedOut(5_001 * MS) ? "YES" : "NO");
        assertFalse(health.timedOut(5_000 * MS));
        assertTrue(health.timedOut(5_001 * MS));

        health.received(4_000 * MS);
        assertFalse(health.timedOut(9_000 * MS), "받을 때마다 다시 계산");
        assertTrue(health.timedOut(9_001 * MS));
    }

    @Test
    void invalidSettingsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ConnectionHealth.Settings(0, 200, 2, 5000));
        assertThrows(IllegalArgumentException.class, () -> new ConnectionHealth.Settings(1000, 200, 0, 5000));
    }
}
