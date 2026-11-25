package com.team10.tetris.game.versus;

/** AI 대전 난이도. 조작 간격이 짧을수록, 실수 확률이 낮을수록 강하다. */
public enum AiLevel {
    EASY("Easy", 450, 0.35), NORMAL("Normal", 220, 0.10), HARD("Hard", 80, 0.0);

    private final String label;
    private final int actionIntervalMs;
    private final double mistakeChance;

    AiLevel(String label, int actionIntervalMs, double mistakeChance) {
        this.label = label; this.actionIntervalMs = actionIntervalMs; this.mistakeChance = mistakeChance;
    }
    /** 키 하나(이동·회전·드롭)를 누르는 간격(ms). */
    public int actionIntervalMs() { return actionIntervalMs; }
    /** 최선 대신 상위 3곳 중 하나를 고를 확률. */
    public double mistakeChance() { return mistakeChance; }
    @Override public String toString() { return label; }
}
