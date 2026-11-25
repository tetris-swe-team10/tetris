package com.team10.tetris.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.input.VersusKeyBindings;

import javafx.event.ActionEvent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** 2인 대전 키 설정 창. 적용하면 파일에 저장하고 새 키를 돌려준다. */
public final class VersusKeyDialog {
    private VersusKeyDialog() {}

    public static Optional<VersusKeyBindings> show(Window owner, VersusKeyBindings current, Path file) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("2인 키 설정");
        VBox rows = new VBox(6);
        Label error = new Label("변경 버튼을 누른 뒤 새 키를 입력하세요. ESC는 일시정지용입니다.");
        rows.getChildren().add(error);
        final VersusKeyBindings[] draft = {current};
        final VersusKeyBindings[] saved = {null};
        for (PlayerSide p : PlayerSide.values()) for (GameCommand c : GameCommand.values()) {
            var input = new VersusKeyBindings.Input(p, c);
            Button button = new Button(draft[0].keyFor(input).getName());
            button.setOnAction(e -> {
                button.setText("키 입력…");
                button.setOnKeyPressed(event -> {
                    event.consume();
                    try {
                        draft[0] = draft[0].with(input, event.getCode());
                        button.setText(event.getCode().getName());
                        button.setOnKeyPressed(null);
                        error.setText("");
                    } catch (IllegalArgumentException ex) { error.setText(ex.getMessage()); }
                });
                button.requestFocus();
            });
            rows.getChildren().add(new HBox(8, new Label((p.ordinal() + 1) + "P " + VersusKeyBindings.label(c)), button));
        }
        dialog.getDialogPane().setContent(rows);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, e -> {
            try { draft[0].save(file); saved[0] = draft[0]; }
            catch (IOException ex) { error.setText("저장 실패: " + ex.getMessage()); e.consume(); }
        });
        dialog.showAndWait();
        return Optional.ofNullable(saved[0]);
    }
}
