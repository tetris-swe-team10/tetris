package com.team10.tetris.game;

/**
 * I 블록 가중치와 5줄마다 감소하는 낙하 간격(ms).
 * 가중치는 요구사항 2차 PDF 예시를 그대로 쓴다: 다른 블록 10일 때 Easy의 I는 12(20% 더), Hard의 I는 8(20% 덜)(D-022).
 */
public enum Difficulty {
    EASY("Easy", 12, 10, 80), NORMAL("Normal", 10, 10, 100), HARD("Hard", 8, 10, 120);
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
