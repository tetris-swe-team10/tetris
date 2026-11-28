package com.team10.tetris.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * V13 시안의 작은 확인 창(3-3 점수 초기화 확인, 5-3 초기화 완료). 1180×750 시안 좌표의 가운데 카드(460×290)이며
 * {@link #overlay()}가 돌려주는 층을 화면 위에 올려 쓴다. 키 입력은 쓰는 쪽이 {@link #handleKey}로 넘긴다.
 */
public final class V13Dialog extends Pane {
    private final List<Button> buttons = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final String[] names;
    private final Runnable onEscape;
    private int selected;

    private V13Dialog(String title, String message, String[] names, Runnable[] actions, Runnable onEscape) {
        this.names = names;
        this.onEscape = onEscape;
        setPrefSize(GameView.V13_WIDTH, GameView.V13_HEIGHT);
        setMinSize(GameView.V13_WIDTH, GameView.V13_HEIGHT);
        setMaxSize(GameView.V13_WIDTH, GameView.V13_HEIGHT);

        Pane card = new Pane();
        card.getStyleClass().add("v13-modal-card");
        card.setPrefSize(460, 290);
        card.setMinSize(460, 290);
        card.setMaxSize(460, 290);
        card.relocate(360, 230);
        Region highlight = new Region();
        highlight.getStyleClass().add("v13-highlight");
        highlight.setPrefSize(456, 1);
        highlight.relocate(2, 2);
        card.getChildren().add(highlight);
        for (double[] at : new double[][] {{8, 8}, {448, 8}, {8, 278}, {448, 278}}) {
            Region rivet = new Region();
            rivet.getStyleClass().add("v13-rivet");
            rivet.setPrefSize(4, 4);
            rivet.relocate(at[0], at[1]);
            card.getChildren().add(rivet);
        }
        card.getChildren().addAll(centered(title, "v13-modal-title-small", 30, 48),
                centered(message, "v13-modal-hint", 96, 60));
        card.getChildren().get(card.getChildren().size() - 1).getStyleClass().add("fs-14");

        double width = names.length == 1 ? 200 : 180;
        double[] xs = names.length == 1 ? new double[] {130} : new double[] {40, 240};
        for (int i = 0; i < names.length; i++) {
            Button button = new Button(names[i]);
            button.getStyleClass().add("v13-modal-button");
            button.setFocusTraversable(false);
            button.setPrefSize(width, 50);
            button.setMinSize(width, 50);
            button.setMaxSize(width, 50);
            button.relocate(xs[i], 200);
            int index = i;
            button.setOnAction(event -> actions[index].run());
            button.setOnMouseEntered(event -> select(index));
            this.buttons.add(button);
            this.actions.add(actions[i]);
            card.getChildren().add(button);
        }
        getChildren().add(card);
        select(0);
    }

    /** 취소·확인 두 버튼. 처음에는 취소가 선택돼 있어 실수로 Enter를 눌러도 지워지지 않는다. */
    public static V13Dialog confirm(String title, String message, String cancel, String ok, Runnable onCancel,
            Runnable onOk) {
        return new V13Dialog(title, message, new String[] {cancel, ok}, new Runnable[] {onCancel, onOk}, onCancel);
    }

    /** 확인 한 버튼. */
    public static V13Dialog notice(String title, String message, String ok, Runnable onOk) {
        return new V13Dialog(title, message, new String[] {ok}, new Runnable[] {onOk}, onOk);
    }

    /** 어두운 바탕(클릭을 막음)과 시안 크기에 맞춰 늘어나는 카드를 겹친 층. */
    public Node overlay() {
        Region dim = new Region();
        dim.getStyleClass().add("v13-modal-dim");
        DesignStage stage = new DesignStage(GameView.V13_WIDTH, GameView.V13_HEIGHT);
        stage.layer(this);
        GameView.applyV13Fonts(this);
        StackPane overlay = new StackPane(dim, stage);
        overlay.getStylesheets().add(java.util.Objects.requireNonNull(
                V13Dialog.class.getResource("/com/team10/tetris/game-screen.css")).toExternalForm());
        AppFonts.apply(overlay);
        return overlay;
    }

    /** ←→ ↑↓로 버튼 이동, Enter·Space로 선택, ESC는 취소(한 버튼이면 확인). 처리했으면 true. */
    public boolean handleKey(KeyCode code) {
        switch (code) {
            case LEFT, UP, A, W -> select(Math.floorMod(selected - 1, buttons.size()));
            case RIGHT, DOWN, D, S -> select(Math.floorMod(selected + 1, buttons.size()));
            case ENTER, SPACE -> actions.get(selected).run();
            case ESCAPE -> onEscape.run();
            default -> { return false; }
        }
        return true;
    }

    public List<Button> buttons() { return buttons; }

    private void select(int index) {
        selected = index;
        for (int i = 0; i < buttons.size(); i++) {
            var classes = buttons.get(i).getStyleClass();
            classes.remove("v13-modal-selected");
            if (i == index) classes.add("v13-modal-selected");
            buttons.get(i).setText(i == index ? "▶ " + names[i] : names[i]);
        }
    }

    private static Label centered(String text, String styleClass, double y, double height) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        label.setPrefSize(460, height);
        label.setMinSize(460, height);
        label.setMaxSize(460, height);
        label.setAlignment(Pos.CENTER);
        label.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        label.setWrapText(true);
        label.relocate(0, y);
        return label;
    }
}
