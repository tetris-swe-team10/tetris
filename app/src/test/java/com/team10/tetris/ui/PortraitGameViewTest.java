package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.settings.DisplayMode;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.settings.SettingsManager;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;

/** main 테스트를 데모 HUD 크기·HOLD 배치에 맞춰 통합한다. 캡처는 build/ui-smoke/game-portrait-*.png */
@Tag("ui")
class PortraitGameViewTest {
    @TempDir Path temp;

    private static void fx(Runnable task) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> { try { task.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); } });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void capture(Scene scene, String name) {
        try {
            scene.getRoot().applyCss(); scene.getRoot().layout();
            var image = scene.snapshot(null);
            BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < png.getHeight(); y++)
                for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            Path out = Path.of("build/ui-smoke/" + name + ".png");
            Files.createDirectories(out.getParent());
            ImageIO.write(png, "png", out.toFile());
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }

    @Test
    void portraitKeepsDemoHudAndLandscapeFitsTheBoard() throws Exception {
        fx(() -> {
            GameSettings settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
            settings.setDisplayMode(DisplayMode.PORTRAIT);
            GameView view = new GameView(new GameEngine(GameConfig.DEFAULT), settings);
            Scene scene = new Scene(view, 640, 900);
            view.applyCss(); view.layout(); view.redraw(); view.applyCss(); view.layout();

            Canvas board = view.getBoardCanvas();
            var boardBounds = board.localToScene(board.getBoundsInLocal());
            assertEquals(364, boardBounds.getWidth(), 1.5, "데모 세로 보드: " + boardBounds);
            assertEquals(728, boardBounds.getHeight(), 3);
            assertEquals(33, boardBounds.getMinX(), 1.5);
            assertEquals(129, boardBounds.getMinY(), 1.5);
            var captions = view.lookupAll(".label").stream().map(n -> ((Label) n).getText()).toList();
            assertTrue(captions.containsAll(java.util.List.of("SCORE", "LINES", "NEXT", "HOLD")));
            for (Node node : view.lookupAll(".label")) {
                Label label = (Label) node;
                if (!label.isVisible() || label.getText() == null || label.getText().isBlank() || !label.getParent().isVisible()) continue;
                var bounds = label.localToScene(label.getBoundsInLocal());
                assertTrue(bounds.getMaxX() <= 641 && bounds.getMinX() >= -1 && bounds.getMaxY() <= 901,
                        "글자가 화면 밖으로 나가지 않는다: " + label.getText() + " " + bounds);
            }
            capture(scene, "game-portrait");

            settings.setDisplayMode(DisplayMode.WINDOWED);
            GameView landscape = new GameView(new GameEngine(GameConfig.DEFAULT), settings);
            scene.setRoot(new javafx.scene.layout.StackPane());
            Scene wide = new Scene(landscape, 960, 640);
            landscape.applyCss(); landscape.layout(); landscape.redraw(); landscape.applyCss(); landscape.layout();
            var landscapeBoard = landscape.getBoardCanvas().localToScene(landscape.getBoardCanvas().getBoundsInLocal());
            assertEquals(280, landscapeBoard.getWidth(), 1.5, "데모 가로 보드: " + landscapeBoard);
            assertEquals(560, landscapeBoard.getHeight(), 3);
            assertTrue(landscape.lookupAll(".label").stream().anyMatch(n -> "HOLD".equals(((Label) n).getText())));
            assertNotNull(wide);
        });
    }
}
