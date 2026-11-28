package com.team10.tetris.settings;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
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
                SettingsPanel panel = new SettingsPanel(settings, mode -> { }, () -> { }, null);
                new Scene(new StackPane(panel), 960, 1200).getStylesheets().add(getClass()
                        .getResource("/com/team10/tetris/settings.css").toExternalForm());
                panel.applyCss();
                panel.layout();
                var rows = panel.lookupAll(".settings-choice-row").stream().filter(node -> node instanceof HBox row
                        && row.getChildren().size() == 5 && row.getChildren().get(0) instanceof ToggleButton first
                        && first.getText().equals("끔")).map(node -> (HBox) node).toList();
                assertEquals(3, rows.size(), "배경음·착지음·공격음");
                assertEquals("25%", selected(rows.get(0)), "배경음 기본은 25%");
                assertEquals("100%", selected(rows.get(1)));
                ((ToggleButton) rows.get(0).getChildren().get(2)).fire();
                ((ToggleButton) rows.get(2).getChildren().get(0)).fire();
                assertEquals(50, settings.getBgmVolume());
                assertEquals(0, settings.getAttackVolume());
                assertEquals(100, settings.getEffectVolume(), "다른 항목은 그대로");
                assertEquals("50%", selected(rows.get(0)));
            } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(20, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static String selected(HBox row) {
        return row.getChildren().stream().map(n -> (ToggleButton) n).filter(ToggleButton::isSelected)
                .map(ToggleButton::getText).findFirst().orElse("");
    }
}
