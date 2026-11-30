package com.team10.tetris.game;
public interface ScoringPolicy {
    int dropPoints(int distance, int dropIntervalMs);
    default int dropPoints(int distance, int dropIntervalMs, int initialIntervalMs) {
        return dropPoints(distance, dropIntervalMs);
    }
    /** level은 줄을 지우기 직전의 레벨(1부터). 레벨이 오를수록 같은 줄 수의 점수가 커진다. */
    int linePoints(int clearedLines, int level);
    /** 줄을 지운 뒤 보드가 완전히 비었을 때 더해지는 보너스. */
    int allClearPoints(int clearedLines, int level);
}
