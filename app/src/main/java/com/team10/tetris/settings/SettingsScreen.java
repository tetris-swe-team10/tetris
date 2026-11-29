package com.team10.tetris.settings;

import java.util.Objects;
import java.util.function.Consumer;

import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** 시작 메뉴에서 진입하는 전체 페이지 설정 화면. */
public final class SettingsScreen extends BorderPane {
    private static final PseudoClass WIDE = PseudoClass.getPseudoClass("wide");
    private static final PseudoClass SHORT_WINDOW = PseudoClass.getPseudoClass("short-window");
    public SettingsScreen(
            GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged,
            Runnable onScoreReset,
            Runnable onBack) {
        com.team10.tetris.ui.AppFonts.load();
        getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/com/team10/tetris/settings.css")).toExternalForm());
        Objects.requireNonNull(onBack);
        getStyleClass().addAll("settings-root", "settings-screen");
        Region wall = new Region();
        wall.getStyleClass().add("settings-wall");
        Region shade = new Region();
        shade.getStyleClass().add("settings-backdrop-shade");
        wall.setMouseTransparent(true);
        shade.setMouseTransparent(true);

        Label eyebrow = new Label("SETTINGS");
        eyebrow.getStyleClass().add("settings-eyebrow");
        Label title = new Label("설정");
        title.getStyleClass().add("settings-title");
        Label description = new Label("↑ ↓ 항목 이동 · ← → 옵션 이동 · Enter 선택/확정 · ESC 뒤로");
        description.getStyleClass().addAll("settings-description", "settings-guide");
        description.setWrapText(true);

        SettingsPanel panel = new SettingsPanel(
                settings,
                onDisplayModeChanged,
                onScoreReset,
                null);

        Button backButton = new Button("시작 화면으로");
        backButton.getStyleClass().add("secondary-button");
        backButton.setMaxWidth(220);
        backButton.setOnAction(event -> onBack.run());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(14, new VBox(0, title, eyebrow), spacer, description);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setMinHeight(59);
        SettingsPreview preview = new SettingsPreview(settings);
        GridPane body = new GridPane();
        body.setHgap(16);
        body.setVgap(16);
        body.add(panel, 0, 0);
        body.add(preview, 0, 1);
        GridPane.setHgrow(panel, Priority.ALWAYS);
        widthProperty().addListener((obs, previous, width) -> {
            boolean wide = width.doubleValue() >= 850;
            pseudoClassStateChanged(WIDE, wide);
            GridPane.setColumnIndex(preview, wide ? 1 : 0);
            GridPane.setRowIndex(preview, wide ? 0 : 1);
        });

        HBox footer = panel.createFooter(backButton);
        VBox content = new VBox(7, header, body);
        content.getStyleClass().add("settings-content");
        content.setAlignment(Pos.TOP_LEFT);
        content.setMinWidth(0);
        content.setMinHeight(VBox.USE_PREF_SIZE);
        content.maxWidthProperty().bind(javafx.beans.binding.Bindings.min(1100, widthProperty().multiply(11.0 / 12)));
        content.setMaxHeight(VBox.USE_PREF_SIZE);
        heightProperty().addListener((obs, previous, height) ->
                pseudoClassStateChanged(SHORT_WINDOW, height.doubleValue() < 640));

        StackPane centeredContent = new StackPane(content);
        centeredContent.getStyleClass().add("settings-content-wrapper");
        centeredContent.setAlignment(Pos.CENTER);
        centeredContent.setMinWidth(0);

        ScrollPane scrollPane = new ScrollPane(centeredContent);
        scrollPane.getStyleClass().add("settings-scroll");
        scrollPane.setFitToWidth(true);
        scrollPane.viewportBoundsProperty().addListener((obs, oldBounds, bounds) ->
                centeredContent.setMinHeight(bounds.getHeight()));
        scrollPane.setMinSize(0, 0);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setPannable(true);
        footer.maxWidthProperty().bind(content.maxWidthProperty());
        VBox.setMargin(footer, new Insets(8, 0, 12, 0));
        VBox layout = new VBox(scrollPane, footer);
        layout.setAlignment(Pos.TOP_CENTER);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);
        setCenter(new StackPane(wall, shade, layout));

        SettingsNavigation.install(this, layout, scrollPane);
        setFocusTraversable(true);
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                onBack.run();
                event.consume();
            }
        });
    }

}
