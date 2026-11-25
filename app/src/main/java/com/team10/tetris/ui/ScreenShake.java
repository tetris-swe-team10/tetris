package com.team10.tetris.ui;

/** 화면을 위아래로 흔드는 값. 시간이 지나며 점점 약해진다. JavaFX에 의존하지 않는다. */
final class ScreenShake {
    /** 블록이 내려앉을 때. */
    static final double LAND_PX = 3;
    static final int LAND_MS = 130;
    /** 줄이 지워질 블록이 내려앉을 때. */
    static final double CLEAR_PX = 9;
    static final int CLEAR_MS = 280;
    private static final double HZ = 16;

    private double amplitude;
    private int durationMs, elapsedMs;

    /** 더 약한 흔들림은 진행 중인 강한 흔들림을 덮지 않는다. */
    void start(double amplitudePx, int durationMs) {
        if (active() && amplitudePx < remainingAmplitude()) return;
        this.amplitude = amplitudePx;
        this.durationMs = durationMs;
        this.elapsedMs = 0;
    }

    void advance(int ms) { if (active()) elapsedMs = Math.min(durationMs, elapsedMs + ms); }

    boolean active() { return elapsedMs < durationMs; }

    private double remainingAmplitude() { return amplitude * (1 - (double) elapsedMs / durationMs); }

    /** 위(−)·아래(+)로 흔들리는 세로 이동량(px). */
    double offsetY() {
        return active() ? remainingAmplitude() * Math.sin(2 * Math.PI * HZ * elapsedMs / 1000.0) : 0;
    }
}
