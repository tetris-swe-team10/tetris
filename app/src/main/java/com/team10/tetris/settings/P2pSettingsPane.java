package com.team10.tetris.settings;

import java.util.Objects;
import java.util.function.Consumer;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * P2P 게임 중 ESC로 여는 설정 창. 게임은 멈추지 않는다(상대와 같은 시간으로 진행해야 하므로).
 * 항목은 {@link SettingsPanel#forP2pGame}처럼 내 화면에만 영향을 주는 것만 있고, 아래에 [게임 계속]·[기권하기]가 있다.
 */
public final class P2pSettingsPane extends StackPane {
    static final double DIALOG_WIDTH = 520;
    private final SettingsPanel panel;
    /** [기권하기]를 누르면 뜨는 「기권하겠습니까?」 확인 층. 떠 있지 않으면 null. */
    private StackPane forfeitConfirm;

    public P2pSettingsPane(
            GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged,
            Runnable onResume,
            Runnable onForfeit) {
        this(settings, onDisplayModeChanged, onResume, onForfeit, "기권하면 상대의 승리로 바로 끝납니다.");
    }

    public P2pSettingsPane(GameSettings settings, Consumer<DisplayMode> onDisplayModeChanged,
            Runnable onResume, Runnable onForfeit, String forfeitNote) {
        com.team10.tetris.ui.AppFonts.apply(this);
        Objects.requireNonNull(onResume);
        Objects.requireNonNull(onForfeit);
        getStyleClass().addAll("settings-root", "p2p-settings-overlay");
        // 앱은 장면 전체에 settings.css를 걸지만, 게임 화면만 따로 띄워도 같은 모양이 되도록 직접 붙인다.
        getStylesheets().add(Objects.requireNonNull(
                P2pSettingsPane.class.getResource("/com/team10/tetris/settings.css")).toExternalForm());
        setPadding(new Insets(16));
        setMinSize(0, 0);

        Label eyebrow = new Label("P2P / SETTINGS");
        eyebrow.getStyleClass().add("settings-eyebrow");
        Label title = new Label("설정");
        title.getStyleClass().add("settings-title");
        Label running = new Label("게임은 멈추지 않고 계속 진행됩니다. 창이 열려 있는 동안에는 블록을 조작할 수 없습니다.");
        running.setId("p2p-settings-running");
        running.getStyleClass().add("p2p-settings-running");
        running.setWrapText(true);
        panel = SettingsPanel.forP2pGame(settings, onDisplayModeChanged);

        Button resumeButton = new Button("게임 계속");
        resumeButton.setId("p2p-resume");
        resumeButton.getStyleClass().add("primary-button");
        resumeButton.setOnAction(event -> onResume.run());
        Button forfeitButton = new Button("기권하기");
        forfeitButton.setId("p2p-forfeit");
        forfeitButton.getStyleClass().add("danger-button");
        forfeitButton.setOnAction(event -> showForfeitConfirm(onForfeit, forfeitButton, forfeitNote));

        HBox actions = panel.createFooter(resumeButton, forfeitButton);

        VBox content = new VBox(10, eyebrow, title, running, panel, actions);
        content.getStyleClass().add("pause-settings-dialog");
        content.setMinWidth(0);
        content.setMinHeight(VBox.USE_PREF_SIZE);
        content.setMaxWidth(Double.MAX_VALUE);

        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.getStyleClass().add("pause-settings-scroll");
        scrollPane.setFitToWidth(true);
        scrollPane.setMinSize(0, 0);
        scrollPane.maxWidthProperty().bind(Bindings.min(DIALOG_WIDTH, widthProperty().multiply(.9)));
        scrollPane.maxHeightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.min(Math.max(0, getHeight() - 40), content.prefHeight(scrollPane.getWidth()) + 4),
                heightProperty(), scrollPane.widthProperty(), content.layoutBoundsProperty()));
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        StackPane.setAlignment(scrollPane, Pos.CENTER);
        getChildren().add(scrollPane);

        SettingsNavigation.install(this, content, scrollPane);
        setFocusTraversable(true);
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                discardChanges();
                onResume.run();
                event.consume();
            }
        });
    }

    public void discardChanges() { panel.discardChanges(); }

    /**
     * 처음에는 [아니요]에 초점이 있어 실수로 Enter를 눌러도 기권하지 않는다. 떠 있는 동안 키는 확인창이 모두 받는다:
     * 방향키·Tab·WASD로 두 버튼 사이 이동, Enter·Space로 선택, ESC는 [아니요]. 닫히면 [기권하기]로 초점을 돌려준다.
     */
    private void showForfeitConfirm(Runnable onForfeit, Button forfeitButton, String forfeitNote) {
        if (forfeitConfirm != null) return;
        Label question = new Label("기권하겠습니까?");
        question.getStyleClass().add("settings-title");
        Label note = new Label(forfeitNote);
        note.getStyleClass().add("settings-help-text");
        Button no = new Button("아니요");
        no.setId("p2p-forfeit-no");
        no.getStyleClass().add("primary-button");
        no.setOnAction(event -> hideForfeitConfirm(forfeitButton));
        Button yes = new Button("예");
        yes.setId("p2p-forfeit-yes");
        yes.getStyleClass().add("danger-button");
        yes.setOnAction(event -> onForfeit.run());
        HBox buttons = new HBox(10, no, yes);
        buttons.setAlignment(Pos.CENTER);
        VBox card = new VBox(12, question, note, buttons);
        card.getStyleClass().add("pause-settings-dialog");
        card.setAlignment(Pos.CENTER);
        card.setPadding(new Insets(20));
        card.setMaxSize(VBox.USE_PREF_SIZE, VBox.USE_PREF_SIZE);
        forfeitConfirm = new StackPane(card);
        forfeitConfirm.setStyle("-fx-background-color: rgba(0,0,0,0.55);");
        forfeitConfirm.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            // isFocused()는 창이 활성일 때만 참이라 장면의 초점 주인으로 판단한다.
            Button focused = getScene() != null && getScene().getFocusOwner() == yes ? yes : no;
            Button other = focused == yes ? no : yes;
            switch (event.getCode()) {
                case LEFT, RIGHT, UP, DOWN, TAB, A, D, W, S -> other.requestFocus();
                case ENTER, SPACE -> focused.fire();
                case ESCAPE -> no.fire();
                default -> { return; }
            }
            event.consume();
        });
        getChildren().add(forfeitConfirm);
        no.requestFocus();
    }

    private void hideForfeitConfirm(Button forfeitButton) {
        getChildren().remove(forfeitConfirm);
        forfeitConfirm = null;
        forfeitButton.requestFocus();
    }
}
