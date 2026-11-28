package com.team10.tetris.game;

/**
 * 가이드라인식 점수. 낙하는 한 칸당 1점(속도가 초기 간격보다 빨라지면 2점)이며 자동·아래 키·하드 드롭이 같다.
 * 줄 삭제는 1/2/3/4줄 = 100/300/500/800점, 올 클리어는 800/1200/1800/2000점이며 둘 다 레벨을 곱한다.
 * 아이템으로 4줄보다 많이 지우면 4줄 점수에 줄마다 300점을 더하고, 올 클리어는 4줄 값을 쓴다.
 */
public final class StandardScoringPolicy implements ScoringPolicy {
    private static final int[] LINE_POINTS = {0, 100, 300, 500, 800};
    private static final int[] ALL_CLEAR_POINTS = {0, 800, 1200, 1800, 2000};
    private static final int EXTRA_LINE_POINTS = 300;

    @Override public int dropPoints(int distance, int dropIntervalMs) {
        return dropPoints(distance, dropIntervalMs, GameEngine.INITIAL_DROP_INTERVAL_MS);
    }
    @Override public int dropPoints(int distance, int dropIntervalMs, int initialIntervalMs) {
        return distance * (dropIntervalMs < initialIntervalMs ? 2 : 1);
    }
    @Override public int linePoints(int clearedLines, int level) {
        if (clearedLines <= 0) return 0;
        int base = clearedLines < LINE_POINTS.length ? LINE_POINTS[clearedLines]
                : LINE_POINTS[4] + (clearedLines - 4) * EXTRA_LINE_POINTS;
        return base * level;
    }
    @Override public int allClearPoints(int clearedLines, int level) {
        if (clearedLines <= 0) return 0;
        return ALL_CLEAR_POINTS[Math.min(clearedLines, 4)] * level;
    }
}
