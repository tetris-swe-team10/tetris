package com.team10.tetris.game;

/** I 블록 가중치와 5줄마다 감소하는 낙하 간격(ms). */
public enum Difficulty {
    EASY("Easy", 36, 29, 80), NORMAL("Normal", 30, 30, 100), HARD("Hard", 24, 31, 120);
    private final String label;
    private final int iWeight;
    private final int otherWeight;
    private final int speedStepMs;
    Difficulty(String label, int iWeight, int otherWeight, int speedStepMs) {
        this.label = label; this.iWeight = iWeight; this.otherWeight = otherWeight; this.speedStepMs = speedStepMs;
    }
    public int weight(TetrominoType type) { return type == TetrominoType.I ? iWeight : otherWeight; }
    public int speedStepMs() { return speedStepMs; }
    @Override public String toString() { return label; }
}
