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

    @Test void actualIProbabilityIsTwentyPercentAboveOrBelowNormal() {
        double[] expectedI = {1.2 / 7, 1.0 / 7, 0.8 / 7};
        for (Difficulty difficulty : Difficulty.values()) {
            double expected = expectedI[difficulty.ordinal()];
            int total = 0;
            for (TetrominoType type : TetrominoType.values()) total += difficulty.weight(type);
            assertEquals(expected, (double) difficulty.weight(TetrominoType.I) / total, 1e-12);
            var generator = new WeightedPieceGenerator(difficulty, new Random(20261128));
            int count = 0;
            for (int i = 0; i < 100_000; i++) if (generator.next().getType() == TetrominoType.I) count++;
            assertTrue(Math.abs(count / 100_000.0 - expected) <= expected * 0.05);
        }
    }
}
