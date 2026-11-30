package com.team10.tetris.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/**
 * V13 시안의 가운데 창(일시정지 메뉴 1-2, 현재 결과 4-1). 1180×750 시안 좌표의 한 층으로 쓴다.
 * 키 입력은 화면(GameView)이 {@link #move}, {@link #activate}로 넘긴다.
 */
final class V13Modal extends Pane {
    private final List<Button> buttons = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private int selected;

    private V13Modal() {
        getStyleClass().add("v13-modal-layer");
        setPrefSize(GameView.V13_WIDTH, GameView.V13_HEIGHT);
        setMinSize(GameView.V13_WIDTH, GameView.V13_HEIGHT);
        setMaxSize(GameView.V13_WIDTH, GameView.V13_HEIGHT);
        Region dim = new Region();
        dim.getStyleClass().add("v13-modal-dim");
        dim.setPrefSize(GameView.V13_WIDTH, GameView.V13_HEIGHT);
        getChildren().add(dim);
    }

    /** 일시정지 메뉴: 게임 계속 · 설정 · 시작 화면. 첫 항목이 처음 선택돼 있다. */
    static V13Modal pause(Runnable resume, Runnable settings, Runnable home, String controls) {
        V13Modal modal = new V13Modal();
        Pane card = modal.card();
        Label title = centered("일시정지", "v13-modal-title", 52, 73);
        title.getStyleClass().add("solo-pause-title");
        card.getChildren().addAll(centered("PAUSE / SETTINGS", "v13-modal-eyebrow", 30, 16), title);
        String[] names = {"게임 계속", "설정", "시작 화면"};
        Runnable[] run = {resume, settings, home};
        for (int i = 0; i < names.length; i++) modal.button(card, names[i], 134 + 61 * i, run[i]);
        Label keys = centered(controls, "v13-modal-hint", 316, 65);
        keys.setPrefWidth(324);
        keys.relocate(38, 316);
        keys.setWrapText(true);
        keys.setId("solo-key-guide");
        Label hint = centered("↑ ↓ 항목 이동 · Enter 선택/확정 · ESC 복귀", "v13-modal-hint", 388, 31);
        card.getChildren().addAll(keys, hint);
        modal.select(0);
        return modal;
    }

    /** 현재 결과: 점수·줄 수와 확인. 닫으면 멈췄던 게임이 이어진다. */
    static V13Modal result(int score, int lines, Runnable close) {
        V13Modal modal = new V13Modal();
        Pane card = modal.card();
        card.getChildren().addAll(centered("CURRENT RESULT", "v13-modal-eyebrow", 30, 16),
                centered("현재 게임 기록", "v13-modal-title-small", 52, 58),
                row("SCORE", String.format("%06d", score), 140), row("LINES", String.format("%02d", lines), 236));
        modal.button(card, "확인", 340, close);
        card.getChildren().add(centered("Enter 확인 · 닫으면 멈췄던 게임이 이어져요", "v13-modal-hint", 404, 15));
        modal.select(0);
        return modal;
    }

    void move(int delta) {
        select(Math.floorMod(selected + delta, buttons.size()));
    }

    void activate() {
        actions.get(selected).run();
    }

    /** 창 크기가 시안(1180×750)과 다를 때(세로 모드) 어둡게 가림과 카드를 새 크기 가운데로 옮긴다. */
    void fit(double width, double height) {
        setPrefSize(width, height);
        setMinSize(width, height);
        setMaxSize(width, height);
        if (getChildren().get(0) instanceof Region dim) dim.setPrefSize(width, height);
        if (getChildren().size() > 1) getChildren().get(1).relocate((width - 400) / 2, (height - 440) / 2);
    }

    int selectedIndex() { return selected; }
    List<Button> buttons() { return buttons; }

    private void select(int index) {
        selected = index;
        for (int i = 0; i < buttons.size(); i++) {
            var classes = buttons.get(i).getStyleClass();
            classes.remove("v13-modal-selected");
            if (i == index) classes.add("v13-modal-selected");
            // 선택된 항목에는 ▶ 표시를 붙인다.
            String name = buttons.get(i).getText().replace("▶ ", "");
            buttons.get(i).setText(i == index ? "▶ " + name : name);
        }
    }

    private Pane card() {
        Pane card = new Pane();
        card.getStyleClass().add("v13-modal-card");
        card.setPrefSize(400, 440);
        card.setMinSize(400, 440);
        card.setMaxSize(400, 440);
        card.relocate(390, 150);
        Region highlight = new Region();
        highlight.getStyleClass().add("v13-highlight");
        highlight.setPrefSize(396, 1);
        highlight.relocate(2, 2);
        card.getChildren().add(highlight);
        double[][] rivets = {{8, 8}, {388, 8}, {8, 428}, {388, 428}};
        for (double[] at : rivets) {
            Region rivet = new Region();
            rivet.getStyleClass().add("v13-rivet");
            rivet.setPrefSize(4, 4);
            rivet.relocate(at[0], at[1]);
            card.getChildren().add(rivet);
        }
        getChildren().add(card);
        return card;
    }

    private void button(Pane card, String text, double y, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().add("v13-modal-button");
        button.setFocusTraversable(false);
        button.setPrefSize(300, 54);
        button.setMinSize(300, 54);
        button.setMaxSize(300, 54);
        button.relocate(50, y);
        int index = buttons.size();
        button.setOnAction(event -> action.run());
        button.setOnMouseEntered(event -> select(index));
        buttons.add(button);
        actions.add(action);
        card.getChildren().add(button);
    }

    private static Label centered(String text, String styleClass, double y, double height) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        label.setPrefSize(400, height);
        label.setMinSize(400, height);
        label.setMaxSize(400, height);
        label.setAlignment(Pos.CENTER);
        label.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        label.setWrapText(true);
        label.relocate(0, y);
        return label;
    }

    private static Pane row(String caption, String value, double y) {
        Pane row = new Pane();
        row.getStyleClass().add("v13-panel");
        row.setPrefSize(300, 84);
        row.setMinSize(300, 84);
        row.setMaxSize(300, 84);
        row.relocate(50, y);
        Label name = new Label(caption);
        name.getStyleClass().add("v13-cap");
        name.relocate(20, 14);
        Label number = new Label(value);
        number.getStyleClass().add("v13-modal-num");
        number.relocate(20, 32);
        row.getChildren().addAll(name, number);
        return row;
    }
}
