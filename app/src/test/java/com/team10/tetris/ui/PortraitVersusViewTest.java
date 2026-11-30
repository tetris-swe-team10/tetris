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
import com.team10.tetris.game.versus.PlayerSide;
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
    void portraitGameFollowsTheFigmaI_P3Layout() throws Exception {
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
            assertTrue(texts.containsAll(List.of("PLAYER 1", "PLAYER 2", "SCORE", "LINES", "NEXT", "000000")), texts.toString());
            assertTrue(texts.contains("3 / 10") && texts.contains("2 / 10"), "받은 공격 숫자: " + texts);
            assertTrue(texts.contains("남은 시간") && texts.contains("02:00") && texts.contains("VS"), texts.toString());
            assertTrue(texts.stream().anyMatch(t -> t.startsWith("A D 이동")), "PLAYER 1 키 안내: " + texts);

            var boards = view.lookupAll("Canvas").stream().filter(n -> ((javafx.scene.canvas.Canvas) n).getHeight() > 200).toList();
            assertEquals(2, boards.size());
            var b1 = boards.get(0).localToScene(boards.get(0).getBoundsInLocal());
            var b2 = boards.get(1).localToScene(boards.get(1).getBoundsInLocal());
            assertEquals(20 + 5.48, b1.getMinX(), 2, "PLAYER 1 보드: " + b1);
            assertEquals(210 + 5.48, b1.getMinY(), 2);
            assertEquals(408 + 5.48, b2.getMinX(), 2, "PLAYER 2 보드: " + b2);
            assertEquals(201, b1.getWidth(), 2);

            // 대기 공격 그림 칸은 보드 아래 바깥쪽에 있고 규칙 글(150~490)과 겹치지 않는다.
            var pending = view.lookupAll("Canvas").stream().filter(n -> n.isVisible() && ((javafx.scene.canvas.Canvas) n).getWidth() == 100).toList();
            assertEquals(2, pending.size(), "세로 화면의 다음 공격 그림 칸 2개");
            var p1 = pending.get(0).localToScene(pending.get(0).getBoundsInLocal());
            var p2 = pending.get(1).localToScene(pending.get(1).getBoundsInLocal());
            assertTrue(p1.getMaxX() <= 150 && p1.getMinY() >= 680 && p1.getMaxY() <= 815, "PLAYER 1 쪽: " + p1);
            assertTrue(p2.getMinX() >= 490 && p2.getMaxX() <= 640 && p2.getMaxY() <= 815, "PLAYER 2 쪽: " + p2);
            assertTrue(view.lookupAll(".scroll-pane").isEmpty());

            // 가로 부품(옆 칸·키캡)은 세로에서 숨는다.
            assertTrue(view.lookupAll(".versus-score").stream().noneMatch(Node::isVisible), "가로용 점수 줄은 숨는다");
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
            assertEquals(70, bounds.getMinX(), 2, "I-P18 결과 창 x: " + bounds);
            assertEquals(260, bounds.getMinY(), 2);
            capture(scene, "result");
        });
    }

    @Test
    void landscapeKeepsTheOriginalLayoutAndHidesPortraitParts() throws Exception {
        fx(() -> {
            var match = new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL));
            var view = new LocalVersusView(match, new CanvasBoardRenderer(), () -> { }, () -> { }, VersusKeyBindings.defaults());
            Scene scene = new Scene(view, 960, 640);
            settle(view);
            assertTrue(labels(view).contains("공격 규칙"), "가로 화면에는 공격 규칙 판이 있다");
            assertTrue(view.lookupAll(".versus-p-cap").stream().noneMatch(Node::isVisible), "세로용 글자는 가로에서 숨는다");
            var pending = view.pendingAttackCanvas(PlayerSide.PLAYER1);
            assertTrue(pending.isVisible());
            capture(scene, "landscape");
        });
    }
}
