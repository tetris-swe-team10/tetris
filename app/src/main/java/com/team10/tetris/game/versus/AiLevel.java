package com.team10.tetris.game.versus;

/** AI 대전 난이도. 조작 간격이 짧을수록, 실수 확률이 낮을수록 강하다. */
public enum AiLevel {
    EASY("Easy", 450, 0.35, false), NORMAL("Normal", 220, 0.10, true), HARD("Hard", 80, 0.0, true);

    private final String label;
    private final int actionIntervalMs;
    private final double mistakeChance;
    private final boolean usesHold;

    AiLevel(String label, int actionIntervalMs, double mistakeChance, boolean usesHold) {
        this.label = label; this.actionIntervalMs = actionIntervalMs; this.mistakeChance = mistakeChance;
        this.usesHold = usesHold;
    }
    /** 키 하나(이동·회전·드롭)를 누르는 간격(ms). */
    public int actionIntervalMs() { return actionIntervalMs; }
    /** 보관(Hold)을 쓰는지. Easy는 쓰지 않는다. */
    public boolean usesHold() { return usesHold; }
    /** 최선 대신 상위 3곳 중 하나를 고를 확률. */
    public double mistakeChance() { return mistakeChance; }
    @Override public String toString() { return label; }
}
