package com.team10.tetris.controller;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoloGameSessionTest {
    @Test
    void reportsGameOverExactlyOnceAfterSpawnIsBlocked() {
        Board board = new Board();
        for (int col = 3; col <= 6; col++) {
            board.setCell(0, col, 1);
            board.setCell(1, col, 1);
        }
        GameEngine engine = new GameEngine(board, new Tetromino(TetrominoType.T, 18, 4));
        SoloGameSession session = new SoloGameSession(engine, elapsed -> { });

        assertFalse(session.reportGameOver());

        engine.hardDrop();
        session.advance(GameEngine.LINE_CLEAR_DURATION_MS);
        assertTrue(engine.isGameOver());
        assertTrue(session.reportGameOver());
        assertFalse(session.reportGameOver());
    }
}
