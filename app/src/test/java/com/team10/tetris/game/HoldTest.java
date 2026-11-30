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

    @Test void firstHoldStoresTheCurrentBlockAndTakesTheNextOne() {
        GameEngine game = normal(TetrominoType.T, TetrominoType.O, TetrominoType.I, TetrominoType.S);
        assertNull(game.getHoldBlock());
        assertTrue(game.hold());
        assertEquals(TetrominoType.T, game.getHoldBlock().getType());
        assertEquals(TetrominoType.O, game.getCurrentBlock().getType());
        assertEquals(TetrominoType.I, game.getNextBlock().getType());
        GameSnapshot snapshot = game.snapshot();
        assertEquals(TetrominoType.T, snapshot.holdBlock().type());
        assertTrue(snapshot.holdUsed());
    }

    @Test void holdingWithAHeldBlockTakesItOutEmptiesTheSlotAndPushesNextBack() {
        // 현재 I를 보관 → 현재 T, NEXT O. T를 놓으면 현재 O, NEXT S, 보관 I.
        GameEngine game = normal(TetrominoType.I, TetrominoType.T, TetrominoType.O, TetrominoType.S, TetrominoType.Z);
        game.hold();
        game.hardDrop();
        assertEquals(TetrominoType.O, game.getCurrentBlock().getType());
        assertEquals(TetrominoType.S, game.getNextBlock().getType());
        assertEquals(TetrominoType.I, game.getHoldBlock().getType());

        assertTrue(game.hold());
        assertEquals(TetrominoType.I, game.getCurrentBlock().getType(), "보관 블록이 현재가 된다");
        assertEquals(TetrominoType.O, game.getNextBlock().getType(), "현재 블록이 NEXT로 간다");
        assertNull(game.getHoldBlock(), "보관 칸은 다시 빈다");
        game.hardDrop();                  // I 고정 → O, 그 뒤에 밀려난 S, 그 뒤에 Z
        assertEquals(TetrominoType.O, game.getCurrentBlock().getType());
        assertEquals(TetrominoType.S, game.getNextBlock().getType(), "원래 NEXT였던 블록은 뒤로 밀려 그대로 나온다");
        game.hardDrop();
        assertEquals(TetrominoType.S, game.getCurrentBlock().getType());
        assertEquals(TetrominoType.Z, game.getNextBlock().getType());
    }

    @Test void holdCannotBeUsedTwiceForTheSameBlockButIsFreedWhenTheNextBlockAppears() {
        GameEngine game = normal(TetrominoType.T, TetrominoType.O, TetrominoType.I, TetrominoType.S);
        assertTrue(game.hold());
        assertFalse(game.hold(), "같은 블록에서 연속 보관 불가");
        assertEquals(TetrominoType.O, game.getCurrentBlock().getType());
        game.hardDrop();
        assertEquals(TetrominoType.I, game.getCurrentBlock().getType());
        assertFalse(game.isHoldUsed(), "다음 블록이 나오면 다시 보관할 수 있다");
        assertTrue(game.hold());
    }

    @Test void takenOutBlockComesBackAtTheTopWithoutRotation() {
        GameEngine game = normal(TetrominoType.T, TetrominoType.O, TetrominoType.I, TetrominoType.S);
        game.rotateClockwise();
        game.moveRight();
        game.hold();                       // T 보관, O가 현재
        game.hardDrop();                   // O 고정 → I 등장
        assertTrue(game.hold());           // 보관 중이던 T가 돌아온다
        Tetromino back = game.getCurrentBlock();
        assertEquals(TetrominoType.T, back.getType());
        assertEquals(0, back.getRow());
        assertEquals(3, back.getCol());
        assertEquals(0, back.getRotation(), "회전과 위치는 처음 상태로 돌아온다");
        assertEquals(TetrominoType.I, game.getNextBlock().getType());
        assertNull(game.getHoldBlock());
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

    @Test void noRoomForTheNextBlockEndsTheGameOnFirstHold() {
        Board board = new Board();
        board.setCell(0, 3, 1);               // O의 생성 칸(0·1행 3열)을 막아 한 줄 올려도 들어갈 수 없다.
        board.setCell(1, 3, 1);               // 현재 T는 오른쪽(6열)에 있어 이 칸을 쓰지 않는다.
        GameEngine game = engine(board, new Tetromino(TetrominoType.T, 0, 6), GameMode.NORMAL, TetrominoType.O);
        assertTrue(game.hold());
        assertEquals(GameState.GAME_OVER, game.getState());
    }

    @Test void noRoomForTheHeldBlockEndsTheGameOnSwap() {
        Board board = new Board();
        GameEngine game = engine(board, new Tetromino(TetrominoType.T, 0, 3), GameMode.NORMAL,
                TetrominoType.O, TetrominoType.I);
        game.hold();                           // T 보관, O 현재
        game.hardDrop();                       // O 고정 → I 등장
        board.setCell(0, 4, 1);                // T의 생성 칸(0·1행 4열)을 막아 한 줄 올려도 들어갈 수 없다.
        board.setCell(1, 4, 1);                // 꺼낼 T만 검사하므로 지금 I와 겹치는 칸은 상관없다.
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
