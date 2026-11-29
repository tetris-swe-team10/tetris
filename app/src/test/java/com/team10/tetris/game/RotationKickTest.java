package com.team10.tetris.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RotationKickTest {
    @Test void verticalIAtTheRightWallMovesLeftAndRotates() {
        Tetromino piece = new Tetromino(TetrominoType.I, 5, Board.WIDTH - 1);
        piece.rotateClockwise();
        GameEngine engine = new GameEngine(GameConfig.DEFAULT);
        engine.setCurrentBlock(piece);

        assertTrue(engine.rotateClockwise());
        assertEquals(Board.WIDTH - 4, piece.getCol());
        assertEquals(5, piece.getRow());
        assertEquals(2, piece.getRotation());
        assertTrue(engine.getBoard().canPlace(piece));
    }

    @Test void blockedRotationMovesSidewaysToAnEmptyPosition() {
        GameEngine engine = new GameEngine(GameConfig.DEFAULT);
        Board board = engine.getBoard();
        board.setCell(8, 4, 1);
        Tetromino piece = new Tetromino(TetrominoType.I, 5, 4);
        engine.setCurrentBlock(piece);

        assertTrue(engine.rotateClockwise());
        assertEquals(3, piece.getCol());
        assertEquals(5, piece.getRow());
        assertEquals(1, piece.getRotation());
        assertTrue(board.canPlace(piece));
        assertFalse(board.isEmpty(8, 4));
    }
}
