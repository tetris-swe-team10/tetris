package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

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
            for (int expectedRow = 1; expectedRow <= 6; expectedRow++) {
                if (previous != 0) {
                    long remaining = previous + ONE_SECOND_NS / 3 - System.nanoTime();
                    if (remaining > 0) Thread.sleep(remaining / 1_000_000 + 1);
                }
                int row = expectedRow;
                long start = System.nanoTime(); // JavaFX 이벤트 큐 대기 시간을 포함한다.
                previous = start;
                onFx(() -> {
                    GameView game = view.get();
                    WritableImage before = game.getBoardCanvas().snapshot(null, null);
                    game.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                    WritableImage after = game.getBoardCanvas().snapshot(null, null);
                    long latency = System.nanoTime() - start;
                    assertEquals(row, engine.snapshot().currentBlock().row(), row + "번째 입력이 반영되지 않음");
                    assertNotEquals(0, changedPixels(before, after), row + "번째 입력 뒤 화면이 바뀌지 않음");
                    assertTrue(latency < ONE_SECOND_NS, "입력→화면 지연 " + latency / 1_000_000 + "ms");
                });
            }
        } finally {
            onFx(() -> { if (stage.get() != null) stage.get().close(); });
        }
    }
}
