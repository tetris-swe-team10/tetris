package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.Tetromino;
import com.team10.tetris.game.TetrominoType;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("ui")
class ClearBannerUiTest {
    private static void fx(Runnable task) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> { try { task.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); } });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void tetris(GameEngine engine) {
        Board board = engine.getBoard();
        for (int row = 16; row < Board.HEIGHT; row++) for (int col = 0; col < Board.WIDTH - 1; col++) board.setCell(row, col, 1);
        engine.setCurrentBlock(new Tetromino(TetrominoType.I, 12, 9));
        engine.rotateClockwise();
        engine.hardDrop();
        engine.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
    }

    @Test void gameViewShowsTheBannerForABackToBackCombo() throws Exception {
        fx(() -> {
            GameEngine engine = new GameEngine(GameConfig.DEFAULT);
            GameView view = new GameView(engine);
            Scene scene = new Scene(view, 960, 640);
            view.applyCss(); view.layout();
            view.redraw();
            Label banner = (Label) view.lookup(".clear-banner");
            assertEquals(0, banner.getOpacity(), "처음에는 보이지 않는다");
            tetris(engine);
            tetris(engine);
            view.redraw();
            assertEquals("TETRIS\nBACK-TO-BACK\n1 COMBO", banner.getText());
            assertEquals(1, banner.getOpacity(), 0.001);
            var image = scene.snapshot(null);
            BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < png.getHeight(); y++)
                for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            try {
                Path out = Path.of("build/ui-smoke/clear-banner.png");
                Files.createDirectories(out.getParent());
                ImageIO.write(png, "png", out.toFile());
            } catch (java.io.IOException error) { throw new AssertionError(error); }
        });
    }
}
