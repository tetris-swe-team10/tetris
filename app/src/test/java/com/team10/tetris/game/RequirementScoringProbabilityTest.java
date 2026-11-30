package com.team10.tetris.game;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RequirementScoringProbabilityTest {
    @Test void dropBonusUsesEachSelectedStartingSpeed() {
        for (int initial : new int[]{750, 1000, 1250}) {
            GameEngine game = new GameEngine(new Board(), new Tetromino(TetrominoType.O, 0, 3));
            game.setBaseDropIntervalMs(initial);
            int before = game.getScore();
            game.moveDown();
            assertEquals(1, game.getScore() - before);
            game.increaseSpeed();
            before = game.getScore();
            game.moveDown();
            assertEquals(2, game.getScore() - before);
        }
    }

    /** 요구사항 2-19·2-20(R2 p3·4): 다른 블록 가중치 10일 때 I는 Easy 12(20% 더)·Hard 8(20% 덜). 기대 확률은 구현과 따로 적는다. */
    @Test void iWeightIsTwentyPercentAboveOrBelowOtherBlocksAsInRequirementExample() {
        int[] expectedIWeight = {12, 10, 8};
        double[] expectedI = {12.0 / 72, 10.0 / 70, 8.0 / 68};
        for (Difficulty difficulty : Difficulty.values()) {
            double expected = expectedI[difficulty.ordinal()];
            int total = 0;
            for (TetrominoType type : TetrominoType.values()) {
                total += difficulty.weight(type);
                if (type != TetrominoType.I) assertEquals(10, difficulty.weight(type), difficulty + " " + type);
            }
            assertEquals(expectedIWeight[difficulty.ordinal()], difficulty.weight(TetrominoType.I), difficulty + " I");
            assertEquals(expected, (double) difficulty.weight(TetrominoType.I) / total, 1e-12);
            var generator = new WeightedPieceGenerator(difficulty, new Random(20261128));
            int count = 0;
            for (int i = 0; i < 100_000; i++) if (generator.next().getType() == TetrominoType.I) count++;
            System.out.printf("[I-block probability] %-6s weight I=%d / others=10 | expected %.2f%% | %d of 100,000 = %.2f%%%n",
                    difficulty, difficulty.weight(TetrominoType.I), expected * 100, count, count / 1_000.0);
            assertTrue(Math.abs(count / 100_000.0 - expected) <= expected * 0.05);
        }
    }
}
