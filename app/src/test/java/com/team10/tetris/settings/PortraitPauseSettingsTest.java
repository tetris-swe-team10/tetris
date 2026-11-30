package com.team10.tetris.settings;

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
import org.junit.jupiter.api.io.TempDir;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.stage.Stage;

/** 1인 일시정지 설정 창의 세로 시안(I-P20, 640×900). 캡처는 build/ui-smoke/portrait-pause-settings.png */
@Tag("ui")
class PortraitPauseSettingsTest {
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
    void portraitPauseSettingsFillsTheWidthWithoutScrollingAndKeepsTheButtonsOnScreen() throws Exception {
        fx(() -> {
            var settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
            var pane = new PauseSettingsPane(settings, mode -> { }, () -> { }, () -> { }, () -> { });
            Stage stage = new Stage();
            Scene scene = new Scene(pane, 640, 900);
            scene.getStylesheets().add(getClass().getResource("/com/team10/tetris/settings.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            try {
                for (int i = 0; i < 4; i++) { pane.applyCss(); pane.layout(); }
                capture(scene, "portrait-pause-settings");
                ScrollPane scroll = (ScrollPane) pane.lookup(".pause-settings-scroll");
                var bounds = scroll.localToScene(scroll.getLayoutBounds());
                assertEquals(624, bounds.getWidth(), 2, "세로에서는 가로 폭을 꽉 채운다(양쪽 8): " + bounds);
                assertEquals(8, bounds.getMinX(), 2);
                assertTrue(bounds.getHeight() <= 900 - 16, "화면 안: " + bounds);
                Node bar = scroll.lookup(".scroll-bar:vertical");
                assertTrue(bar == null || !bar.isVisible(), "스크롤 없이 한 번에 보인다");
                List<String> buttons = pane.lookupAll(".button").stream().filter(Node::isVisible).map(n -> ((Button) n).getText())
                        .filter(text -> List.of("게임 계속", "시작 화면", "설정 초기화", "설정 저장").contains(text)).toList();
                assertEquals(List.of("게임 계속", "시작 화면", "설정 초기화", "설정 저장"), buttons, "I-P20 버튼 순서");
                for (Node button : pane.lookupAll(".button")) {
                    if (button instanceof Button b && List.of("게임 계속", "설정 저장").contains(b.getText())) {
                        var box = b.localToScene(b.getBoundsInLocal());
                        assertTrue(box.getMaxY() <= 900 && box.getMaxX() <= 640, "아래 버튼이 화면 안에 있다: " + box);
                    }
                }
            } finally {
                stage.close();
            }
        });
    }

    /** 세로 창은 폭이 약 400px까지 줄어든다(최소 높이 560). 좁은 창에서도 아래 버튼 4개가 설정 창 안에 글자가 잘리지 않고 다 보여야 한다. */
    @Test
    void narrowPortraitWindowKeepsAllFooterButtonsInsideTheDialog() throws Exception {
        for (double[] size : new double[][] {{400, 562}, {540, 760}, {640, 900}}) {
            fx(() -> {
                var settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
                var pane = new PauseSettingsPane(settings, mode -> { }, () -> { }, () -> { }, () -> { });
                Stage stage = new Stage();
                Scene scene = new Scene(pane, size[0], size[1]);
                scene.getStylesheets().add(getClass().getResource("/com/team10/tetris/settings.css").toExternalForm());
                stage.setScene(scene);
                stage.show();
                try {
                    for (int i = 0; i < 4; i++) { pane.applyCss(); pane.layout(); }
                    var dialog = pane.lookup(".pause-settings-dialog");
                    var inner = dialog.localToScene(dialog.getLayoutBounds());
                    assertTrue(inner.getMaxX() <= scene.getWidth() + 0.5, size[0] + "x" + size[1] + " 설정 창이 창 밖으로 넘친다: " + inner);
                    var footer = (javafx.scene.layout.HBox) pane.lookup("#settings-footer");
                    for (var node : footer.getChildren()) {
                        if (!(node instanceof javafx.scene.control.Button b)) continue;
                        var box = b.localToScene(b.getBoundsInLocal());
                        assertTrue(box.getMaxX() <= inner.getMaxX() + 0.5,
                                size[0] + "x" + size[1] + " " + b.getText() + " 버튼이 설정 창 밖으로 잘린다: " + box + " / " + inner);
                        var text = (javafx.scene.text.Text) b.lookup(".text");
                        assertEquals(b.getText(), text.getText(), size[0] + "x" + size[1] + " 버튼 글자가 잘리지 않는다");
                    }
                    capture(scene, "portrait-pause-settings-" + (int) size[0]);
                } finally {
                    stage.close();
                }
            });
        }
    }
}
