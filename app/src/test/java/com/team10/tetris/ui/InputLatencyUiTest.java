package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * 비기능 요구사항 2-12·2-13을 실제 화면 경로로 확인한다(평가표 6-7·6-8). 실제 {@link GameView}에 키 이벤트를 초당 3회 보내고,
 * 이벤트 큐 대기부터 게임 화면(Canvas)에 새 위치가 그려질 때까지 1초 미만인지 잰다.
 *
 * <p>화면 검사는 PR #70(서현)의 방식을 따른다: 아래로 한 칸 내려간 O 블럭이 <b>새로 차지한 칸(열 3, 기대 행+1)의 중앙 픽셀</b>이
 * 입력 전후로 바뀌어야 한다. Canvas 배율은 캡처 너비로 계산한다. 참고로 Canvas 전체에서 바뀐 픽셀 수도 함께 기록한다.
 * 회차마다 {@link NfrReport}로 시각·측정값을 출력한다({@code gradlew nfrTest}).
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
        assertTrue(done.await(30, TimeUnit.SECONDS), "JavaFX task did not finish");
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
    @DisplayName("2-12/2-13: at 3 key presses per second, each newly occupied cell is drawn on screen in under 1 second")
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
                game.applyCss();
                game.layout();
                game.getBoardCanvas().snapshot(null, null); // 첫 그리기 준비
                view.set(game);
                stage.set(window);
            });
            long previous = 0;
            List<String> csv = new ArrayList<>(List.of("index,expected_row,actual_row,new_cell_drawn,changed_pixels,latency_ms"));
            List<long[]> checks = new ArrayList<>(); // {기대 행, 실제 행, 새 칸 그려짐(1/0)}
            double worst = 0;
            NfrReport.begin("2-12/2-13", "Send DOWN key events to the real game screen at 3 per second -> newly occupied cell must be drawn in under 1 second");
            for (int expectedRow = 1; expectedRow <= INPUTS; expectedRow++) {
                if (previous != 0) {
                    long remaining = previous + ONE_SECOND_NS / 3 - System.nanoTime();
                    if (remaining > 0) Thread.sleep(remaining / 1_000_000 + 1);
                }
                int row = expectedRow;
                long queued = System.nanoTime(); // JavaFX 이벤트 큐에서 기다린 시간도 지연에 넣는다.
                previous = queued;
                long[] measured = new long[4]; // 실제 행, 새 칸 그려짐(1/0), 바뀐 픽셀 수, 지연(ns)
                onFx(() -> {
                    GameView game = view.get();
                    long fxStart = System.nanoTime();
                    WritableImage before = game.getBoardCanvas().snapshot(null, null);
                    double cell = before.getWidth() / Board.WIDTH;
                    int x = (int) (3.5 * cell);
                    int y = (int) ((row + 1.5) * cell); // O 블럭이 한 칸 내려가며 새로 차지한 아래 줄의 칸 중앙
                    long pressed = System.nanoTime();
                    game.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                    WritableImage after = game.getBoardCanvas().snapshot(null, null);
                    long drawn = System.nanoTime();
                    measured[0] = engine.snapshot().currentBlock().row();
                    measured[1] = before.getPixelReader().getArgb(x, y) != after.getPixelReader().getArgb(x, y) ? 1 : 0;
                    measured[2] = changedPixels(before, after);
                    measured[3] = (fxStart - queued) + (drawn - pressed); // 비교용 「이전 화면」 캡처 시간은 뺀다.
                });
                double latencyMs = measured[3] / 1_000_000.0;
                worst = Math.max(worst, latencyMs);
                checks.add(new long[]{expectedRow, measured[0], measured[1]});
                csv.add(expectedRow + "," + expectedRow + "," + measured[0] + "," + (measured[1] == 1) + ","
                        + measured[2] + "," + String.format("%.3f", latencyMs));
                NfrReport.step("2-12/2-13", String.format("key event #%d -> block row %d (expected %d), new cell %s (%d pixels changed) | %.1fms",
                        expectedRow, measured[0], expectedRow, measured[1] == 1 ? "drawn" : "NOT drawn", measured[2], latencyMs));
            }
            long drawnAll = checks.stream().filter(c -> c[0] == c[1] && c[2] == 1).count();
            NfrReport.csv("input-latency-screen.csv", csv);
            boolean pass = drawnAll == INPUTS && worst < 1000;
            NfrReport.result("2-12/2-13", "3 key events/s -> new cell drawn on game screen", "max " + NfrReport.ms(worst)
                    + ", " + drawnAll + "/" + INPUTS + " drawn", "< 1000ms, all drawn", pass);
            for (long[] check : checks) {
                assertEquals(check[0], check[1], "input #" + check[0] + " was not applied");
                assertEquals(1, check[2], "new cell was not drawn after input #" + check[0]);
            }
            assertTrue(worst < 1000, "max input-to-screen latency " + worst + "ms");
        } finally {
            onFx(() -> {
                if (stage.get() != null) {
                    stage.get().getScene().setRoot(new StackPane()); // 게임 타이머 정지
                    stage.get().close();
                }
            });
        }
    }
}
