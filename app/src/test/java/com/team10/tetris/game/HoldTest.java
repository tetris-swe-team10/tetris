package com.team10.tetris.game;

import static org.junit.jupiter.api.Assertions.*;

import com.team10.tetris.game.item.LineClearItem;
import java.util.List;
import org.junit.jupiter.api.Test;

class HoldTest {
    /** 첫 NEXT부터 차례로 나오는 블록 종류. */
    private static GameEngine engine(Board board, Tetromino current, GameMode mode, TetrominoType... upcoming) {
        var queue = new java.util.ArrayDeque<>(List.of(upcoming));
        return new GameEngine(board, current, new GameConfig(mode, Difficulty.NORMAL),
                () -> new Tetromino(queue.isEmpty() ? TetrominoType.O : queue.poll(), 0, 3), new StandardScoringPolicy());
    }

    private static GameEngine normal(TetrominoType current, TetrominoType... upcoming) {
        return engine(new Board(), new Tetromino(current, 0, 3), GameMode.NORMAL, upcoming);
    }

    @Test void holdSwapsTheCurrentBlockWithNextAndLeavesTheHoldSlotEmpty() {
        GameEngine game = normal(TetrominoType.T, TetrominoType.O, TetrominoType.I, TetrominoType.S);
        assertTrue(game.hold());
        assertNull(game.getHoldBlock(), "보관 칸은 계속 비어 있다");
        assertEquals(TetrominoType.O, game.getCurrentBlock().getType(), "NEXT였던 블록이 내려온다");
        assertEquals(TetrominoType.T, game.getNextBlock().getType(), "현재 블록이 NEXT 자리로 돌아간다");
        GameSnapshot snapshot = game.snapshot();
        assertNull(snapshot.holdBlock());
        assertTrue(snapshot.holdUsed());
        game.hardDrop();                   // O 고정 → NEXT로 돌아갔던 T가 나온다
        assertEquals(TetrominoType.T, game.getCurrentBlock().getType());
        assertEquals(TetrominoType.I, game.getNextBlock().getType(), "블록 순서는 한 칸도 소모·변경되지 않는다");
    }

    @Test void swappedBlockComesBackAtTheTopWithoutRotation() {
        GameEngine game = normal(TetrominoType.T, TetrominoType.O, TetrominoType.I);
        game.rotateClockwise();
        game.moveRight();
        game.hold();
        game.hardDrop();
        Tetromino back = game.getCurrentBlock();
        assertEquals(TetrominoType.T, back.getType());
        assertEquals(0, back.getRow());
        assertEquals(3, back.getCol());
        assertEquals(0, back.getRotation(), "회전과 위치는 처음 상태로 돌아온다");
    }

    @Test void holdCannotBeUsedTwiceForTheSameBlockButIsFreedWhenTheNextBlockAppears() {
        GameEngine game = normal(TetrominoType.T, TetrominoType.O, TetrominoType.I, TetrominoType.S);
        assertTrue(game.hold());
        assertFalse(game.hold(), "같은 블록에서 연속 사용 불가");
        assertEquals(TetrominoType.O, game.getCurrentBlock().getType());
        game.hardDrop();
        assertFalse(game.isHoldUsed(), "다음 블록이 나오면 다시 쓸 수 있다");
        assertTrue(game.hold());
    }

    @Test void itemPiecesCannotBeHeld() {
        Tetromino piece = new Tetromino(TetrominoType.I, 0, 3);
        piece.attachItem(new LineClearItem(), 0, 0);
        GameEngine game = engine(new Board(), piece, GameMode.ITEM, TetrominoType.O);
        assertFalse(game.canHold());
        assertFalse(game.hold());
        assertSame(piece, game.getCurrentBlock());
        assertNull(game.getHoldBlock());
    }

    @Test void holdOnlyWorksWhilePlaying() {
        GameEngine game = normal(TetrominoType.T, TetrominoType.O);
        game.pause();
        assertFalse(game.hold());
        game.resume();
        assertTrue(game.hold());
    }

    @Test void noRoomForTheNextBlockEndsTheGame() {
        Board board = new Board();
        board.setCell(1, 3, 1);               // O의 생성 칸(1행 3열)을 막는다. T는 이 칸을 쓰지 않는다.
        GameEngine game = engine(board, new Tetromino(TetrominoType.T, 0, 3), GameMode.NORMAL, TetrominoType.O);
        assertTrue(game.hold());
        assertEquals(GameState.GAME_OVER, game.getState());
    }

    @Test void controllerResetsTheFallClockWhenTheBlockIsSwapped() {
        GameEngine game = normal(TetrominoType.T, TetrominoType.O, TetrominoType.I);
        GameController controller = new GameController(game);
        controller.advance(900);
        controller.handle(GameCommand.HOLD);
        controller.advance(900);
        assertEquals(0, game.getCurrentBlock().getRow(), "교체한 블록은 새로 1초를 센다");
        controller.advance(100);
        assertEquals(1, game.getCurrentBlock().getRow());
    }
}
