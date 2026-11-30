package com.team10.tetris.settings;

import java.util.Objects;
import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** 게임 화면 위에 표시되는 일시정지 설정 창. */
public final class PauseSettingsPane extends StackPane {
    public PauseSettingsPane(
            GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged,
            Runnable onScoreReset,
            Runnable onResume,
            Runnable onMainMenu) {
        com.team10.tetris.ui.AppFonts.load();
        Objects.requireNonNull(onResume);
        Objects.requireNonNull(onMainMenu);
        getStyleClass().addAll("settings-root", "pause-settings-overlay");
        setPadding(new Insets(16));
        setMinSize(0, 0);

        Label eyebrow = new Label("PAUSE / SETTINGS");
        eyebrow.getStyleClass().add("settings-eyebrow");
        Label title = new Label("설정");
        title.getStyleClass().add("settings-title");
        Label description = new Label("↑ ↓ 항목 이동 · ← → 옵션 이동 · Enter 선택/확정 · ESC 복귀");
        description.getStyleClass().add("settings-description");
        description.setWrapText(true);

        SettingsPanel panel = SettingsPanel.forPause(
                settings,
                onDisplayModeChanged,
                onScoreReset,
                null);

        Button resumeButton = new Button("게임 계속");
        resumeButton.getStyleClass().add("primary-button");
        resumeButton.setOnAction(event -> onResume.run());
        Button mainMenuButton = new Button("시작 화면");
        mainMenuButton.getStyleClass().add("secondary-button");
        mainMenuButton.setOnAction(event -> onMainMenu.run());

        HBox actions = panel.createFooter(resumeButton, mainMenuButton);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(12, new VBox(2, eyebrow, title), spacer, description);
        header.setAlignment(Pos.CENTER_LEFT);
        VBox content = new VBox(16, header, panel, actions);
        content.getStyleClass().add("pause-settings-dialog");
        content.setMinWidth(0);
        content.setMinHeight(VBox.USE_PREF_SIZE);
        content.setMaxWidth(Double.MAX_VALUE);

        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.getStyleClass().add("pause-settings-scroll");
        scrollPane.setFitToWidth(true);
        scrollPane.setMinSize(0, 0);
        scrollPane.maxWidthProperty().bind(javafx.beans.binding.Bindings.min(660, widthProperty().multiply(.9)));
        scrollPane.maxHeightProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                () -> Math.min(Math.max(0, getHeight() - 40), content.prefHeight(scrollPane.getWidth()) + 4),
                heightProperty(), scrollPane.widthProperty(), content.layoutBoundsProperty()));
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        StackPane.setAlignment(scrollPane, Pos.CENTER);
        getChildren().add(scrollPane);

        com.team10.tetris.ui.GameView.applyV13Fonts(content);
        SettingsNavigation.install(this, content, scrollPane);
        setFocusTraversable(true);
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                onResume.run();
                event.consume();
            }
        });
    }
}
