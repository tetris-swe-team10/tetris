package com.team10.tetris.screen;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.input.MenuKeyBindings;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

/** 요구사항 1-8: 시작 메뉴에서 쓰지 않는 키를 누르면 사용 가능한 키를 보여 준다. 캡처는 build/ui-smoke/start-key-hint-*.png */
@Tag("ui")
class StartScreenKeyHintTest {

    private interface Body {
        void run() throws Exception;
    }

    private static void onFx(Body body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                body.run();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void press(StartScreen view, KeyCode code, boolean control) {
        Event.fireEvent(view, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, control, false, false));
    }

    private static StartScreen screen(AtomicInteger started) {
        return new StartScreen(Map.of(StartMenuAction.START_GAME, started::incrementAndGet,
                StartMenuAction.OPEN_SETTINGS, () -> { }, StartMenuAction.OPEN_SCOREBOARD, () -> { },
                StartMenuAction.EXIT, () -> { }), MenuKeyBindings.defaults());
    }

    @Test
    void otherKeyShowsUsableKeysAndMenuKeysStillWork() throws Exception {
        onFx(() -> {
            AtomicInteger started = new AtomicInteger();
            StartScreen view = screen(started);
            new Scene(view, 960, 640);
            assertFalse(view.keyHintVisible(), "처음에는 아래 안내 문구만");

            press(view, KeyCode.X, false);
            assertTrue(view.keyHintVisible(), "다른 키를 누르면 안내");
            String text = ((Label) view.lookup("#start-key-hint")).getText();
            assertTrue(text.startsWith("X 키는 사용할 수 없습니다"), text);
            assertTrue(text.contains("Enter / Space 선택"), text);

            press(view, KeyCode.DIGIT1, false);
            assertTrue(((Label) view.lookup("#start-key-hint")).getText().startsWith("1 키는"), "누른 키로 바뀜");

            press(view, KeyCode.DOWN, false);
            assertFalse(view.keyHintVisible(), "메뉴를 움직이면 바로 사라짐");
            press(view, KeyCode.UP, false);
            press(view, KeyCode.X, false);
            press(view, KeyCode.ENTER, false);
            assertEquals(1, started.get(), "안내가 떠 있어도 Enter는 그대로 선택");
            assertFalse(view.keyHintVisible());
        });
    }

    @Test
    void shortcutsAndModifierKeysDoNotShowHint() throws Exception {
        onFx(() -> {
            StartScreen view = screen(new AtomicInteger());
            new Scene(view, 960, 640);
            press(view, KeyCode.SHIFT, false);
            press(view, KeyCode.ALT, false);
            press(view, KeyCode.WINDOWS, false);
            press(view, KeyCode.VOLUME_UP, false);
            press(view, KeyCode.C, true);
            assertFalse(view.keyHintVisible(), "조합키·단축키·미디어 키에는 안내 없음");
        });
    }

    @Test
    void hintFitsEveryLayoutWithoutCoveringMenu() throws Exception {
        onFx(() -> {
            for (int[] size : new int[][] {{960, 640}, {640, 900}, {1920, 1080}}) {
                StartScreen view = screen(new AtomicInteger());
                Scene scene = new Scene(view, size[0], size[1]);
                view.applyCss();
                view.layout();
                press(view, KeyCode.X, false);
                view.applyCss();
                view.layout();
                var hint = view.lookup("#start-key-hint");
                var bounds = hint.localToScene(hint.getBoundsInLocal());
                String name = size[0] + "x" + size[1];
                assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= size[0], name + " 가로");
                assertTrue(bounds.getMinY() >= 0 && bounds.getMaxY() <= size[1], name + " 세로");
                for (var button : view.lookupAll(".menu-button")) {
                    var b = button.localToScene(button.getBoundsInLocal());
                    assertFalse(b.intersects(bounds), name + " 메뉴 버튼을 가리지 않음");
                }
                WritableImage image = scene.snapshot(null);
                BufferedImage png = new BufferedImage(size[0], size[1], BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < size[1]; y++) for (int x = 0; x < size[0]; x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
                Path out = Path.of("build/ui-smoke/start-key-hint-" + name + ".png");
                Files.createDirectories(out.getParent());
                ImageIO.write(png, "png", out.toFile());
            }
        });
    }
}
