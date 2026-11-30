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

/** 세로 모드(640×900) 1인 게임 화면: Final v2 I-P2 시안 배치. 캡처는 build/ui-smoke/game-portrait-*.png */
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
    void portraitFollowsTheFigmaI_P2LayoutAndLandscapeRestoresTheOriginalOne() throws Exception {
        fx(() -> {
            GameSettings settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
            settings.setDisplayMode(DisplayMode.PORTRAIT);
            GameView view = new GameView(new GameEngine(GameConfig.DEFAULT), settings);
            Scene scene = new Scene(view, 640, 900);
            view.applyCss(); view.layout(); view.redraw(); view.applyCss(); view.layout();

            Canvas board = view.getBoardCanvas();
            var boardBounds = board.localToScene(board.getBoundsInLocal());
            assertEquals(280, boardBounds.getWidth(), 1.5, "보드 칸은 280×560: " + boardBounds);
            assertEquals(560, boardBounds.getHeight(), 3, "보드 칸은 280×560: " + boardBounds);
            assertEquals(50, boardBounds.getMinX(), 1.5);
            assertEquals(150, boardBounds.getMinY(), 1.5);
            assertFalse(view.lookup("#game-logo").isVisible(), "세로 화면에는 로고가 없다");

            Node result = view.lookupAll(".button").stream().filter(n -> ((javafx.scene.control.Button) n).getText().equals("결과 보기"))
                    .findFirst().orElseThrow();
            var resultBounds = result.localToScene(result.getBoundsInLocal());
            assertEquals(270, resultBounds.getWidth(), 1, "결과 보기 버튼 270×44: " + resultBounds);
            assertEquals(44, resultBounds.getHeight(), 1);
            assertEquals(744, resultBounds.getMinY(), 1);

            Label score = view.lookupAll(".label").stream().map(n -> (Label) n).filter(l -> l.getText().equals("000000")).findFirst().orElseThrow();
            assertEquals(40, score.localToScene(score.getBoundsInLocal()).getMinX(), 2, "점수 글자는 왼쪽 40에서 시작");
            Label lines = view.lookupAll(".label").stream().map(n -> (Label) n).filter(l -> l.getText().equals("00")).findFirst().orElseThrow();
            assertEquals(600, lines.localToScene(lines.getBoundsInLocal()).getMaxX(), 2, "줄 수는 오른쪽 600에 맞춘다");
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
            Scene wide = new Scene(landscape, 1180, 750);
            landscape.applyCss(); landscape.layout(); landscape.redraw(); landscape.applyCss(); landscape.layout();
            assertTrue(landscape.lookup("#game-logo").isVisible(), "가로 화면에는 로고가 있다");
            var landscapeBoard = landscape.getBoardCanvas().localToScene(landscape.getBoardCanvas().getBoundsInLocal());
            assertEquals(320, landscapeBoard.getWidth(), 1.5, "가로 보드는 줄이지 않는다: " + landscapeBoard);
            assertNotNull(wide);
        });
    }
}
