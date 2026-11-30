package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.team10.tetris.game.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** V13 1인 게임 화면: 시안 좌표(1180×750)대로 배치되고 V13 글꼴을 쓰는지 확인하고 확인용 그림을 남긴다. */
@Tag("ui")
class V13GameViewTest {
    private static void fx(Runnable body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { body.run(); } catch (Throwable error) { failure.set(error); } finally { done.countDown(); }
        });
        assertTrue(done.await(20, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void capture(Scene scene, String name) {
        try {
            var image = scene.snapshot(null);
            BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < png.getHeight(); y++)
                for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            Path file = Path.of("build/ui-smoke/" + name + ".png");
            Files.createDirectories(file.getParent());
            ImageIO.write(png, "png", file.toFile());
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }

    @Test void boardAndPanelsSitWhereTheV13DesignPutsThem() throws Exception {
        fx(() -> {
            GameView view = new GameView(new GameEngine(GameConfig.DEFAULT));
            Scene scene = new Scene(view, 1180, 750);
            view.applyCss(); view.layout();
            var board = view.getBoardCanvas();
            var at = board.localToScene(0, 0);
            assertEquals(425.9375, at.getX(), 1); // Final v2 1인 화면(SoloHud)의 보드 자리
            assertEquals(46.875, at.getY(), 1);
            assertEquals(280, board.getWidth()); // Final v2 보드 칸 28px
            assertEquals(560, board.getHeight());
            assertEquals(AppFonts.NUMERIC_FAMILY, ((Label) view.lookup(".v13-num-big")).getFont().getFamily());
            assertNotNull(view.lookup("#solo-speed-gauge"), "Final v2 속도 게이지");
            assertNotNull(view.lookup("#play-time"), "Final v2 플레이 시간");
            // Final v2 HUD의 일시정지·결과 버튼은 기본 본문 글꼴(12px)을 쓴다.
            assertEquals(AppFonts.FAMILY, ((javafx.scene.control.Button) view.lookup(".v13-button")).getFont().getFamily());
            capture(scene, "v13-game-normal");
        });
    }

    @Test void itemModeShowsTheItemCardAndDemoModeReplacesTheControls() throws Exception {
        fx(() -> {
            GameEngine engine = new GameEngine(new GameConfig(GameMode.ITEM, Difficulty.NORMAL));
            GameView view = new GameView(engine);
            Scene scene = new Scene(view, 1180, 750);
            engine.configureDemoItems(true, 10);
            view.redraw(); view.applyCss(); view.layout();
            capture(scene, "v13-game-item-demo");
            engine.configureDemoItems(false, 10);
            view.redraw();
            assertTrue(view.lookupAll(".solo-preview-card").stream().anyMatch(n -> n.isVisible()), "Final v2 다음 아이템 카드");
        });
    }

    private static void press(GameView view, javafx.scene.input.KeyCode code) {
        view.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", code,
                false, false, false, false));
    }

    @Test void escapeOpensThePauseMenuAndItsThreeChoicesWork() throws Exception {
        fx(() -> {
            GameEngine engine = new GameEngine(GameConfig.DEFAULT);
            GameView view = new GameView(engine);
            int[] home = {0};
            view.setOnMainMenuRequested(() -> home[0]++);
            Scene scene = new Scene(view, 1180, 750);
            view.applyCss(); view.layout();
            press(view, javafx.scene.input.KeyCode.ESCAPE);
            view.applyCss(); view.layout();
            assertNotNull(view.lookup(".v13-modal-card"), "ESC로 일시정지 메뉴가 열린다");
            assertEquals(GameState.PAUSED, engine.getState());
            assertEquals(3, view.lookupAll(".v13-modal-button").size());
            assertEquals(AppFonts.DISPLAY_FAMILY, ((Label) view.lookup(".v13-modal-title")).getFont().getFamily());
            capture(scene, "v13-pause-menu");
            press(view, javafx.scene.input.KeyCode.ESCAPE);
            assertNull(view.lookup(".v13-modal-card"), "ESC를 다시 누르면 닫히고");
            assertEquals(GameState.PLAYING, engine.getState(), "멈췄던 게임이 이어진다");
            press(view, javafx.scene.input.KeyCode.ESCAPE);
            press(view, javafx.scene.input.KeyCode.ENTER);
            assertEquals(GameState.PLAYING, engine.getState(), "첫 항목(게임 계속)");
            press(view, javafx.scene.input.KeyCode.ESCAPE);
            press(view, javafx.scene.input.KeyCode.UP);
            press(view, javafx.scene.input.KeyCode.ENTER);
            assertEquals(1, home[0], "위로 한 칸 돌면 마지막 항목(시작 화면)");
        });
    }

    @Test void pauseMenuSettingsChoiceOpensTheSettingsCallback() throws Exception {
        fx(() -> {
            GameView view = new GameView(new GameEngine(GameConfig.DEFAULT));
            int[] settings = {0};
            view.setOnMainMenuRequested(() -> { });
            view.setOnSettingsRequested(() -> settings[0]++);
            new Scene(view, 1180, 750);
            press(view, javafx.scene.input.KeyCode.ESCAPE);
            press(view, javafx.scene.input.KeyCode.DOWN);
            press(view, javafx.scene.input.KeyCode.ENTER);
            assertEquals(1, settings[0]);
            assertNull(view.lookup(".v13-modal-card"));
        });
    }

    @Test void resultButtonShowsTheCurrentRecordAndResumesOnConfirm() throws Exception {
        fx(() -> {
            GameEngine engine = new GameEngine(GameConfig.DEFAULT);
            GameView view = new GameView(engine);
            Scene scene = new Scene(view, 1180, 750);
            view.applyCss(); view.layout();
            view.lookupAll(".v13-button").stream()
                    .filter(javafx.scene.control.Button.class::isInstance)
                    .map(javafx.scene.control.Button.class::cast)
                    .filter(button -> "결과 보기".equals(button.getText()))
                    .findFirst().orElseThrow().fire();
            view.applyCss(); view.layout();
            assertNotNull(view.lookup(".v13-modal-card"));
            assertEquals(GameState.PAUSED, engine.getState());
            assertTrue(view.lookupAll(".label").stream().anyMatch(n -> ((Label) n).getText().equals("000000")));
            capture(scene, "v13-result-card");
            press(view, javafx.scene.input.KeyCode.ENTER);
            assertNull(view.lookup(".v13-modal-card"));
            assertEquals(GameState.PLAYING, engine.getState());
        });
    }

    @Test void portraitModeUsesTheV13VerticalLayout(@org.junit.jupiter.api.io.TempDir Path temp) throws Exception {
        fx(() -> {
            var settings = new com.team10.tetris.settings.GameSettings(
                    new com.team10.tetris.settings.SettingsManager(temp.resolve("settings.properties")));
            settings.setDisplayMode(com.team10.tetris.settings.DisplayMode.PORTRAIT);
            GameView view = new GameView(new GameEngine(GameConfig.DEFAULT), settings);
            Scene scene = new Scene(view, 640, 900);
            view.applyCss(); view.layout();
            var at = view.getBoardCanvas().localToScene(0, 0);
            assertEquals(33, at.getX(), 1); // Final v2 세로 보드 자리
            assertEquals(129, at.getY(), 1);
            var score = view.lookup(".v13-num-big").localToScene(0, 0);
            assertTrue(score.getX() < 100 && score.getY() < 100, "점수는 왼쪽 위(20, 38)에 놓인다: " + score);
            capture(scene, "v13-game-portrait");
            // 가운데 창도 세로 크기 가운데에 놓인다
            view.lookupAll(".v13-button").stream()
                    .filter(javafx.scene.control.Button.class::isInstance)
                    .map(javafx.scene.control.Button.class::cast)
                    .filter(button -> "결과 보기".equals(button.getText()))
                    .findFirst().orElseThrow().fire();
            view.applyCss(); view.layout();
            var card = view.lookup(".v13-modal-card").localToScene(0, 0);
            assertEquals(120, card.getX(), 2);
            assertEquals(230, card.getY(), 2);
            capture(scene, "v13-result-portrait");
        });
    }
}
