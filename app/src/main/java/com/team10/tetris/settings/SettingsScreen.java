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
    private static final PseudoClass PORTRAIT = PseudoClass.getPseudoClass("portrait");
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
        VBox titleBox = new VBox(0, title, eyebrow);
        HBox header = new HBox(14, titleBox, spacer, description);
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
        var landscapeWidth = javafx.beans.binding.Bindings.min(1100, widthProperty().multiply(11.0 / 12));
        var portraitWidth = widthProperty().subtract(48);
        content.maxWidthProperty().bind(landscapeWidth);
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

        // 창이 세로(너비 < 높이)면 Final v2 세로 시안(I-P5): 행마다 설명, 미리보기·KEYS 두 칸, 상태 줄과 버튼 한 줄.
        Label status = (Label) footer.lookup("#settings-save-status");
        Button saveButton = (Button) footer.lookup("#save-settings");
        Button resetButton = (Button) footer.lookup("#reset-settings");
        boolean[] shaped = {false, false}; // {한 번 배치했는가, 지금 세로인가}
        javafx.beans.value.ChangeListener<Number> reshape = (obs, before, after) -> {
            boolean portrait = getWidth() > 0 && getWidth() < getHeight();
            if (shaped[0] && shaped[1] == portrait) return;
            shaped[0] = true;
            shaped[1] = portrait;
            pseudoClassStateChanged(PORTRAIT, portrait);
            panel.setDescriptionsShown(portrait);
            preview.setPortrait(portrait);
            content.maxWidthProperty().unbind();
            content.maxWidthProperty().bind(portrait ? portraitWidth : landscapeWidth);
            header.getChildren().clear();
            if (portrait) {
                titleBox.getChildren().setAll(title, eyebrow, description);
                header.getChildren().add(titleBox);
                description.setPadding(new Insets(10, 0, 0, 0));
                footer.getChildren().setAll(backButton, new Region(), resetButton, saveButton);
                HBox.setHgrow(footer.getChildren().get(1), Priority.ALWAYS);
                layout.getChildren().remove(status);
                layout.getChildren().add(layout.getChildren().indexOf(footer), status);
                VBox.setMargin(status, new Insets(0, 0, 0, 24));
                status.setAlignment(Pos.CENTER_LEFT);
                status.setMaxWidth(Double.MAX_VALUE);
                for (Button button : new Button[] {backButton, resetButton, saveButton}) {
                    double width = button == saveButton ? 166 : 150;
                    button.setMinSize(width, 40);
                    button.setPrefSize(width, 40);
                    button.setMaxSize(width, 40);
                }
            } else {
                titleBox.getChildren().setAll(title, eyebrow);
                header.getChildren().addAll(titleBox, spacer, description);
                description.setPadding(Insets.EMPTY);
                layout.getChildren().remove(status);
                footer.getChildren().setAll(backButton, status, saveButton, resetButton);
                HBox.setHgrow(status, Priority.ALWAYS);
                for (Button button : new Button[] {backButton, resetButton, saveButton}) {
                    button.setMinSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE);
                    button.setPrefSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE);
                    button.setMaxSize(button == backButton ? 220 : Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE);
                }
            }
        };
        widthProperty().addListener(reshape);
        heightProperty().addListener(reshape);

        SettingsNavigation.install(this, layout, scrollPane);
        setFocusTraversable(true);
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                panel.discardChanges();
                onBack.run();
                event.consume();
            }
        });
    }

}
