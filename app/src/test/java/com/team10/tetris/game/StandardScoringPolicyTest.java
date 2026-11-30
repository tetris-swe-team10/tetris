package com.team10.tetris.game;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StandardScoringPolicyTest {
    private final ScoringPolicy policy = new StandardScoringPolicy();

    @Test void dropIsOnePointPerCellAndTwoWhenFasterThanTheInitialInterval() {
        System.out.printf("[2-28] 7-row drop: base speed %d pt | accelerated (interval %dms) %d pt%n",
                policy.dropPoints(7, GameEngine.INITIAL_DROP_INTERVAL_MS),
                GameEngine.INITIAL_DROP_INTERVAL_MS - 1, policy.dropPoints(7, GameEngine.INITIAL_DROP_INTERVAL_MS - 1));
        assertEquals(0, policy.dropPoints(0, 1000));
        assertEquals(7, policy.dropPoints(7, GameEngine.INITIAL_DROP_INTERVAL_MS));
        assertEquals(14, policy.dropPoints(7, GameEngine.INITIAL_DROP_INTERVAL_MS - 1));
    }

    @Test void lineClearIsOneTwoThreeFourLinesTimesTheLevel() {
        System.out.printf("[2-28] line clear points (level 1): 1 line %d | 2 lines %d | 3 lines %d | 4 lines %d | 4 lines at level 3 -> %d%n",
                policy.linePoints(1, 1), policy.linePoints(2, 1), policy.linePoints(3, 1), policy.linePoints(4, 1),
                policy.linePoints(4, 3));
        assertEquals(0, policy.linePoints(0, 3));
        assertEquals(100, policy.linePoints(1, 1));
        assertEquals(300, policy.linePoints(2, 1));
        assertEquals(500, policy.linePoints(3, 1));
        assertEquals(800, policy.linePoints(4, 1));
        assertEquals(2400, policy.linePoints(4, 3));
    }

    @Test void moreThanFourLinesCanOnlyHappenWithItemsAndAddThreeHundredEach() {
        System.out.printf("[2-28] more than 4 lines (items): 4 lines %d -> 5 lines %d -> 6 lines %d (+300 per line)%n",
                policy.linePoints(4, 1), policy.linePoints(5, 1), policy.linePoints(6, 1));
        assertEquals(1100, policy.linePoints(5, 1));
        assertEquals(1400, policy.linePoints(6, 1));
    }

    @Test void allClearBonusDependsOnTheClearedLinesAndLevel() {
        System.out.printf("[2-28] all-clear bonus (level 1): 1 line %d | 2 lines %d | 3 lines %d | 4 lines %d | 4 lines at level 2 -> %d%n",
                policy.allClearPoints(1, 1), policy.allClearPoints(2, 1), policy.allClearPoints(3, 1),
                policy.allClearPoints(4, 1), policy.allClearPoints(4, 2));
        assertEquals(0, policy.allClearPoints(0, 1));
        assertEquals(800, policy.allClearPoints(1, 1));
        assertEquals(1200, policy.allClearPoints(2, 1));
        assertEquals(1800, policy.allClearPoints(3, 1));
        assertEquals(2000, policy.allClearPoints(4, 1));
        assertEquals(2000, policy.allClearPoints(6, 1));
        assertEquals(4000, policy.allClearPoints(4, 2));
    }
}
