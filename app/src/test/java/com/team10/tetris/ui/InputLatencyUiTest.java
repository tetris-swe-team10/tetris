package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.NfrReport;
import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

/**
 * 비기능 요구사항 2-12·2-13을 실제 화면 경로로 확인한다. 키 이벤트를 초당 3회 보내고,
 * 이벤트 큐 대기부터 게임 화면(Canvas)에 새 위치가 그려질 때까지 1초 미만인지 잰다.
 */
@Tag("ui")
@Tag("nfr")
class InputLatencyUiTest {
    private static final long ONE_SECOND_NS = 1_000_000_000L;
    private static final int INPUTS = 6;

    private static void onFx(Runnable body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> { try { body.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); } });
        assertTrue(done.await(30, TimeUnit.SECONDS), "JavaFX 작업이 끝나지 않음");
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static int changedPixels(WritableImage before, WritableImage after) {
        int changed = 0;
        for (int y = 0; y < (int) before.getHeight(); y++)
            for (int x = 0; x < (int) before.getWidth(); x++)
                if (before.getPixelReader().getArgb(x, y) != after.getPixelReader().getArgb(x, y)) changed++;
        return changed;
    }

    @Test
    @DisplayName("2-12·2-13: 초당 3회 키 입력이 모두 화면에 그려지고 각각 1초 미만")
    void threeKeyPressesPerSecondAreDrawnWithinOneSecond() throws Exception {
        GameEngine engine = new GameEngine(new Board(), new Tetromino(TetrominoType.O, 0, 3));
        engine.setBaseDropIntervalMs(60_000); // 자동 낙하와 섞이지 않게 키 입력만 본다.
        AtomicReference<GameView> view = new AtomicReference<>();
        AtomicReference<Stage> stage = new AtomicReference<>();
        try {
            onFx(() -> {
                GameView game = new GameView(engine);
                Stage window = new Stage();
                window.setScene(new Scene(game, 960, 720));
                window.show();
                view.set(game);
                stage.set(window);
            });
            long previous = 0;
            List<String> csv = new ArrayList<>(List.of("index,expected_row,actual_row,changed_pixels,latency_ms"));
            List<int[]> checks = new ArrayList<>(); // {기대 행, 실제 행, 바뀐 픽셀 수}
            double worst = 0;
            NfrReport.begin("2-12·2-13", "실제 게임 화면에 아래 키 이벤트를 초당 3회 보냄 → 화면이 다시 그려질 때까지 1초 미만");
            for (int expectedRow = 1; expectedRow <= INPUTS; expectedRow++) {
                if (previous != 0) {
                    long remaining = previous + ONE_SECOND_NS / 3 - System.nanoTime();
                    if (remaining > 0) Thread.sleep(remaining / 1_000_000 + 1);
                }
                long queued = System.nanoTime(); // JavaFX 이벤트 큐에서 기다린 시간도 지연에 넣는다.
                previous = queued;
                long[] measured = new long[3]; // 실제 행, 바뀐 픽셀 수, 지연(ns)
                onFx(() -> {
                    GameView game = view.get();
                    long fxStart = System.nanoTime();
                    WritableImage before = game.getBoardCanvas().snapshot(null, null);
                    long pressed = System.nanoTime();
                    game.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                    WritableImage after = game.getBoardCanvas().snapshot(null, null);
                    long drawn = System.nanoTime();
                    measured[0] = engine.snapshot().currentBlock().row();
                    measured[1] = changedPixels(before, after);
                    measured[2] = (fxStart - queued) + (drawn - pressed); // 비교용 「이전 화면」 캡처 시간은 뺀다.
                });
                double latencyMs = measured[2] / 1_000_000.0;
                worst = Math.max(worst, latencyMs);
                checks.add(new int[]{expectedRow, (int) measured[0], (int) measured[1]});
                csv.add(expectedRow + "," + expectedRow + "," + measured[0] + "," + measured[1] + ","
                        + String.format("%.3f", latencyMs));
                NfrReport.step("2-12·2-13", String.format("%d번째 키 이벤트 → 블럭 %d행 (기대 %d행), 화면 픽셀 %d개 바뀜 · %.1fms",
                        expectedRow, measured[0], expectedRow, measured[1], latencyMs));
            }
            long drawnAll = checks.stream().filter(c -> c[0] == c[1] && c[2] > 0).count();
            NfrReport.csv("input-latency-screen.csv", csv);
            boolean pass = drawnAll == INPUTS && worst < 1000;
            NfrReport.result("2-12·2-13", "초당 3회 키 이벤트 → 게임 화면 다시 그리기", "최대 " + NfrReport.ms(worst)
                    + ", " + drawnAll + "/" + INPUTS + "회 화면 반영", "1000ms 미만·모두 반영", pass);
            for (int[] check : checks) {
                assertEquals(check[0], check[1], check[0] + "번째 입력이 반영되지 않음");
                assertNotEquals(0, check[2], check[0] + "번째 입력 뒤 화면이 바뀌지 않음");
            }
            assertTrue(worst < 1000, "입력→화면 지연 최대 " + worst + "ms");
        } finally {
            onFx(() -> { if (stage.get() != null) stage.get().close(); });
        }
    }
}
