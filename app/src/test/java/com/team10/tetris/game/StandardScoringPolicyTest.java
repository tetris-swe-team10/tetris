package com.team10.tetris.game;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StandardScoringPolicyTest {
    private final ScoringPolicy policy = new StandardScoringPolicy();

    @Test void dropIsOnePointPerCellAndTwoWhenFasterThanTheInitialInterval() {
        assertEquals(0, policy.dropPoints(0, 1000));
        assertEquals(7, policy.dropPoints(7, GameEngine.INITIAL_DROP_INTERVAL_MS));
        assertEquals(14, policy.dropPoints(7, GameEngine.INITIAL_DROP_INTERVAL_MS - 1));
    }

    @Test void lineClearIsOneTwoThreeFourLinesTimesTheLevel() {
        assertEquals(0, policy.linePoints(0, 3));
        assertEquals(100, policy.linePoints(1, 1));
        assertEquals(300, policy.linePoints(2, 1));
        assertEquals(500, policy.linePoints(3, 1));
        assertEquals(800, policy.linePoints(4, 1));
        assertEquals(2400, policy.linePoints(4, 3));
    }

    @Test void moreThanFourLinesCanOnlyHappenWithItemsAndAddThreeHundredEach() {
        assertEquals(1100, policy.linePoints(5, 1));
        assertEquals(1400, policy.linePoints(6, 1));
    }

    @Test void allClearBonusDependsOnTheClearedLinesAndLevel() {
        assertEquals(0, policy.allClearPoints(0, 1));
        assertEquals(800, policy.allClearPoints(1, 1));
        assertEquals(1200, policy.allClearPoints(2, 1));
        assertEquals(1800, policy.allClearPoints(3, 1));
        assertEquals(2000, policy.allClearPoints(4, 1));
        assertEquals(2000, policy.allClearPoints(6, 1));
        assertEquals(4000, policy.allClearPoints(4, 2));
    }
}
