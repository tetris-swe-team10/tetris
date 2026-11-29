package com.team10.tetris.settings;

import java.util.Objects;
import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** 시작 메뉴에서 진입하는 전체 페이지 설정 화면. */
public final class SettingsScreen extends BorderPane {
    public SettingsScreen(
            GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged,
            Runnable onScoreReset,
            Runnable onBack) {
        com.team10.tetris.ui.AppFonts.apply(this);
        Objects.requireNonNull(onBack);
        getStyleClass().addAll("settings-root", "settings-screen");

        Label eyebrow = new Label("SETTINGS");
        eyebrow.getStyleClass().add("settings-eyebrow");
        Label title = new Label("설정");
        title.getStyleClass().add("settings-title");
        Label description = new Label("↑ ↓ 항목 이동 · ← → 옵션 이동 · Enter 선택/확정 · ESC 뒤로");
        description.getStyleClass().add("settings-description");
        description.setWrapText(true);

        SettingsPanel panel = new SettingsPanel(
                settings,
                onDisplayModeChanged,
                onScoreReset,
                null);

        Button backButton = new Button("시작 화면으로");
        backButton.getStyleClass().add("primary-button");
        backButton.setMaxWidth(220);
        backButton.setOnAction(event -> onBack.run());

        VBox previewCard = createSideCard(settings);
        GridPane body = new GridPane();
        body.setHgap(20);
        body.setVgap(16);
        body.add(panel, 0, 0);
        body.add(previewCard, 1, 0);
        GridPane.setHgrow(panel, Priority.ALWAYS);
        GridPane.setFillHeight(previewCard, false);
        GridPane.setValignment(previewCard, javafx.geometry.VPos.TOP);
        widthProperty().addListener((observable, before, width) -> {
            boolean stacked = width.doubleValue() < 850;
            GridPane.setColumnIndex(previewCard, stacked ? 0 : 1);
            GridPane.setRowIndex(previewCard, stacked ? 1 : 0);
        });
        VBox content = new VBox(10, eyebrow, title, description, body, panel.createFooter(backButton));
        content.getStyleClass().add("settings-content");
        content.setAlignment(Pos.TOP_CENTER);
        content.setMinWidth(0);
        content.setMinHeight(VBox.USE_PREF_SIZE);
        content.maxWidthProperty().bind(javafx.beans.binding.Bindings.min(1100, widthProperty().multiply(.96)));
        content.setMaxHeight(VBox.USE_PREF_SIZE);
        content.setPadding(new Insets(24, 24, 32, 24));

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
        // V13 진격풍 배경: 석양 하늘 · 성벽 · 어둡게 가림
        Region sky = new Region();
        sky.getStyleClass().add("game-sky");
        Region wall = new Region();
        wall.getStyleClass().add("game-wall");
        Region dim = new Region();
        dim.getStyleClass().add("game-dim");
        for (Region layer : new Region[] {sky, wall, dim}) layer.setMouseTransparent(true);
        getStylesheets().add(java.util.Objects.requireNonNull(
                SettingsScreen.class.getResource("/com/team10/tetris/game-screen.css")).toExternalForm());
        StackPane layers = new StackPane(sky, wall, dim, scrollPane);
        layers.getStyleClass().add("game-screen"); // 배경 그림 규칙이 이 클래스 아래에 있다
        setCenter(layers);

        com.team10.tetris.ui.GameView.applyV13Fonts(content);
        SettingsNavigation.install(this, centeredContent, scrollPane);
        setFocusTraversable(true);
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                onBack.run();
                event.consume();
            }
        });
    }


    /** 오른쪽 카드: 블록 미리보기(기본·색맹)와 키 안내. 색맹 모드를 바꾸면 선택 표시가 따라간다. */
    private static VBox createSideCard(GameSettings settings) {
        VBox card = new VBox(8);
        card.getStyleClass().add("settings-side");
        card.setMinWidth(360);
        card.setPrefWidth(360);
        card.setMaxWidth(360);
        Label preview = new Label("PREVIEW");
        preview.getStyleClass().add("settings-eyebrow");
        Label blocks = new Label("블록 미리보기");
        blocks.getStyleClass().add("settings-section-title");
        VBox normal = swatchRow("기본", com.team10.tetris.ui.BlockPalette.NORMAL);
        VBox blind = swatchRow("색맹 모드", com.team10.tetris.ui.BlockPalette.COLOR_BLIND);
        Runnable mark = () -> {
            normal.getStyleClass().remove("settings-side-active");
            blind.getStyleClass().remove("settings-side-active");
            (settings.isColorBlindMode() ? blind : normal).getStyleClass().add("settings-side-active");
        };
        mark.run();
        settings.colorBlindModeProperty().addListener((observable, oldValue, newValue) -> mark.run());
        Label note = new Label("색 + 무늬로 구분");
        note.getStyleClass().add("settings-description");
        Label keys = new Label("KEYS");
        keys.getStyleClass().add("settings-eyebrow");
        card.getChildren().addAll(preview, blocks, normal, blind, note, new javafx.scene.control.Separator(), keys,
                keyRow("↑ ↓", "항목 이동"), keyRow("← →", "옵션 이동"), keyRow("Enter", "선택 · 확정"), keyRow("ESC", "돌아가기"));
        return card;
    }

    private static VBox swatchRow(String caption, com.team10.tetris.ui.BlockPalette palette) {
        Label label = new Label(caption);
        label.getStyleClass().add("settings-description");
        javafx.scene.canvas.Canvas canvas = new javafx.scene.canvas.Canvas(7 * 42, 34);
        var gc = canvas.getGraphicsContext2D();
        gc.setImageSmoothing(false);
        com.team10.tetris.game.TetrominoType[] types = {com.team10.tetris.game.TetrominoType.I,
                com.team10.tetris.game.TetrominoType.O, com.team10.tetris.game.TetrominoType.T,
                com.team10.tetris.game.TetrominoType.S, com.team10.tetris.game.TetrominoType.Z,
                com.team10.tetris.game.TetrominoType.J, com.team10.tetris.game.TetrominoType.L};
        for (int i = 0; i < types.length; i++)
            com.team10.tetris.ui.CanvasBoardRenderer.drawSwatch(gc, i * 42, 0, 34, palette, types[i]);
        VBox box = new VBox(4, label, canvas);
        box.setPadding(new Insets(6));
        return box;
    }

    private static HBox keyRow(String key, String text) {
        Label cap = new Label(key);
        cap.getStyleClass().add("settings-keycap");
        Label name = new Label(text);
        name.getStyleClass().add("settings-description");
        HBox row = new HBox(10, cap, name);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }
}
