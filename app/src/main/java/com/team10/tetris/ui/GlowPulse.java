package com.team10.tetris.ui;

/** 줄이 사라지는 순간 보드가 한 번 밝게 빛났다가 사라지는 정도(0~1). */
final class GlowPulse {
    static final double PEAK = 0.9;
    static final int DURATION_MS = 350;
    private int remainingMs;

    void start() { remainingMs = DURATION_MS; }
    void advance(int ms) { remainingMs = Math.max(0, remainingMs - ms); }
    boolean active() { return remainingMs > 0; }
    double level() { return PEAK * remainingMs / DURATION_MS; }
}
