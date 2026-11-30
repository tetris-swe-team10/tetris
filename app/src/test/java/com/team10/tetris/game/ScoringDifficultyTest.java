package com.team10.tetris.game;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

class ScoringDifficultyTest {
    private GameEngine engine(Board board, Tetromino block, Difficulty difficulty) {
        return new GameEngine(board, block, new GameConfig(GameMode.NORMAL, difficulty),
                () -> new Tetromino(TetrominoType.O, 0, 3), new StandardScoringPolicy());
    }
    private GameEngine landingEngine(int count, Difficulty difficulty) {
        Board board = new Board();
        for (int row = Board.HEIGHT - count; row < Board.HEIGHT; row++) {
            for (int col = 0; col < Board.WIDTH; col++) if (col != 4) board.setCell(row, col, 1);
        }
        Tetromino block = new Tetromino(TetrominoType.I, 16, 4);
        block.rotateClockwise();
        return engine(board, block, difficulty);
    }

    @Test void automaticAndManualDropHaveTheSamePoints() {
        GameEngine automatic = engine(new Board(), new Tetromino(TetrominoType.T, 0, 3), Difficulty.NORMAL);
        GameEngine manual = engine(new Board(), new Tetromino(TetrominoType.T, 0, 3), Difficulty.NORMAL);
        automatic.tick(); manual.moveDown();
        System.out.printf("[2-26] 1-row automatic drop %d pt | 1-row manual (DOWN key) drop %d pt -> %s%n",
                automatic.getScore(), manual.getScore(), automatic.getScore() == manual.getScore() ? "SAME" : "DIFFERENT");
        assertEquals(1, automatic.getScore());
        assertEquals(automatic.getScore(), manual.getScore());
        manual.moveLeft(); manual.rotateClockwise();
        System.out.printf("[2-26] after LEFT move and rotation, score is still %d pt (no points without dropping)%n", manual.getScore());
        assertEquals(1, manual.getScore());
    }

    @Test void hardDropCountsOnlySuccessfulDistanceAndLocksOnce() {
        GameEngine game = engine(new Board(), new Tetromino(TetrominoType.O, 0, 3), Difficulty.NORMAL);
        assertEquals(18, game.hardDrop());
        assertEquals(18, game.getScore());
        assertEquals(1, game.getBoard().getCell(19, 3));
        assertEquals(0, game.getCurrentBlock().getRow());
    }

    @Test void acceleratedDropAddsOnePointPerCell() {
        GameEngine game = engine(new Board(), new Tetromino(TetrominoType.O, 0, 3), Difficulty.EASY);
        game.increaseSpeed();
        game.tick();
        System.out.printf("[2-28] accelerated (drop interval %dms < base %dms) 1-row drop -> %d pt (2x the base 1 pt)%n",
                game.getDropIntervalMs(), GameEngine.INITIAL_DROP_INTERVAL_MS, game.getScore());
        assertEquals(2, game.getScore());
    }

    @Test void pendingRowsRemainUntilAnimationCompletesAndAreScoredOnce() {
        GameEngine game = landingEngine(2, Difficulty.NORMAL);
        Tetromino next = game.getNextBlock();
        game.moveDown();
        assertEquals(GameState.CLEARING, game.getState());
        assertEquals(List.of(18, 19), game.snapshot().clearingRows());
        assertNull(game.snapshot().currentBlock());
        assertEquals(1, game.snapshot().cells().get(19).get(0));
        assertEquals(0, game.getScore());
        assertEquals(0, game.getTotalClearedLines());
        assertFalse(game.moveLeft());
        assertFalse(game.moveRight());
        assertFalse(game.rotateClockwise());
        assertFalse(game.moveDown());
        assertFalse(game.spawnBlock());
        assertEquals(0, game.hardDrop());
        game.advanceClear(299);
        assertEquals(GameState.CLEARING, game.getState());
        game.advanceClear(1);
        assertEquals(GameState.PLAYING, game.getState());
        assertEquals(300, game.getScore());
        assertEquals(2, game.getTotalClearedLines());
        assertEquals(next, game.getCurrentBlock());
        assertEquals(0, game.getBoard().getCell(19, 0));
        game.advanceClear(1000);
        assertEquals(300, game.getScore());
    }

    @Test void pausePreservesClearPhaseAndRemainingAnimationTime() {
        GameEngine game = landingEngine(1, Difficulty.NORMAL);
        game.moveDown();
        game.advanceClear(100);
        game.pause(); game.pause();
        game.advanceClear(1000); game.tick();
        assertEquals(GameState.PAUSED, game.getState());
        assertEquals(List.of(19), game.snapshot().clearingRows());
        assertEquals(0, game.getScore());
        game.resume();
        assertEquals(GameState.CLEARING, game.getState());
        game.advanceClear(199);
        assertEquals(GameState.CLEARING, game.getState());
        game.advanceClear(1);
        assertEquals(100, game.getScore());
    }

    @Test void difficultyChangesSpeedAtFiveLinesAndKeepsTheMinimum() {
        for (Difficulty difficulty : Difficulty.values()) {
            GameEngine game = landingEngine(4, difficulty);
            game.moveDown(); game.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
            assertEquals(1000, game.getDropIntervalMs());
            // 아래 한 줄을 추가로 지우면 누적5줄 경계를 넘는다.
            Board board = game.getBoard();
            for (int col = 0; col < Board.WIDTH; col++) board.setCell(19, col, col < 3 || col > 6 ? 1 : 0);
            game.setCurrentBlock(new Tetromino(TetrominoType.I, 19, 3));
            game.moveDown(); game.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
            int expected = switch (difficulty) { case EASY -> 920; case NORMAL -> 900; case HARD -> 880; };
            assertEquals(expected, game.getDropIntervalMs());
            for (int i = 0; i < 20; i++) game.increaseSpeed();
            assertEquals(200, game.getDropIntervalMs());
        }
    }

    @Test void snapshotIsImmutableAndDoesNotChangeWithTheEngine() {
        GameEngine game = engine(new Board(), new Tetromino(TetrominoType.O, 0, 3), Difficulty.NORMAL);
        GameSnapshot snapshot = game.snapshot();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.cells().get(0).set(0, 1));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.currentBlock().shape().get(0).clear());
        game.tick(); game.getBoard().setCell(19, 9, 1);
        assertEquals(0, snapshot.currentBlock().row());
        assertEquals(0, snapshot.cells().get(19).get(9));
        assertEquals(0, snapshot.score());
    }

    @Test void initialAndNextPiecesUseTheInjectedGenerator() {
        int[] calls = {0};
        GameEngine game = new GameEngine(new Board(), null, GameConfig.DEFAULT,
                () -> new Tetromino(calls[0]++ == 0 ? TetrominoType.I : TetrominoType.Z, 0, 3),
                new StandardScoringPolicy());
        assertEquals(TetrominoType.I, game.getCurrentBlock().getType());
        assertEquals(TetrominoType.Z, game.getNextBlock().getType());
        assertEquals(2, calls[0]);
    }

    @Test void spawnFailureAfterClearGivesGameOverAndStopsScoring() {
        GameEngine game = landingEngine(1, Difficulty.NORMAL);
        game.getBoard().setCell(0, 3, 1);
        game.moveDown();
        // 줄 압축 후 O 블록의 생성 위치인 row1을 막는다.
        game.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
        assertEquals(GameState.GAME_OVER, game.getState());
        game.resume(); game.tick(); game.hardDrop();
        assertEquals(100, game.getScore());
    }

    @Test void invalidInitialPlacementStartsAsGameOver() {
        Board board = new Board(); board.setCell(0, 3, 1);
        GameEngine game = engine(board, new Tetromino(TetrominoType.O, 0, 3), Difficulty.NORMAL);
        assertTrue(game.isGameOver());
        assertFalse(game.moveDown());
        assertEquals(0, game.getScore());
    }

    /** 요구사항 R2 5쪽: 실제 게임의 블럭 생성 코드로 1,000번 이상 뽑아 설정 확률과 ±5% 이내인지 확인한다(상대 오차, D-016). */
    @Test void actualGameGeneratorMatchesAllDifficultyDistributions() {
        int samples = 100_000;
        List<String> failures = new java.util.ArrayList<>();
        String line = "=".repeat(78);
        System.out.println();
        System.out.println(line);
        System.out.printf("  [Unit test] real game generator block distribution | %,d blocks per difficulty | fixed seed 20261009%n", samples);
        System.out.println("  Rule: within 5% relative error of configured probability (allowed = configured x 0.95 ~ x 1.05)");
        System.out.println(line);
        for (Difficulty difficulty : Difficulty.values()) {
            GameEngine game = new GameEngine(new Board(), null, new GameConfig(GameMode.NORMAL, difficulty),
                    new WeightedPieceGenerator(difficulty, new Random(20261009)), new StandardScoringPolicy());
            int[] counts = new int[TetrominoType.values().length];
            for (int i = 0; i < samples; i++) counts[game.createRandomTetromino().getType().ordinal()]++;
            int totalWeight = java.util.Arrays.stream(TetrominoType.values()).mapToInt(difficulty::weight).sum();
            System.out.println();
            System.out.printf("[%s]  I weight %d | other block weight %d | total weight %d%n", difficulty,
                    difficulty.weight(TetrominoType.I), difficulty.weight(TetrominoType.O), totalWeight);
            System.out.println("  Block Weight     Count  Config(%)  Actual(%)  Allowed(%)        RelErr    Result");
            System.out.println("  " + "-".repeat(76));
            for (TetrominoType type : TetrominoType.values()) {
                double expected = (double) difficulty.weight(type) / totalWeight;
                double observed = (double) counts[type.ordinal()] / samples;
                double relative = Math.abs(observed - expected) / expected;
                boolean pass = relative <= 0.05;
                System.out.printf("  %-4s  %6d  %,8d   %7.2f   %7.2f   %6.2f ~ %6.2f     %5.2f%%     %s%s%n",
                        type, difficulty.weight(type), counts[type.ordinal()], 100 * expected, 100 * observed,
                        100 * expected * 0.95, 100 * expected * 1.05, 100 * relative, pass ? "PASS" : "FAIL",
                        type == TetrominoType.I ? "   <- I block" : "");
                if (!pass) failures.add(difficulty + " " + type + ": " + observed + " expected " + expected);
            }
        }
        System.out.println();
        System.out.println(failures.isEmpty() ? "  RESULT: PASS | all 7 blocks for all 3 difficulties" : "  RESULT: FAIL " + failures);
        System.out.println(line);
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test void weightedSelectionUsesEveryIntervalBoundary() {
        for (Difficulty difficulty : Difficulty.values()) {
            int total = java.util.Arrays.stream(TetrominoType.values()).mapToInt(difficulty::weight).sum();
            int[] counts = new int[7];
            // 각 정수 ticket을 정확히 한번씩 선택한다. 실제 next()의 구간 경계를 검사.
            for (int ticket = 0; ticket < total; ticket++) {
                final int chosen = ticket;
                Random random = new Random() {
                    @Override public int nextInt(int bound) { assertEquals(total, bound); return chosen; }
                };
                counts[new WeightedPieceGenerator(difficulty, random).next().getType().ordinal()]++;
            }
            for (TetrominoType type : TetrominoType.values())
                assertEquals(difficulty.weight(type), counts[type.ordinal()]);
        }
    }

    @Test void controllerHandlesTimePauseAndBlockedClearInputs() {
        GameEngine game = landingEngine(1, Difficulty.NORMAL);
        GameController controller = new GameController(game);
        controller.handle(GameCommand.DOWN);
        controller.advance(100);
        controller.pause();
        controller.advance(10_000);
        controller.handle(GameCommand.HARD_DROP);
        assertEquals(0, game.getScore());
        controller.resume(); controller.advance(200);
        assertEquals(100, game.getScore());
        controller.advance(999);
        assertEquals(0, game.getCurrentBlock().getRow());
        controller.advance(1);
        assertEquals(1, game.getCurrentBlock().getRow());
        assertEquals(101, game.getScore());
    }

    @Test void boardRemovalPreservesNonAdjacentRowsAndDeduplicates() {
        Board board = new Board();
        board.setCell(15, 0, 5); board.setCell(17, 0, 7); board.setCell(19, 0, 9);
        assertEquals(2, board.removeRows(List.of(16, 18, 18)));
        assertEquals(9, board.getCell(19, 0));
        assertEquals(7, board.getCell(18, 0));
        assertEquals(5, board.getCell(17, 0));
        assertThrows(IllegalArgumentException.class, () -> board.removeRows(List.of(19, 20)));
        assertEquals(9, board.getCell(19, 0));
    }

    @Test void manualLandingResetsTheNextBlocksGravityClock() {
        GameEngine game = engine(new Board(), new Tetromino(TetrominoType.O, 18, 3), Difficulty.NORMAL);
        GameController controller = new GameController(game);
        controller.advance(900);
        controller.handle(GameCommand.DOWN);
        controller.advance(100);
        assertEquals(0, game.getCurrentBlock().getRow());
        controller.advance(900);
        assertEquals(1, game.getCurrentBlock().getRow());
    }
}
