package com.team10.tetris.ui;

/** 줄이 사라지는 순간 보드가 한 번 밝게 빛났다가 사라지는 정도(0~1). */
final class GlowPulse {
    static final double PEAK = 0.9;
    static final int DURATION_MS = 350;
    /** 4줄 이상 지웠을 때(테트리스): 가장 밝게, 더 오래. */
    static final double TETRIS_PEAK = 1.0;
    static final int TETRIS_DURATION_MS = 900;
    private int remainingMs, durationMs = DURATION_MS;
    private double peak = PEAK;

    void start() { start(PEAK, DURATION_MS); }
    void startTetris() { start(TETRIS_PEAK, TETRIS_DURATION_MS); }
    private void start(double peak, int durationMs) { this.peak = peak; this.durationMs = durationMs; remainingMs = durationMs; }
    void advance(int ms) { remainingMs = Math.max(0, remainingMs - ms); }
    boolean active() { return remainingMs > 0; }
    double level() { return peak * remainingMs / durationMs; }
}
