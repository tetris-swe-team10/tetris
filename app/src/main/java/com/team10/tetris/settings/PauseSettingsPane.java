package com.team10.tetris.settings;

import java.util.Objects;
import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 게임 화면 위에 표시되는 일시정지 설정 창.
 * 창이 세로(너비 &lt; 높이)면 Final v2 I-P20(640×900) 모양: 가로 폭을 꽉 채우고, 행마다 설명을 보이며,
 * 아래 버튼을 [게임 계속][시작 화면] … [설정 초기화][설정 저장] 한 줄로 둔다.
 */
public final class PauseSettingsPane extends StackPane {
    private static final javafx.css.PseudoClass PORTRAIT = javafx.css.PseudoClass.getPseudoClass("portrait");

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
        VBox titleBox = new VBox(2, eyebrow, title);
        HBox header = new HBox(12, titleBox, spacer, description);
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
        scrollPane.maxWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                () -> getWidth() < getHeight() ? getWidth() - 16 : Math.min(660, getWidth() * .9),
                widthProperty(), heightProperty()));
        scrollPane.maxHeightProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                () -> Math.min(Math.max(0, getHeight() - 40), content.prefHeight(scrollPane.getWidth()) + 4),
                heightProperty(), scrollPane.widthProperty(), content.layoutBoundsProperty()));
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        StackPane.setAlignment(scrollPane, Pos.CENTER);
        getChildren().add(scrollPane);

        // 세로 창(I-P20): 행 설명을 보이고, 제목 아래에 안내 글, 아래 버튼 한 줄.
        Label status = (Label) actions.lookup("#settings-save-status");
        Button saveButton = (Button) actions.lookup("#save-settings");
        Button resetButton = (Button) actions.lookup("#reset-settings");
        boolean[] shaped = {false, false}; // {한 번 배치했는가, 지금 세로인가}
        // demo-main은 행이 더 많아(음량 3개·닉네임) 세로 창에 행 설명까지 넣으면 아래 버튼이 화면 밖으로 밀린다: 세로에서는 행 설명을 접는다.
        java.util.function.Consumer<Boolean> foldDescriptions = fold -> {
            for (Node rowDescription : panel.lookupAll(".settings-description")) {
                rowDescription.setVisible(!fold);
                rowDescription.setManaged(!fold);
            }
        };
        panel.getChildren().addListener((javafx.collections.ListChangeListener<Node>) change ->
                javafx.application.Platform.runLater(() -> foldDescriptions.accept(shaped[1])));
        javafx.beans.value.ChangeListener<Number> reshape = (observable, before, after) -> {
            boolean portrait = getWidth() > 0 && getWidth() < getHeight();
            if (shaped[0] && shaped[1] == portrait) return;
            shaped[0] = true;
            shaped[1] = portrait;
            pseudoClassStateChanged(PORTRAIT, portrait);
            foldDescriptions.accept(portrait);
            setPadding(portrait ? new Insets(8) : new Insets(16));
            header.getChildren().clear();
            content.getChildren().remove(status);
            if (portrait) {
                titleBox.getChildren().setAll(eyebrow, title, description);
                description.setPadding(new Insets(8, 0, 0, 0));
                header.getChildren().add(titleBox);
                actions.getChildren().setAll(resumeButton, mainMenuButton, resetButton, saveButton);
                content.getChildren().add(content.getChildren().indexOf(actions), status);
                status.setAlignment(Pos.CENTER_LEFT);
                status.setMaxWidth(Double.MAX_VALUE);
                // 세로 창은 폭이 약 400px까지 줄어든다: 고정 너비 대신 한 줄을 나눠 쓰되, 글자보다 작아지지는 않는다(잘림 방지).
                for (Button button : new Button[] {resumeButton, mainMenuButton, resetButton, saveButton}) {
                    button.setMinSize(Region.USE_PREF_SIZE, 38);
                    button.setPrefSize(Region.USE_COMPUTED_SIZE, 38);
                    button.setMaxSize(Double.MAX_VALUE, 38);
                    HBox.setHgrow(button, Priority.ALWAYS);
                }
            } else {
                titleBox.getChildren().setAll(eyebrow, title);
                description.setPadding(Insets.EMPTY);
                header.getChildren().addAll(titleBox, spacer, description);
                actions.getChildren().setAll(resumeButton, mainMenuButton, status, resetButton, saveButton);
                for (Button button : new Button[] {resumeButton, mainMenuButton, resetButton, saveButton}) {
                    HBox.setHgrow(button, null);
                    button.setMinSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE);
                    button.setPrefSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE);
                    button.setMaxSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE);
                }
            }
        };
        widthProperty().addListener(reshape);
        heightProperty().addListener(reshape);

        com.team10.tetris.ui.GameView.applyV13Fonts(content);
        SettingsNavigation.install(this, content, scrollPane);
        setFocusTraversable(true);
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                panel.discardChanges();
                onResume.run();
                event.consume();
            }
        });
    }
}
