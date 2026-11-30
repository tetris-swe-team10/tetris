package com.team10.tetris.input;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.NfrReport;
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
 * PR #70(서현)의 검사(초당 1·2·3회 × 6번, 입력마다 한 칸 이동·1초 미만)를 그대로 포함하고, 2-13은 좌우 키까지 따로 확인한다.
 * 결과는 {@link NfrReport}로 회차별 출력·요약·CSV를 남긴다({@code gradlew nfrTest}).
 */
@Tag("nfr")
class InputPerformanceTest {
    private static final long ONE_SECOND_NS = 1_000_000_000L;
    private static final int INPUTS_PER_RATE = 6;

    @Test
    @DisplayName("2-12: repeated DOWN inputs at 1, 2 and 3 per second each move the block one row")
    void repeatedInputsUpToThreePerSecondAreAllApplied() {
        List<String> csv = new ArrayList<>(List.of("inputs_per_second,index,expected_row,actual_row,latency_ms"));
        int applied = 0;
        double worst = 0;
        int total = 0;
        NfrReport.begin("2-12", "Press DOWN " + INPUTS_PER_RATE + " times at 1, 2 and 3 presses per second -> block must move down one row each time");
        for (int rate = 1; rate <= 3; rate++) {
            GameController controller = newController();
            GameCommand down = GameKeyBindings.defaults().commandFor(KeyCode.DOWN).orElseThrow();
            long period = (ONE_SECOND_NS + rate - 1) / rate;
            long previous = 0;
            for (int i = 1; i <= INPUTS_PER_RATE; i++) {
                previous = waitUntil(previous, period);
                long start = System.nanoTime();
                controller.handle(down);
                int row = controller.snapshot().currentBlock().row();
                double latencyMs = (System.nanoTime() - start) / 1_000_000.0;
                total++;
                if (row == i) applied++;
                worst = Math.max(worst, latencyMs);
                csv.add(rate + "," + i + "," + i + "," + row + "," + String.format("%.3f", latencyMs));
                NfrReport.step("2-12", String.format("%d/s | input #%d -> block row %d (expected %d) %s | %.3fms",
                        rate, i, row, i, row == i ? "applied" : "MISSED", latencyMs));
            }
        }
        NfrReport.csv("input-repeat.csv", csv);
        boolean pass = applied == total && worst < 1000;
        NfrReport.result("2-12", "repeated inputs at 1/2/3 per second all applied", applied + "/" + total + " applied, max " + NfrReport.ms(worst),
                "all applied, each < 1000ms", pass);
        assertTrue(applied == total, (total - applied) + " repeated inputs were not applied");
        assertTrue(worst < 1000, "max repeated-input latency " + worst + "ms");
    }

    @Test
    @DisplayName("2-13: at 3 inputs per second, each input moves the block in under 1 second")
    void eachInputAtThreePerSecondIsReflectedWithinOneSecond() {
        GameController controller = newController();
        long period = (ONE_SECOND_NS + 2) / 3;
        long previous = 0;
        KeyCode[] keys = {KeyCode.DOWN, KeyCode.LEFT, KeyCode.RIGHT, KeyCode.DOWN, KeyCode.RIGHT, KeyCode.LEFT};
        List<String> csv = new ArrayList<>(List.of("index,key,moved,latency_ms"));
        double worst = 0;
        int moved = 0;
        NfrReport.begin("2-13", "Press DOWN/LEFT/RIGHT at 3 per second -> each input must move the block in under 1 second");
        for (int i = 0; i < keys.length; i++) {
            previous = waitUntil(previous, period);
            var before = controller.snapshot().currentBlock();
            long start = System.nanoTime();
            controller.handle(GameKeyBindings.defaults().commandFor(keys[i]).orElseThrow());
            var after = controller.snapshot().currentBlock();
            double latencyMs = (System.nanoTime() - start) / 1_000_000.0;
            boolean didMove = after.row() != before.row() || after.col() != before.col();
            if (didMove) moved++;
            worst = Math.max(worst, latencyMs);
            csv.add((i + 1) + "," + keys[i] + "," + didMove + "," + String.format("%.3f", latencyMs));
            NfrReport.step("2-13", String.format("input #%d %s -> block (row %d,col %d)->(row %d,col %d) %s | %.3fms",
                    i + 1, keys[i], before.row(), before.col(), after.row(), after.col(),
                    didMove ? "moved" : "NOT moved", latencyMs));
        }
        NfrReport.csv("input-latency-engine.csv", csv);
        boolean pass = moved == keys.length && worst < 1000;
        NfrReport.result("2-13", "3 inputs/s -> block movement (game logic)", "max " + NfrReport.ms(worst)
                + ", " + moved + "/" + keys.length + " moved", "< 1000ms", pass);
        assertTrue(moved == keys.length, "some inputs were not applied");
        assertTrue(worst < 1000, "max input latency " + worst + "ms");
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
