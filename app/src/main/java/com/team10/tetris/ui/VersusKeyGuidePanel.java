package com.team10.tetris.ui;

import java.util.Objects;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.input.VersusKeyBindings;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

/** 같은 PC 대전 시작 전에 보여 주는 조작키 안내 창의 내용. 키보드 그림, 키 목록, 버튼으로 이루어진다. */
public final class VersusKeyGuidePanel extends VBox {
    private final KeyboardGuide keyboard = new KeyboardGuide();
    private final HBox legend = new HBox(48);
    private final Button configure = new Button("키 설정");
    private final Button start = new Button("시작");
    private final Button cancel = new Button("취소");

    public VersusKeyGuidePanel(VersusKeyBindings keys) {
        super(14);
        AppFonts.apply(this);
        getStyleClass().addAll("local-versus", "versus-guide");
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/com/team10/tetris/local-versus.css")).toExternalForm());
        setAlignment(Pos.CENTER);
        setPadding(new Insets(22, 28, 22, 28));
        Label title = new Label("같은 PC 대전 · 조작키");
        title.getStyleClass().add("versus-guide-title");
        legend.setAlignment(Pos.CENTER);
        HBox buttons = new HBox(12, configure, start, cancel);
        buttons.setAlignment(Pos.CENTER);
        getChildren().addAll(title, keyboard, legend, buttons);
        setKeys(keys);
    }

    /** 키가 바뀐 뒤 그림과 목록을 새로 그린다. */
    public void setKeys(VersusKeyBindings keys) {
        keyboard.draw(keys);
        legend.getChildren().setAll(column(keys, PlayerSide.PLAYER1, KeyboardGuide.PLAYER1),
                column(keys, PlayerSide.PLAYER2, KeyboardGuide.PLAYER2));
    }

    private static VBox column(VersusKeyBindings keys, PlayerSide side, Color color) {
        Rectangle swatch = new Rectangle(14, 14, color);
        Label name = new Label("PLAYER " + (side.ordinal() + 1));
        name.getStyleClass().add("versus-guide-player");
        HBox head = new HBox(8, swatch, name);
        head.setAlignment(Pos.CENTER_LEFT);
        VBox column = new VBox(3, head);
        for (GameCommand command : GameCommand.values()) {
            Label label = new Label(VersusKeyBindings.label(command) + "  " + keys.keyFor(new VersusKeyBindings.Input(side, command)).getName());
            column.getChildren().add(label);
        }
        return column;
    }

    public void setOnConfigure(Runnable action) { configure.setOnAction(e -> action.run()); }
    public void setOnStart(Runnable action) { start.setOnAction(e -> action.run()); }
    public void setOnCancel(Runnable action) { cancel.setOnAction(e -> action.run()); }
    public Button startButton() { return start; }
}
