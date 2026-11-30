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

import com.team10.tetris.input.VersusKeyBindings;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/** 2인 키 설정 창: 세로 창이면 I-P14(640×900) 배치, 가로 창이면 기존 배치. 캡처는 build/ui-smoke/versus-keys-*.png */
@Tag("ui")
class VersusKeyDialogTest {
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
            Path out = Path.of("build/ui-smoke/versus-keys-" + name + ".png");
            Files.createDirectories(out.getParent());
            ImageIO.write(png, "png", out.toFile());
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }

    private static Label cap(Scene scene, String text) {
        return scene.getRoot().lookupAll(".keys-cap").stream().map(n -> (Label) n).filter(l -> l.getText().equals(text))
                .findFirst().orElseThrow();
    }

    @Test
    void portraitWindowUsesTheFigmaI_P14Layout() throws Exception {
        fx(() -> {
            Stage owner = new Stage();
            VersusKeyDialog dialog = null;
            try {
                owner.setScene(new Scene(new StackPane(), 640, 900));
                owner.setX(0); owner.setY(0);
                owner.show();
                dialog = VersusKeyDialog.open(owner, VersusKeyBindings.defaults(), temp.resolve("keys.properties"));
                Scene scene = dialog.scene();
                scene.getRoot().applyCss(); scene.getRoot().layout();
                Node panel = scene.getRoot().lookup(".keys-panel");
                var bounds = panel.localToScene(panel.getLayoutBounds());
                double fit = Math.min(scene.getWidth() / 640, scene.getHeight() / 900);
                assertEquals(592 * fit, bounds.getWidth(), 2, "실제 장면에 맞춘 판 너비");
                assertEquals(580 * fit, bounds.getHeight(), 2, "판은 592:580 비율: " + bounds);
                assertEquals((scene.getWidth() - 592 * fit) / 2, bounds.getMinX(), 2, "판 좌우 여백이 같다");
                var a = cap(scene, "A").localToScene(cap(scene, "A").getLayoutBounds());
                var left = cap(scene, "←").localToScene(cap(scene, "←").getLayoutBounds());
                assertEquals(150, (a.getMinX() - bounds.getMinX()) / fit, 2, "PLAYER 1 키 열은 판 안 x=150");
                assertEquals(350, (left.getMinX() - bounds.getMinX()) / fit, 2, "PLAYER 2 키 열은 판 안 x=350");
                assertEquals(a.getMinY(), left.getMinY(), 1, "한 줄");
                assertTrue(bounds.getHeight() > bounds.getWidth() * 0.9 && bounds.getWidth() > 640 * fit * 0.9,
                        "세로 창에서는 판이 화면 너비를 쓴다: " + bounds + " / " + scene.getWidth());
                long changeButtons = scene.getRoot().lookupAll(".keys-button").stream()
                        .filter(n -> ((Button) n).getText().equals("변경")).count();
                assertEquals(12, changeButtons, "변경 버튼 12개(HOLD 포함)");
                capture(scene, "640x900");
            } finally {
                if (dialog != null) dialog.close();
                owner.close();
            }
        });
    }

    @Test
    void landscapeWindowKeepsTheOriginalLayout() throws Exception {
        fx(() -> {
            Stage owner = new Stage();
            VersusKeyDialog dialog = null;
            try {
                owner.setScene(new Scene(new StackPane(), 960, 640));
                owner.setX(0); owner.setY(0);
                owner.show();
                dialog = VersusKeyDialog.open(owner, VersusKeyBindings.defaults(), temp.resolve("keys.properties"));
                Scene scene = dialog.scene();
                scene.getRoot().applyCss(); scene.getRoot().layout();
                Node panel = scene.getRoot().lookup(".keys-panel");
                var bounds = panel.localToScene(panel.getLayoutBounds());
                assertEquals(720.0 / 580, bounds.getWidth() / bounds.getHeight(), 0.01, "가로 창의 판은 720:580 비율: " + bounds);
                assertTrue(bounds.getWidth() < scene.getWidth() * 0.85, "가로 창에서는 판이 화면 가운데 일부만 차지한다: " + bounds);
                capture(scene, "960x640");
            } finally {
                if (dialog != null) dialog.close();
                owner.close();
            }
        });
    }
}
