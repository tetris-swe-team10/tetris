package com.team10.tetris.game;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RotationAndLockDelayTest {
    private static GameEngine kickSetup(GameEngine engine) {
        engine.setCurrentBlock(new Tetromino(TetrominoType.I, 5, 6));
        engine.rotateClockwise();
        engine.moveRight(); engine.moveRight();
        return engine;
    }

    @Test void singlePlayerRotationNearTheWallIsKickedInside() {
        GameEngine modern = kickSetup(new GameEngine(GameConfig.DEFAULT));
        assertEquals(8, modern.getCurrentBlock().getCol());
        assertTrue(modern.rotateClockwise(), "막혔던 회전이 밀려서 성공");
        assertEquals(6, modern.getCurrentBlock().getCol());
        assertTrue(modern.getBoard().canPlace(modern.getCurrentBlock()));
    }

    @Test void plainEngineStillRefusesABlockedRotation() {
        GameEngine plain = kickSetup(new GameEngine(new Board(), new Tetromino(TetrominoType.I, 5, 6)));
        assertFalse(plain.usesRotationAndLockDelay());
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

    @Test void versusDoesNotChangeRotationOrLockTiming() {
        GameEngine engine = new GameEngine(GameConfig.DEFAULT);
        engine.enableVersus();
        kickSetup(engine);
        assertFalse(engine.rotateClockwise(), "대전에서는 막힌 회전을 보정하지 않는다");

        GameController controller = groundedO(engine);
        Tetromino piece = engine.getCurrentBlock();
        int interval = engine.getDropIntervalMs();
        controller.advance(interval - 1);
        controller.handle(GameCommand.LEFT);
        controller.advance(1);
        assertNotSame(piece, engine.getCurrentBlock(), "대전에서 바닥 이동은 착지를 미루지 않는다");
    }

    @Test void hardDropStillLocksImmediately() {
        GameEngine engine = new GameEngine(GameConfig.DEFAULT);
        GameController controller = groundedO(engine);
        Tetromino piece = engine.getCurrentBlock();
        controller.handle(GameCommand.HARD_DROP);
        assertNotSame(piece, engine.getCurrentBlock());
    }

}
