package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.game.versus.LocalVersusMatch;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.VersusKeyBindings;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;

/** 같은 PC 대전 세로 시안(I-P3 게임 · I-P17 일시정지 · I-P18 결과, 640×900). 캡처는 build/ui-smoke/portrait-versus-*.png */
@Tag("ui")
class PortraitVersusViewTest {
    private static void fx(Runnable task) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> { try { task.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); } });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void settle(Region view) {
        for (int i = 0; i < 3; i++) { view.applyCss(); view.layout(); }
    }

    private static void capture(Scene scene, String name) {
        try {
            var image = scene.snapshot(null);
            BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < png.getHeight(); y++)
                for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            Path out = Path.of("build/ui-smoke/portrait-versus-" + name + ".png");
            Files.createDirectories(out.getParent());
            ImageIO.write(png, "png", out.toFile());
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }

    private static List<String> labels(Node root) {
        return root.lookupAll(".label").stream().filter(Node::isVisible).map(n -> ((Label) n).getText()).toList();
    }

    @Test
    void portraitGameFollowsTheFigmaV1Layout() throws Exception {
        fx(() -> {
            var first = new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL));
            var second = new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL));
            var match = new LocalVersusMatch(new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 120), first, second);
            var view = new LocalVersusView(match, new CanvasBoardRenderer(), () -> { }, () -> { }, VersusKeyBindings.defaults());
            Scene scene = new Scene(view, 640, 900);
            settle(view);
            var row = new java.util.ArrayList<Boolean>(java.util.Collections.nCopies(Board.WIDTH, true));
            row.set(3, false);
            first.receiveAttack(new AttackLines(List.of(row, row, row)));
            second.receiveAttack(new AttackLines(List.of(row, row)));
            view.redraw();
            settle(view);

            List<String> texts = labels(view);
            assertTrue(texts.containsAll(List.of("PLAYER 1", "PLAYER 2", "NEXT", "000000")), texts.toString());
            assertTrue(texts.contains("3 / 10줄") && texts.contains("2 / 10줄"), "받은 공격 숫자: " + texts);
            assertTrue(texts.contains("02:00"), texts.toString());
            assertFalse(texts.stream().anyMatch(t -> t.contains("ESC") || t.startsWith("A D 이동")));

            var boards = view.lookupAll("Canvas").stream().filter(n -> ((javafx.scene.canvas.Canvas) n).getHeight() > 200).toList();
            assertEquals(2, boards.size());
            var b1 = boards.get(0).localToScene(boards.get(0).getBoundsInLocal());
            var b2 = boards.get(1).localToScene(boards.get(1).getBoundsInLocal());
            assertEquals(33, b1.getMinX(), 2, "PLAYER 1 보드: " + b1);
            assertEquals(261, b1.getMinY(), 2);
            assertEquals(349, b2.getMinX(), 2, "PLAYER 2 보드: " + b2);
            assertEquals(257.6, b1.getWidth(), 2);

            assertTrue(texts.contains("HOLD"), texts.toString());
            assertSeparatePreviewCards(view, 2, 7);
            assertTrue(view.lookupAll(".scroll-pane").isEmpty());

            assertEquals(2, view.lookupAll(".battle-board-frame").size());
            capture(scene, "game");
        });
    }

    @Test
    void portraitPauseAndResultSitWhereTheFigmaPutsThem() throws Exception {
        fx(() -> {
            var match = new LocalVersusMatch(new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 1));
            var view = new LocalVersusView(match, new CanvasBoardRenderer(), () -> { }, () -> { }, VersusKeyBindings.defaults());
            Scene scene = new Scene(view, 640, 900);
            settle(view);
            view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            settle(view);
            Node title = view.lookup(".versus-pause-title");
            assertTrue(title.getParent().isVisible() && title.getParent().getParent().isVisible(), "ESC로 일시정지");
            var pause = title.getParent().localToScene(title.getParent().getLayoutBounds());
            assertEquals(140, pause.getMinX(), 2, "I-P17 일시정지 창 x: " + pause);
            assertEquals(290, pause.getMinY(), 2);
            capture(scene, "pause");
            view.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
            view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));

            view.advanceFrame(1100);
            view.redraw();
            settle(view);
            Node result = view.lookup(".versus-result");
            assertNotNull(result);
            var bounds = result.localToScene(result.getLayoutBounds());
            assertEquals(40, bounds.getMinX(), 2, "I-P18 결과 창 x: " + bounds);
            assertEquals(285, bounds.getMinY(), 2);
            capture(scene, "result");
        });
    }

    @Test
    void keyboardAndMouseCanPlayAndPauseInEveryDisplayMode() throws Exception {
        fx(() -> {
            for (var mode : com.team10.tetris.settings.DisplayMode.values()) {
                for (var rule : VersusRule.values()) {
                    var match = new LocalVersusMatch(VersusConfig.of(rule, Difficulty.NORMAL));
                    var view = new LocalVersusView(match, new CanvasBoardRenderer(true), () -> {}, () -> {}, VersusKeyBindings.defaults());
                    view.setDisplayMode(() -> mode);
                    int width = mode == com.team10.tetris.settings.DisplayMode.PORTRAIT ? 640
                            : mode == com.team10.tetris.settings.DisplayMode.FULL_SCREEN ? 1920 : 960;
                    int height = mode == com.team10.tetris.settings.DisplayMode.PORTRAIT ? 900 : width == 1920 ? 1080 : 640;
                    var scene = new Scene(view, width, height);
                    settle(view);
                    double scale = height / (mode == com.team10.tetris.settings.DisplayMode.PORTRAIT ? 900.0 : 640.0);
                    assertSeparatePreviewCards(view, 2, (mode == com.team10.tetris.settings.DisplayMode.PORTRAIT ? 7 : 8) * scale);
                    var side = com.team10.tetris.game.versus.PlayerSide.PLAYER1;
                    var board = view.lookupAll("Canvas").stream().map(javafx.scene.canvas.Canvas.class::cast)
                            .filter(canvas -> canvas.getHeight() > 200).findFirst().orElseThrow();
                    int before = match.snapshot(side).currentBlock().col();
                    board.getOnMouseClicked().handle(new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                            1, 1, 1, 1, javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false,
                            false, false, false, false, false, true, null));
                    assertEquals(before - 1, match.snapshot(side).currentBlock().col());
                    view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.D, false, false, false, false));
                    assertEquals(before, match.snapshot(side).currentBlock().col());
                    ((javafx.scene.control.Button) view.lookup("#battle-pause")).fire();
                    assertEquals(com.team10.tetris.game.GameState.PAUSED, match.snapshot(side).state());
                    view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
                    assertEquals(com.team10.tetris.game.GameState.PLAYING, match.snapshot(side).state());
                    view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.Q, false, false, false, false));
                    assertNotNull(match.snapshot(side).holdBlock());
                    if (rule == VersusRule.ITEM) capture(scene, "final-v2-" + mode.name().toLowerCase());
                    scene.setRoot(new javafx.scene.layout.Pane());
                }
            }
        });
    }

    private static void assertSeparatePreviewCards(Node view, int players, double gap) {
        var next = view.lookupAll(".battle-next-card").stream().toList();
        var hold = view.lookupAll(".battle-hold-card").stream().toList();
        assertEquals(players, next.size());
        assertEquals(players, hold.size());
        for (int i = 0; i < players; i++) {
            var a = next.get(i).localToScene(next.get(i).getLayoutBounds());
            var b = hold.get(i).localToScene(hold.get(i).getLayoutBounds());
            assertEquals(a.getMinX(), b.getMinX(), .5);
            assertEquals(gap, b.getMinY() - a.getMaxY(), .5);
        }
    }

    @Test
    void windowedAndFullscreenUseDistinctLayouts() throws Exception {
        fx(() -> {
            var match = new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL));
            var view = new LocalVersusView(match, new CanvasBoardRenderer(), () -> { }, () -> { }, VersusKeyBindings.defaults());
            Scene scene = new Scene(view, 960, 640);
            settle(view);
            assertTrue(labels(view).contains("받을 공격"));
            assertFalse(labels(view).stream().anyMatch(t -> t.contains("ESC")));
            var frames = view.lookupAll(".battle-board-frame").stream().toList();
            double right = frames.get(1).getLayoutX();
            view.setDisplayMode(() -> com.team10.tetris.settings.DisplayMode.FULL_SCREEN);
            settle(view);
            assertTrue(frames.get(1).getLayoutX() > right);
            assertTrue(labels(view).contains("HOLD"), "가로 화면에는 HOLD 칸이 있다");
            capture(scene, "landscape");
        });
    }
}
