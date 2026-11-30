package com.team10.tetris.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import com.team10.tetris.game.versus.AiLevel;
import com.team10.tetris.ui.AppFonts;

import javafx.css.PseudoClass;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;

/**
 * AI 대전 난이도 선택 카드(Final v2 J2, 456×244). 시작 화면 위에 어두운 막과 함께 뜬다.
 * 난이도(Easy/Normal/Hard)를 고르고 [대전 시작]을 누르면 고른 난이도를 넘기고, [취소]·ESC는 닫기만 한다.
 * 좌우(또는 A/D) 키로 난이도를 바꾸고 Enter·Space는 포커스가 있는 버튼을 누른다.
 */
final class AiLevelDialog extends Pane {
    static final double WIDTH = 456, HEIGHT = 244;
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

    private final List<Button> levelButtons = new ArrayList<>();
    private final Label description = new Label();
    private final Button start = new Button("대전 시작");
    private AiLevel selected = AiLevel.NORMAL;

    AiLevelDialog(Consumer<AiLevel> onStart, Runnable onCancel) {
        Objects.requireNonNull(onStart);
        Objects.requireNonNull(onCancel);
        getStyleClass().add("ai-dialog");
        setMinSize(WIDTH, HEIGHT);
        setPrefSize(WIDTH, HEIGHT);
        setMaxSize(WIDTH, HEIGHT);

        Label eyebrow = label("AI VERSUS", "ai-eyebrow", 24, 21);
        Label title = label("AI 대전", "ai-title", 24, 46);
        title.setStyle("-fx-font-family: '" + AppFonts.DISPLAY_FAMILY + "';");
        Label sub = label("플레이어 1은 나, 플레이어 2는 AI입니다.", "ai-sub", 24, 87);
        getChildren().addAll(eyebrow, title, sub);

        AiLevel[] levels = AiLevel.values();
        for (int i = 0; i < levels.length; i++) {
            AiLevel level = levels[i];
            Button button = new Button(level.toString());
            button.getStyleClass().add("ai-level");
            button.setStyle("-fx-font-family: '" + AppFonts.DISPLAY_FAMILY + "';");
            place(button, 24 + 134 * i, 113, 126, 38);
            button.setOnAction(event -> select(level));
            levelButtons.add(button);
            getChildren().add(button);
        }
        description.getStyleClass().add("ai-description");
        description.relocate(24, 161);
        getChildren().add(description);

        Button cancel = new Button("취소");
        cancel.getStyleClass().add("ai-action");
        cancel.setStyle("-fx-font-family: '" + AppFonts.DISPLAY_FAMILY + "';");
        place(cancel, 212, 185, 96, 38);
        cancel.setOnAction(event -> onCancel.run());
        start.getStyleClass().addAll("ai-action", "ai-primary");
        start.setStyle("-fx-font-family: '" + AppFonts.DISPLAY_FAMILY + "';");
        place(start, 316, 185, 120, 38);
        start.setOnAction(event -> onStart.accept(selected));
        getChildren().addAll(cancel, start);

        // 카드 안의 키는 시작 화면의 메뉴 이동으로 새지 않게 여기서 먼저 처리한다.
        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            KeyCode code = event.getCode();
            if (code == KeyCode.ESCAPE) {
                onCancel.run();
                event.consume();
            } else if (code == KeyCode.LEFT || code == KeyCode.A) {
                move(-1);
                event.consume();
            } else if (code == KeyCode.RIGHT || code == KeyCode.D) {
                move(1);
                event.consume();
            }
        });
        select(AiLevel.NORMAL);
    }

    /** 처음 포커스는 [대전 시작]에 둔다. */
    void focusStart() {
        start.requestFocus();
    }

    AiLevel selectedLevel() {
        return selected;
    }

    private void move(int delta) {
        AiLevel[] levels = AiLevel.values();
        select(levels[Math.floorMod(selected.ordinal() + delta, levels.length)]);
    }

    private void select(AiLevel level) {
        selected = level;
        for (int i = 0; i < levelButtons.size(); i++) {
            levelButtons.get(i).pseudoClassStateChanged(SELECTED, AiLevel.values()[i] == level);
        }
        description.setText(switch (level) {
            case EASY -> "Easy · 느리게 두고 실수가 잦습니다.";
            case NORMAL -> "Normal · 기본 속도로 대전합니다.";
            case HARD -> "Hard · 빠르고 실수가 거의 없습니다.";
        });
    }

    private static Label label(String text, String styleClass, double x, double y) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        label.relocate(x, y);
        return label;
    }

    private static void place(Button button, double x, double y, double width, double height) {
        button.setMinSize(width, height);
        button.setPrefSize(width, height);
        button.setMaxSize(width, height);
        button.relocate(x, y);
    }
}
