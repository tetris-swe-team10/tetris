package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.score.GameRecord;
import com.team10.tetris.score.ScoreboardManager;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;

@Tag("ui")
class ScoreboardViewLayoutTest {
    @TempDir Path dir;

    private static void fx(Runnable task) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> { try { task.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); } });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void press(javafx.scene.Node node, KeyCode code) {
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

    private ScoreboardManager manager(int normalRecords) throws Exception {
        ScoreboardManager manager = new ScoreboardManager(dir.resolve("scores.json"));
        for (int i = 0; i < normalRecords; i++)
            manager.save(new GameRecord("Player" + i, 98400 - i * 7000, 42 - i * 3, LocalDateTime.now(),
                    GameMode.NORMAL, Difficulty.NORMAL));
        manager.save(new GameRecord("ItemHero", 5000, 5, LocalDateTime.now(), GameMode.ITEM, Difficulty.NORMAL));
        return manager;
    }

    @Test void tenRecordsAllFitWithoutScrollAtEverySize() throws Exception {
        ScoreboardManager manager = manager(10);
        fx(() -> {
            var view = new ScoreboardView(manager);
            for (int[] size : new int[][] {{960, 720}, {640, 900}, {1920, 1080}, {640, 480}}) {
                Scene scene = new Scene(view, size[0], size[1]);
                view.applyCss(); view.layout(); view.applyCss(); view.layout();
                assertTrue(view.lookupAll(".scroll-pane").isEmpty());
                assertEquals(10, view.lookupAll(".scoreboard-rank").size());
                for (var node : view.lookupAll(".scoreboard-chip, .scoreboard-back")) {
                    var bounds = node.localToScene(node.getBoundsInLocal());
                    assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= size[0] + 1, node + " x " + bounds);
                    assertTrue(bounds.getMinY() >= 0 && bounds.getMaxY() <= size[1] + 1, node + " y " + bounds);
                }
                capture(scene, "scoreboard-" + size[0] + "x" + size[1]);
                scene.setRoot(new StackPane());
            }
        });
    }

    @Test void filtersFollowChipsKeysAndShowTheHighScore() throws Exception {
        ScoreboardManager manager = manager(3);
        fx(() -> {
            AtomicInteger back = new AtomicInteger();
            var view = new ScoreboardView(manager);
            view.setOnBackRequested(back::incrementAndGet);
            Scene scene = new Scene(view, 960, 720);
            view.applyCss(); view.layout();
            var texts = view.lookupAll(".label").stream().map(n -> ((Label) n).getText()).toList();
            assertTrue(texts.contains("HIGH SCORE  098400"), texts.toString());
            assertTrue(texts.contains("Player0") && !texts.contains("ItemHero"));
            press(view, KeyCode.DOWN);
            view.applyCss(); view.layout();
            assertEquals(GameMode.ITEM, view.selectedMode());
            assertTrue(view.lookupAll(".label").stream().anyMatch(n -> ((Label) n).getText().equals("ItemHero")));
            press(view, KeyCode.UP);
            view.lookupAll(".scoreboard-chip").stream().map(n -> (Button) n).filter(b -> b.getText().contains("EASY")).findFirst().orElseThrow().fire();
            assertEquals(Difficulty.EASY, view.selectedDifficulty());
            assertTrue(view.lookupAll(".scoreboard-empty").size() == 1, "기록이 없으면 안내 문구");
            press(view, KeyCode.ESCAPE);
            assertEquals(1, back.get());
            scene.setRoot(new StackPane());
        });
    }

    @Test
    void aPortraitWindowUsesTheTallTableAndAnEmptyBoardShowsTheMessage() throws Exception {
        fx(() -> {
            ScoreboardManager manager = new ScoreboardManager(dir.resolve("portrait-scores.tsv"));
            ScoreboardView view = new ScoreboardView(manager);
            Scene scene = new Scene(view, 640, 900);
            view.applyCss(); view.layout(); view.applyCss(); view.layout();
            var table = view.lookup(".scoreboard-table");
            var bounds = table.localToScene(table.getLayoutBounds());
            assertTrue(bounds.getHeight() > 600 && bounds.getWidth() > 560, "세로 창의 표는 길고 넓다: " + bounds);
            assertTrue(view.lookupAll(".scoreboard-empty-title").size() == 1, "기록이 없으면 안내 문구가 나온다");
            var empty = view.lookup(".scoreboard-empty-title");
            var emptyBounds = empty.localToScene(empty.getLayoutBounds());
            assertTrue(emptyBounds.getMinX() >= bounds.getMinX() && emptyBounds.getMaxX() <= bounds.getMaxX() + 1,
                    "안내 문구가 표 안에 있다: " + emptyBounds);
            scene.setRoot(new StackPane());
        });
    }
}
