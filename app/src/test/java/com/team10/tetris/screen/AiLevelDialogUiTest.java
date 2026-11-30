package com.team10.tetris.screen;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.game.versus.AiLevel;
import com.team10.tetris.input.MenuKeyBindings;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

/** AI 대전: 시작 메뉴의 AI 대전 버튼 자리(Final v2 J1)와 난이도 선택 카드(J2). 캡처는 build/ui-smoke/ai-dialog-*.png */
@Tag("ui")
class AiLevelDialogUiTest {
    private interface Body { void run() throws Exception; }

    private static void onFx(Body body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { body.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void press(Node target, KeyCode code) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static StartScreen screen(AtomicReference<AiLevel> started) {
        StartScreen[] self = new StartScreen[1];
        self[0] = new StartScreen(Map.of(
                StartMenuAction.START_GAME, () -> { },
                StartMenuAction.LOCAL_VERSUS, () -> { },
                StartMenuAction.AI_VERSUS, () -> self[0].openAiDialog(started::set),
                StartMenuAction.OPEN_SETTINGS, () -> { },
                StartMenuAction.OPEN_SCOREBOARD, () -> { },
                StartMenuAction.EXIT, () -> { }), MenuKeyBindings.defaults());
        return self[0];
    }

    private static void settle(Scene scene) {
        for (int i = 0; i < 3; i++) { scene.getRoot().applyCss(); scene.getRoot().layout(); }
    }

    private static void capture(Scene scene, String name) throws Exception {
        var image = scene.snapshot(null);
        BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < png.getHeight(); y++)
            for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        Path out = Path.of("build/ui-smoke/ai-dialog-" + name + ".png");
        Files.createDirectories(out.getParent());
        ImageIO.write(png, "png", out.toFile());
    }

    private static Button button(Node root, String text) {
        return root.lookupAll(".button").stream().filter(n -> n instanceof Button b && text.equals(b.getText()))
                .map(Button.class::cast).findFirst().orElseThrow();
    }

    @Test
    void aiVersusSitsRightBelowSamePcVersusAndSharesItsStyle() throws Exception {
        onFx(() -> {
            StartScreen view = screen(new AtomicReference<>());
            Scene scene = new Scene(view, 960, 640);
            settle(scene);
            var texts = view.lookupAll(".menu-button").stream().map(n -> ((Button) n).getText()).toList();
            assertEquals(texts.indexOf("같은 PC 대전") + 1, texts.indexOf("AI 대전"), "시안 J1: 같은 PC 대전 바로 아래: " + texts);
            var ai = button(view, "AI 대전");
            var local = button(view, "같은 PC 대전");
            assertEquals(local.getFont(), ai.getFont());
            assertEquals(local.getTextFill(), ai.getTextFill());
            assertEquals(local.getBackground(), ai.getBackground());
            assertEquals(local.getBorder(), ai.getBorder());
        });
    }

    @Test
    void theCardOpensCenteredPicksALevelWithTheKeysAndStarts() throws Exception {
        onFx(() -> {
            AtomicReference<AiLevel> started = new AtomicReference<>();
            StartScreen view = screen(started);
            Scene scene = new Scene(view, 960, 640);
            settle(scene);
            button(view, "AI 대전").fire();
            settle(scene);
            assertTrue(view.aiDialogOpen());
            Node card = view.lookup(".ai-dialog");
            var bounds = card.localToScene(card.getLayoutBounds());
            assertEquals(252, bounds.getMinX(), 2, "J2 카드 x: " + bounds);
            assertEquals(198, bounds.getMinY(), 2);
            assertEquals(456, bounds.getWidth(), 2);
            assertTrue(view.lookupAll(".ai-description").stream().anyMatch(n -> ((Label) n).getText().startsWith("Normal")));
            capture(scene, "960x640");

            press(card, KeyCode.RIGHT);
            assertTrue(view.lookupAll(".ai-description").stream().anyMatch(n -> ((Label) n).getText().startsWith("Hard")), "→로 Hard");
            press(card, KeyCode.LEFT);
            press(card, KeyCode.LEFT);
            assertTrue(view.lookupAll(".ai-description").stream().anyMatch(n -> ((Label) n).getText().startsWith("Easy")), "←←로 Easy");

            press(card, KeyCode.DOWN); // 메뉴가 움직이면 안 된다
            assertTrue(view.aiDialogOpen(), "방향키로 카드가 닫히지 않는다");
            button(view, "대전 시작").fire();
            assertEquals(AiLevel.EASY, started.get(), "고른 난이도가 전달된다");
            assertFalse(view.aiDialogOpen(), "시작하면 카드가 닫힌다");
        });
    }

    @Test
    void cancelAndEscapeCloseTheCardWithoutStarting() throws Exception {
        onFx(() -> {
            AtomicReference<AiLevel> started = new AtomicReference<>();
            StartScreen view = screen(started);
            Scene scene = new Scene(view, 640, 900);
            settle(scene);
            button(view, "AI 대전").fire();
            settle(scene);
            Node card = view.lookup(".ai-dialog");
            var bounds = card.localToScene(card.getLayoutBounds());
            assertEquals((640 - 456) / 2.0, bounds.getMinX(), 2, "세로 화면에서도 가운데: " + bounds);
            capture(scene, "640x900");
            button(view, "취소").fire();
            assertFalse(view.aiDialogOpen());
            button(view, "AI 대전").fire();
            press(view.lookup(".ai-dialog"), KeyCode.ESCAPE);
            assertFalse(view.aiDialogOpen(), "ESC로 닫힌다");
            assertNull(started.get(), "취소하면 시작하지 않는다");
        });
    }
}
