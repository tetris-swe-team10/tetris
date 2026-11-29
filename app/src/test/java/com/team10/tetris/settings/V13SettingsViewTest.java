package com.team10.tetris.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.team10.tetris.ui.AppFonts;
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
import org.junit.jupiter.api.io.TempDir;

/** V13 설정 화면: 새 글꼴·배경·미리보기 카드가 보이고, 일시정지 중 설정도 같은 글꼴을 쓴다. */
@Tag("ui")
class V13SettingsViewTest {
    @TempDir Path temp;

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

    private Scene show(javafx.scene.Parent root) {
        Scene scene = new Scene(root, 1180, 750);
        scene.getStylesheets().add(getClass().getResource("/com/team10/tetris/settings.css").toExternalForm());
        root.applyCss(); root.layout();
        return scene;
    }

    @Test void settingsScreenUsesV13FontsBackgroundAndPreviewCard() throws Exception {
        fx(() -> {
            GameSettings settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
            SettingsScreen screen = new SettingsScreen(settings, mode -> { }, () -> { }, () -> { });
            Scene scene = show(screen);
            assertEquals(AppFonts.DISPLAY_FAMILY, ((Label) screen.lookup(".settings-title")).getFont().getFamily());
            assertNotNull(screen.lookup(".settings-wall"));
            var preview = screen.lookup(".settings-preview");
            assertNotNull(preview);
            assertEquals(2, preview.lookupAll("Canvas").size());
            var current = preview.lookupAll(".settings-palette-current").stream()
                    .filter(javafx.scene.Node::isVisible).toList();
            assertEquals(1, current.size());
            settings.setColorBlindMode(true);
            var after = preview.lookupAll(".settings-palette-current").stream()
                    .filter(javafx.scene.Node::isVisible).toList();
            assertEquals(1, after.size());
            assertNotSame(current.getFirst(), after.getFirst());
            capture(scene, "v13-settings");
        });
    }

    @Test void pauseSettingsKeepsTheNewFonts() throws Exception {
        fx(() -> {
            GameSettings settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
            PauseSettingsPane pane = new PauseSettingsPane(settings, mode -> { }, () -> { }, () -> { }, () -> { });
            Scene scene = show(pane);
            assertEquals(AppFonts.TITLE_FAMILY, ((Label) pane.lookup(".settings-title")).getFont().getFamily());
            capture(scene, "v13-settings-pause");
        });
    }
    @Test void scoreResetConfirmSitsOverTheSettingsScreen() throws Exception {
        fx(() -> {
            GameSettings settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
            SettingsScreen screen = new SettingsScreen(settings, mode -> { }, () -> { }, () -> { });
            var dialog = com.team10.tetris.ui.V13Dialog.confirm("점수 초기화",
                    "저장된 게임 기록을 모두 삭제합니다. 되돌릴 수 없어요. 계속할까요?", "취소", "삭제", () -> { }, () -> { });
            javafx.scene.layout.StackPane host = new javafx.scene.layout.StackPane(screen, dialog.overlay());
            Scene scene = show(host);
            capture(scene, "v13-settings-confirm");
            assertEquals(2, host.lookupAll(".v13-modal-button").size());
        });
    }

}
