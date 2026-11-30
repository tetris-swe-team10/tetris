package com.team10.tetris.settings;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("ui")
class VolumeSettingsUiTest {
    @TempDir Path temp;

    @Test
    void settingsPanelShowsThreeVolumeRowsAndSavesTheChoice() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                GameSettings settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
                SettingsScreen panel = new SettingsScreen(settings, mode -> { }, () -> { }, () -> { });
                new Scene(panel, 960, 1200).getStylesheets().add(getClass()
                        .getResource("/com/team10/tetris/settings.css").toExternalForm());
                panel.applyCss();
                panel.layout();
                var sliders = panel.lookupAll(".volume-slider").stream().map(node -> (Slider) node).toList();
                assertEquals(3, sliders.size(), "배경음·착지음·공격음");
                assertEquals(25, sliders.get(0).getValue(), "배경음 기본은 25");
                assertEquals(100, sliders.get(1).getValue());
                sliders.get(0).setValue(50);
                sliders.get(2).setValue(0);
                assertEquals(50, settings.getBgmVolume());
                assertEquals(0, settings.getAttackVolume());
                assertEquals(100, settings.getEffectVolume(), "다른 항목은 그대로");
                Label value = (Label) sliders.get(0).getParent().getChildrenUnmodifiable().get(1);
                assertEquals("50%", value.getText());
                // 슬라이더를 놓아도 명시적으로 저장하기 전에는 파일을 바꾸지 않는다.
                Path file = temp.resolve("settings.properties");
                int savedBefore = new GameSettings(new SettingsManager(file)).getBgmVolume();
                sliders.get(0).setValueChanging(true);
                sliders.get(0).setValue(30);
                sliders.get(0).setValue(35);
                assertEquals(35, settings.getBgmVolume(), "끄는 동안에도 배경음 값은 바로 바뀐다");
                assertEquals(savedBefore, new GameSettings(new SettingsManager(file)).getBgmVolume(), "끄는 동안에는 저장하지 않는다");
                sliders.get(0).setValueChanging(false);
                assertEquals(savedBefore, new GameSettings(new SettingsManager(file)).getBgmVolume(), "놓아도 저장하지 않는다");
                ((javafx.scene.control.Button)panel.lookup("#save-settings")).fire();
                assertEquals(35, new GameSettings(new SettingsManager(file)).getBgmVolume(), "설정 저장으로 확정한다");
                sliders.get(0).setValue(50);
                assertEquals("끔", ((Label) sliders.get(2).getParent().getChildrenUnmodifiable().get(1)).getText());
                // 키보드: 슬라이더에 포커스가 있으면 ←→는 5씩 값을 바꾼다.
                sliders.get(0).requestFocus();
                sliders.get(0).getScene().getRoot().fireEvent(new javafx.scene.input.KeyEvent(
                        javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.RIGHT, false, false, false, false));
                assertEquals(55, settings.getBgmVolume());
                var image = sliders.get(0).getScene().snapshot(null);
                java.nio.file.Path out = java.nio.file.Path.of("build/ui-smoke/volume-settings.png");
                java.nio.file.Files.createDirectories(out.getParent());
                var png = new java.awt.image.BufferedImage((int) image.getWidth(), (int) image.getHeight(),
                        java.awt.image.BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < png.getHeight(); y++)
                    for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
                javax.imageio.ImageIO.write(png, "png", out.toFile());
            } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(20, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
