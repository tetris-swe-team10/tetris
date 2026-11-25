package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.effect.Glow;

@Tag("ui")
class GameViewEffectsUiTest {
    private static void onFx(Runnable body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> { try { body.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); } });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static boolean shook(GameView view, int frames) {
        boolean moved = false;
        for (int i = 0; i < frames; i++) { view.updateGame(10); moved |= ((Canvas) view.getCenter()).getTranslateY() != 0; }
        return moved;
    }

    @Test void landingShakesTheBoardUpAndDown() throws Exception {
        onFx(() -> {
            GameEngine engine = new GameEngine(new Board(), new Tetromino(TetrominoType.O, 0, 3));
            GameView view = new GameView(engine);
            new Scene(view, 800, 700); view.applyCss(); view.layout();
            assertFalse(shook(view, 3), "착지 전에는 흔들리지 않는다");
            engine.hardDrop();
            assertTrue(shook(view, 10), "착지하면 흔들린다");
            shook(view, 40);
            assertEquals(0, ((Canvas) view.getCenter()).getTranslateY(), "곧 멈춘다");
        });
    }

    @Test void turningScreenShakeOffKeepsTheBoardStill(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        onFx(() -> {
            var settings = new com.team10.tetris.settings.GameSettings(
                    new com.team10.tetris.settings.SettingsManager(dir.resolve("s.properties")));
            settings.setScreenShake(false);
            GameEngine engine = new GameEngine(new Board(), new Tetromino(TetrominoType.O, 0, 3));
            GameView view = new GameView(engine, settings);
            new Scene(view, 800, 700); view.applyCss(); view.layout();
            engine.hardDrop();
            assertFalse(shook(view, 20), "흔들림을 끄면 착지해도 움직이지 않는다");
            settings.setScreenShake(true);
            engine.hardDrop();
            assertTrue(shook(view, 10), "다시 켜면 흔들린다");
        });
    }

    @Test void clearingLinesGlowsOnceWhenTheyDisappear() throws Exception {
        onFx(() -> {
            Board board = new Board();
            for (int row = Board.HEIGHT - 2; row < Board.HEIGHT; row++)
                for (int col = 2; col < Board.WIDTH; col++) board.setCell(row, col, 1);
            GameEngine engine = new GameEngine(board, new Tetromino(TetrominoType.O, 0, 0));
            GameView view = new GameView(engine);
            new Scene(view, 800, 700); view.applyCss(); view.layout();
            Canvas canvas = (Canvas) view.getCenter();
            engine.hardDrop();
            view.updateGame(10);
            assertNull(canvas.getEffect(), "삭제 연출 중에는 아직 빛나지 않는다");
            view.updateGame(2000);
            assertInstanceOf(Glow.class, canvas.getEffect(), "줄이 사라지면 빛난다");
            view.updateGame(1000);
            assertNull(canvas.getEffect(), "빛은 곧 사라진다");
        });
    }
}
