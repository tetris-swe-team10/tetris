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
    private static final int INPUTS_PER_RATE = 4;

    @Test
    @DisplayName("2-12: 초당 1·2·3회로 반복한 아래 키 입력이 모두 한 칸씩 반영된다")
    void repeatedInputsUpToThreePerSecondAreAllApplied() {
        List<String> csv = new ArrayList<>(List.of("inputs_per_second,index,expected_row,actual_row,latency_ms"));
        int applied = 0;
        double worst = 0;
        int total = 0;
        NfrReport.begin("2-12", "아래 키를 초당 1·2·3회 간격으로 " + INPUTS_PER_RATE + "번씩 누름 → 매번 한 칸씩 내려가야 함");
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
                NfrReport.step("2-12", String.format("초당 %d회 · %d번째 입력 → 블럭 %d행 (기대 %d행) %s · %.3fms",
                        rate, i, row, i, row == i ? "반영" : "누락", latencyMs));
            }
        }
        NfrReport.csv("input-repeat.csv", csv);
        boolean pass = applied == total && worst < 1000;
        NfrReport.result("2-12", "초당 1·2·3회 반복 입력이 모두 반영", applied + "/" + total + "회 반영, 최대 " + NfrReport.ms(worst),
                "모두 반영·각 1000ms 미만", pass);
        assertTrue(applied == total, "반복 입력 중 " + (total - applied) + "회가 반영되지 않음");
        assertTrue(worst < 1000, "반복 입력 지연 최대 " + worst + "ms");
    }

    @Test
    @DisplayName("2-13: 초당 3회 반복 입력마다 입력부터 블럭 이동까지 1초 미만")
    void eachInputAtThreePerSecondIsReflectedWithinOneSecond() {
        GameController controller = newController();
        long period = (ONE_SECOND_NS + 2) / 3;
        long previous = 0;
        KeyCode[] keys = {KeyCode.DOWN, KeyCode.LEFT, KeyCode.RIGHT, KeyCode.DOWN, KeyCode.RIGHT, KeyCode.LEFT};
        List<String> csv = new ArrayList<>(List.of("index,key,moved,latency_ms"));
        double worst = 0;
        int moved = 0;
        NfrReport.begin("2-13", "아래·왼쪽·오른쪽 키를 초당 3회 간격으로 누름 → 입력마다 블럭 이동까지 1초 미만");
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
            NfrReport.step("2-13", String.format("%d번째 %s 입력 → 블럭 (%d행,%d열)→(%d행,%d열) %s · %.3fms",
                    i + 1, keys[i], before.row(), before.col(), after.row(), after.col(),
                    didMove ? "이동" : "이동 안 함", latencyMs));
        }
        NfrReport.csv("input-latency-engine.csv", csv);
        boolean pass = moved == keys.length && worst < 1000;
        NfrReport.result("2-13", "초당 3회 입력 → 블럭 이동(게임 로직)", "최대 " + NfrReport.ms(worst)
                + ", " + moved + "/" + keys.length + "회 이동", "1000ms 미만", pass);
        assertTrue(moved == keys.length, "반영되지 않은 입력이 있음");
        assertTrue(worst < 1000, "입력 지연 최대 " + worst + "ms");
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
