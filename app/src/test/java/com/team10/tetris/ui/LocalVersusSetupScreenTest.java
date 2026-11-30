package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.screen.LocalVersusSetupScreen;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;

@Tag("ui")
class LocalVersusSetupScreenTest {
    private static void fx(Runnable task) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> { try { task.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); } });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void press(Node node, KeyCode code) {
        node.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static void capture(Scene scene, String name) {
        var image = scene.snapshot(null);
        BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < png.getHeight(); y++)
            for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        try {
            Path out = Path.of("build/ui-smoke/" + name + ".png");
            Files.createDirectories(out.getParent());
            ImageIO.write(png, "png", out.toFile());
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }

    @Test void fitsEverySizeWithoutScrollAndShowsBothPlayersKeys() throws Exception {
        fx(() -> {
            var root = new LocalVersusSetupScreen(config -> { }, () -> { }, Difficulty.NORMAL);
            for (int[] size : new int[][] {{960, 720}, {640, 900}, {1920, 1080}, {640, 480}}) {
                Scene scene = new Scene(root, size[0], size[1]);
                root.applyCss(); root.layout(); root.applyCss(); root.layout();
                assertTrue(root.lookupAll(".scroll-pane").isEmpty());
                for (var node : root.lookupAll(".setup-start, .setup-secondary, .setup-chip")) {
                    var bounds = node.localToScene(node.getBoundsInLocal());
                    assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= size[0] + 1, node + " x " + bounds);
                    assertTrue(bounds.getMinY() >= 0 && bounds.getMaxY() <= size[1] + 1, node + " y " + bounds);
                }
                capture(scene, "versus-setup-" + size[0] + "x" + size[1]);
                scene.setRoot(new StackPane());
            }
            Scene scene = new Scene(root, 960, 720);
            root.applyCss(); root.layout();
            var keyTexts = root.lookupAll(".setup-key").stream().map(n -> ((Label) n).getText()).toList();
            assertEquals(12, keyTexts.size(), "두 사람 × 6개 키");
            assertTrue(keyTexts.containsAll(java.util.List.of("A", "D", "W", "S", "Space", "Q", "←", "→", "↑", "↓", "Enter", "/")), keyTexts.toString());
            scene.setRoot(new StackPane());
        });
    }

    @Test void keysAndClicksChooseRuleAndDifficultyBeforeStarting() throws Exception {
        fx(() -> {
            AtomicReference<VersusConfig> started = new AtomicReference<>();
            AtomicInteger back = new AtomicInteger();
            var root = new LocalVersusSetupScreen(started::set, back::incrementAndGet, Difficulty.NORMAL);
            Scene scene = new Scene(root, 960, 720);
            root.applyCss(); root.layout();
            assertEquals(VersusRule.NORMAL, root.selectedRule());
            press(root, KeyCode.ENTER);
            assertEquals(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), started.get());
            press(root, KeyCode.RIGHT);
            press(root, KeyCode.DOWN);
            press(root, KeyCode.ENTER);
            assertEquals(VersusConfig.of(VersusRule.ITEM, Difficulty.HARD), started.get());
            press(root, KeyCode.RIGHT);
            press(root, KeyCode.ENTER);
            assertEquals(VersusRule.TIME_LIMIT, started.get().rule());
            assertEquals(VersusConfig.DEFAULT_TIME_LIMIT_SECONDS, started.get().timeLimitSeconds());
            root.lookupAll(".setup-chip").stream().map(n -> (Button) n).filter(b -> b.getText().contains("EASY")).findFirst().orElseThrow().fire();
            assertEquals(Difficulty.EASY, root.selectedDifficulty());
            press(root, KeyCode.ESCAPE);
            assertEquals(1, back.get());
            scene.setRoot(new StackPane());
        });
    }

    @Test
    void aPortraitWindowStacksTheModesAndALandscapeWindowPutsThemSideBySide() throws Exception {
        fx(() -> {
            LocalVersusSetupScreen root = new LocalVersusSetupScreen(config -> { }, () -> { }, Difficulty.NORMAL);
            Scene scene = new Scene(root, 640, 900);
            root.applyCss(); root.layout(); root.applyCss(); root.layout();
            var modes = new java.util.ArrayList<>(root.lookupAll(".setup-mode"));
            assertEquals(3, modes.size());
            var first = modes.get(0).localToScene(modes.get(0).getLayoutBounds());
            var second = modes.get(1).localToScene(modes.get(1).getLayoutBounds());
            var third = modes.get(2).localToScene(modes.get(2).getLayoutBounds());
            assertTrue(second.getMinY() >= first.getMaxY() && third.getMinY() >= second.getMaxY(),
                    "세로 창에서는 모드 카드가 위아래로 쌓인다");
            assertTrue(first.getWidth() > 500, "카드가 화면 너비를 쓴다: " + first);
            var keys = root.lookupAll(".setup-key");
            assertEquals(12, keys.size(), "2인 키 12개(HOLD 포함)가 모두 보인다");
            for (Node key : keys) {
                var bounds = key.localToScene(key.getBoundsInLocal());
                assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= 641, "키가 화면 안에 있다: " + bounds);
            }
            scene.setRoot(new StackPane());
            Scene wide = new Scene(root, 960, 640);
            root.applyCss(); root.layout(); root.applyCss(); root.layout();
            first = modes.get(0).localToScene(modes.get(0).getLayoutBounds());
            second = modes.get(1).localToScene(modes.get(1).getLayoutBounds());
            assertTrue(second.getMinX() > first.getMaxX() - 1, "가로 창에서는 나란히 놓인다: " + first + " / " + second);
            assertNotNull(wide);
        });
    }
}
