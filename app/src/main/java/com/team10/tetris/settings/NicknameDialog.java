package com.team10.tetris.settings;

import com.team10.tetris.profile.Nickname;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** 닉네임을 바꾸는 창. 규칙({@link Nickname})에 맞지 않으면 「적용」이 비활성이며, 적용해야 바뀐다. 결과는 정리된 새 이름. */
public final class NicknameDialog extends Dialog<String> {
    private final TextField field = new TextField();

    public NicknameDialog(Window owner, String current) {
        com.team10.tetris.ui.AppFonts.apply(getDialogPane());
        if (owner != null) initOwner(owner);
        setTitle("닉네임 변경");
        getDialogPane().getStylesheets().add(java.util.Objects.requireNonNull(
                getClass().getResource("/com/team10/tetris/dialog.css")).toExternalForm());
        getDialogPane().getStyleClass().add("tetris-dialog");
        getDialogPane().getStylesheets().add(java.util.Objects.requireNonNull(
                getClass().getResource("/com/team10/tetris/game-screen.css")).toExternalForm());
        Label title = new Label("닉네임 변경");
        title.getStyleClass().add("v13-modal-title-small");
        Label caption = new Label("NICKNAME");
        caption.getStyleClass().add("v13-modal-eyebrow");
        Label rule = new Label("1~" + Nickname.MAX_LENGTH + "자. 대전 상대에게 보이는 이름입니다.");
        rule.getStyleClass().add("v13-dim");
        rule.setWrapText(true);
        field.setId("nickname-field");
        field.getStyleClass().add("v13-input");
        field.setText(current);
        field.setPrefHeight(40);
        field.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().length() > Nickname.MAX_LENGTH ? null : change));
        VBox content = new VBox(12, title, caption, field, rule);
        content.setPrefWidth(380);
        content.setStyle("-fx-padding: 20;");
        com.team10.tetris.ui.GameView.applyV13Fonts(content);
        getDialogPane().setContent(content);
        ButtonType apply = new ButtonType("적용", ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(apply, ButtonType.CANCEL);
        getDialogPane().setId("nickname-dialog");
        Button applyButton = (Button) getDialogPane().lookupButton(apply);
        applyButton.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> !Nickname.isValid(field.getText()), field.textProperty()));
        setResultConverter(type -> type == apply ? Nickname.clean(field.getText()) : null);
        setOnShown(event -> Platform.runLater(() -> { field.requestFocus(); field.selectAll(); }));
    }

    TextField field() { return field; }
}
