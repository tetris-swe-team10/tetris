package com.team10.tetris.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.locks.LockSupport;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameController;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;

import javafx.scene.input.KeyCode;

/**
 * 비기능 요구사항 2-12·2-13(평가표 6-7·6-8): 초당 3회 이하로 반복한 키 입력이 하나도 빠지지 않고,
 * 입력부터 블럭 이동까지 1초 미만에 반영된다. 실제 키 배치(기본 키)에서 게임 명령을 얻어 실제 시간 간격으로 보낸다.
 */
@Tag("nfr")
class InputPerformanceTest {
    private static final long ONE_SECOND_NS = 1_000_000_000L;
    private static final int INPUTS_PER_RATE = 4;

    @Test
    @DisplayName("2-12: 초당 1·2·3회로 반복한 아래 키 입력이 모두 한 칸씩 반영된다")
    void repeatedInputsUpToThreePerSecondAreAllApplied() {
        for (int rate = 1; rate <= 3; rate++) {
            GameController controller = newController();
            GameCommand down = GameKeyBindings.defaults().commandFor(KeyCode.DOWN).orElseThrow();
            long period = (ONE_SECOND_NS + rate - 1) / rate;
            long previous = 0;
            for (int i = 1; i <= INPUTS_PER_RATE; i++) {
                previous = waitUntil(previous, period);
                controller.handle(down);
                assertEquals(i, controller.snapshot().currentBlock().row(),
                        "초당 " + rate + "회 입력 중 " + i + "번째 입력이 반영되지 않음");
            }
        }
    }

    @Test
    @DisplayName("2-13: 초당 3회 반복 입력마다 입력부터 블럭 이동까지 1초 미만")
    void eachInputAtThreePerSecondIsReflectedWithinOneSecond() {
        GameController controller = newController();
        long period = (ONE_SECOND_NS + 2) / 3;
        long previous = 0;
        KeyCode[] keys = {KeyCode.DOWN, KeyCode.LEFT, KeyCode.RIGHT, KeyCode.DOWN, KeyCode.RIGHT, KeyCode.LEFT};
        for (KeyCode key : keys) {
            previous = waitUntil(previous, period);
            var before = controller.snapshot().currentBlock();
            long start = System.nanoTime();
            controller.handle(GameKeyBindings.defaults().commandFor(key).orElseThrow());
            var after = controller.snapshot().currentBlock();
            long latency = System.nanoTime() - start;
            assertTrue(after.row() != before.row() || after.col() != before.col(), key + " 입력이 블럭에 반영되지 않음");
            assertTrue(latency < ONE_SECOND_NS, key + " 입력 지연 " + latency / 1_000_000 + "ms");
        }
    }

    private static GameController newController() {
        GameEngine engine = new GameEngine(new Board(), new Tetromino(TetrominoType.O, 0, 3));
        engine.setBaseDropIntervalMs(60_000); // 자동 낙하와 섞이지 않게 키 입력만 본다.
        return new GameController(engine);
    }

    /** 이전 입력 시각에서 period가 지날 때까지 기다리고 새 입력 시각을 돌려준다. */
    private static long waitUntil(long previous, long period) {
        if (previous != 0) {
            long remaining;
            while ((remaining = previous + period - System.nanoTime()) > 0) LockSupport.parkNanos(remaining);
        }
        return System.nanoTime();
    }
}
