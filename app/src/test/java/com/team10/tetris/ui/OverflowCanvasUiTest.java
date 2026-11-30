package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.StandardScoringPolicy;
import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;

import javafx.application.Platform;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;

/** 보드 위로 튀어나온 블록 칸이 보드 바로 위 캔버스에 그려진다. */
@Tag("ui")
class OverflowCanvasUiTest {
    @Test void overflowSitsOnTopOfTheScaledBoardAndDrawsOnlyTheProtrudingCells() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); }
        catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                Canvas board = new Canvas(200, 400);
                Canvas overflow = CanvasBoardRenderer.overflowAbove(board);
                Pane parent = new Pane(board, overflow);
                board.relocate(50, 100);
                board.setScaleX(1.25);
                board.setScaleY(1.25);
                var boardBounds = board.getBoundsInParent();
                var overflowBounds = overflow.getBoundsInParent();
                assertEquals(boardBounds.getMinY(), overflowBounds.getMaxY(), 0.01, "보드 윗변에 붙는다");
                assertEquals(boardBounds.getMinX(), overflowBounds.getMinX(), 0.01);
                assertEquals(boardBounds.getWidth() / Board.WIDTH * Board.HIDDEN_ROWS, overflowBounds.getHeight(), 0.01);
                board.setScaleX(1);
                board.setScaleY(1);

                Board cells = new Board();
                cells.setCell(1, 4, 1);
                GameEngine engine = new GameEngine(cells, new Tetromino(TetrominoType.O, 17, 0),
                        new GameConfig(GameMode.NORMAL, Difficulty.NORMAL),
                        () -> new Tetromino(TetrominoType.T, 0, 3), new StandardScoringPolicy());
                engine.hardDrop(); // T가 한 줄 위로 튀어나와 생성
                new CanvasBoardRenderer(true).drawOverflow(overflow, engine.snapshot());

                SnapshotParameters clear = new SnapshotParameters();
                clear.setFill(Color.TRANSPARENT);
                WritableImage image = overflow.snapshot(clear, null);
                double cell = 200.0 / Board.WIDTH;
                int hiddenRow = (int) (1.5 * cell); // 숨은 줄 -1 = 캔버스 아래 칸
                int topRow = (int) (0.5 * cell);    // 숨은 줄 -2 = 비어 있어야 함
                assertTrue(image.getPixelReader().getColor((int) (4.5 * cell), hiddenRow).getOpacity() > 0.5,
                        "튀어나온 T 윗줄이 보인다");
                assertEquals(0, image.getPixelReader().getColor((int) (4.5 * cell), topRow).getOpacity(), 0.01);
                assertEquals(0, image.getPixelReader().getColor((int) (8.5 * cell), hiddenRow).getOpacity(), 0.01,
                        "블록이 없는 칸은 투명");
                parent.getChildren().clear();
            } catch (Throwable error) { failure.set(error); }
            finally { done.countDown(); }
        });
        assertTrue(done.await(15, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
