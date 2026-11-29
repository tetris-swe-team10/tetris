package com.team10.tetris.game;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 시연용 현대 규칙: 7-bag(Normal), 회전 킥, 인피니티. */
class ModernRulesTest {
    @Test void sevenBagGivesEachTypeOncePerCycleAndNeverThreeInARow() {
        SevenBagGenerator bag = new SevenBagGenerator(new Random(1));
        TetrominoType a = null, b = null;
        for (int cycle = 0; cycle < 200; cycle++) {
            Set<TetrominoType> seen = EnumSet.noneOf(TetrominoType.class);
            for (int i = 0; i < 7; i++) {
                TetrominoType t = bag.next().getType();
                assertTrue(seen.add(t), "한 주기에 중복 없음");
                assertFalse(a == b && b == t, "같은 블록 3연속 금지");
                a = b; b = t;
            }
        }
    }

    @Test void onlyNormalUsesTheBag() {
        assertEquals(10, Difficulty.NORMAL.weight(TetrominoType.I), "Normal은 1/7과 같은 가중치라 확률이 바뀌지 않는다");
        for (Difficulty d : Difficulty.values()) {
            GameEngine engine = new GameEngine(new GameConfig(GameMode.NORMAL, d));
            assertTrue(engine.isModernRules());
            assertEquals(d == Difficulty.NORMAL, engine.pieceGenerator() instanceof SevenBagGenerator, d + " 생성기");
        }
    }

    private static GameEngine kickSetup(GameEngine engine) {
        engine.setCurrentBlock(new Tetromino(TetrominoType.I, 5, 6));
        engine.rotateClockwise();
        engine.moveRight(); engine.moveRight();
        return engine;
    }

    @Test void rotationNearTheWallIsKickedInsideWithModernRules() {
        GameEngine modern = kickSetup(new GameEngine(GameConfig.DEFAULT));
        assertEquals(8, modern.getCurrentBlock().getCol());
        assertTrue(modern.rotateClockwise(), "막혔던 회전이 밀려서 성공");
        assertEquals(6, modern.getCurrentBlock().getCol());
        assertTrue(modern.getBoard().canPlace(modern.getCurrentBlock()));
    }

    @Test void plainEngineStillRefusesABlockedRotation() {
        GameEngine plain = kickSetup(new GameEngine(new Board(), new Tetromino(TetrominoType.I, 5, 6)));
        assertFalse(plain.isModernRules());
        assertFalse(plain.rotateClockwise(), "기존 동작: 막히면 회전 실패");
        assertEquals(8, plain.getCurrentBlock().getCol());
    }

    private static GameController groundedO(GameEngine engine) {
        engine.setCurrentBlock(new Tetromino(TetrominoType.O, 18, 4));
        assertTrue(engine.isGrounded());
        return new GameController(engine);
    }

    @Test void movingOnTheGroundDelaysLockingUntilTheLimit() {
        GameEngine engine = new GameEngine(GameConfig.DEFAULT);
        GameController controller = groundedO(engine);
        Tetromino piece = engine.getCurrentBlock();
        GameCommand[] moves = {GameCommand.LEFT, GameCommand.RIGHT};
        for (int i = 0; i < 4; i++) {
            controller.advance(900);
            controller.handle(moves[i % 2]);
            assertSame(piece, engine.getCurrentBlock(), "움직일 때마다 고정이 미뤄진다 (" + i + ")");
        }
        boolean locked = false;
        for (int i = 0; i < 6 && !locked; i++) {
            controller.advance(900);
            controller.handle(moves[i % 2]);
            locked = piece != engine.getCurrentBlock();
        }
        assertTrue(locked, "바닥 누적 시간 상한을 넘으면 더는 미루지 못하고 고정된다");
    }

    @Test void comboIsBrokenByAnItemPieceThatClearsNothing() {
        GameEngine engine = new GameEngine(new GameConfig(GameMode.ITEM, Difficulty.NORMAL));
        for (int row = 18; row < Board.HEIGHT; row++)
            for (int col = 2; col < Board.WIDTH; col++) engine.getBoard().setCell(row, col, 1);
        engine.setCurrentBlock(new Tetromino(TetrominoType.O, 0, 0));
        engine.hardDrop();
        engine.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
        Tetromino item = new Tetromino(TetrominoType.O, 0, 4);
        item.attachItem(new com.team10.tetris.game.item.GameItem() {
            public String symbol() { return "X"; }
            public String description() { return "콤보 테스트용 아이템"; }
            public java.util.List<CellPosition> previewCells(Board b, int r, int c) { return java.util.List.of(); }
        }, 0, 0);
        engine.setCurrentBlock(item);
        engine.hardDrop();
        assertEquals(GameState.PLAYING, engine.getState(), "줄을 못 지웠다");
        for (int row = 18; row < Board.HEIGHT; row++)
            for (int col : new int[] {2, 3, 6, 7, 8, 9}) engine.getBoard().setCell(row, col, 1);
        int seq = engine.getClearBannerSeq();
        engine.setCurrentBlock(new Tetromino(TetrominoType.O, 0, 0));
        engine.hardDrop();
        assertEquals(GameState.CLEARING, engine.getState());
        assertEquals(seq, engine.getClearBannerSeq(), "아이템 블록이 사이에 끼면 콤보가 이어지지 않아 글이 없다");
    }

    @Test void landingLowerRefillsTheGroundTimeBudget() {
        GameEngine engine = new GameEngine(GameConfig.DEFAULT);
        for (int col = 0; col <= 4; col++) engine.getBoard().setCell(19, col, 1);
        engine.setCurrentBlock(new Tetromino(TetrominoType.O, 17, 3));
        assertTrue(engine.isGrounded());
        GameController controller = new GameController(engine);
        Tetromino piece = engine.getCurrentBlock();
        GameCommand[] moves = {GameCommand.LEFT, GameCommand.RIGHT};
        for (int i = 0; i < 4; i++) { controller.advance(900); controller.handle(moves[i % 2]); }
        controller.handle(GameCommand.RIGHT);
        controller.handle(GameCommand.RIGHT);
        controller.advance(engine.getDropIntervalMs());
        assertSame(piece, engine.getCurrentBlock());
        assertEquals(18, piece.getRow(), "턱에서 떨어져 바닥에 내려앉았다");
        for (int i = 0; i < 4; i++) {
            controller.advance(900);
            controller.handle(moves[(i + 1) % 2]);
            assertSame(piece, engine.getCurrentBlock(), "더 아래로 내려오면 바닥 시간이 다시 채워진다 (" + i + ")");
        }
    }

    @Test void withoutMovingTheBlockLocksAtTheNextTick() {
        GameEngine engine = new GameEngine(GameConfig.DEFAULT);
        GameController controller = groundedO(engine);
        Tetromino piece = engine.getCurrentBlock();
        controller.advance(engine.getDropIntervalMs());
        assertNotSame(piece, engine.getCurrentBlock());
    }
}
