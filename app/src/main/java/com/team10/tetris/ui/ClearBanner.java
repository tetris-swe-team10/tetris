package com.team10.tetris.ui;

import javafx.animation.FadeTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.util.Duration;

/** 시연용 현대 규칙(T-스핀·백투백·콤보) 표시. 새 알림이 오면 보드 위에 잠깐 띄우고 서서히 사라진다. */
public final class ClearBanner extends Label {
    private final FadeTransition fade = new FadeTransition(Duration.millis(900), this);
    private int seenSeq;

    public ClearBanner(double x, double y, double width) {
        setMouseTransparent(true);
        setOpacity(0);
        setWrapText(true);
        setAlignment(Pos.CENTER);
        setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        setPrefWidth(width); setMinWidth(width); setMaxWidth(width);
        setStyle("-fx-font-family: 'Black Han Sans'; -fx-font-size: 22px; -fx-text-fill: #f2c46a;"
                + " -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.9), 6, 0.6, 0, 2);");
        getStyleClass().add("clear-banner");
        fade.setFromValue(1);
        fade.setToValue(0);
        fade.setDelay(Duration.millis(900));
        relocate(x, y);
    }

    /** seq가 바뀌고 글이 있으면 새로 보여 준다. 같은 seq면 아무것도 하지 않는다. */
    public void update(int seq, String text) {
        if (seq == seenSeq) return;
        seenSeq = seq;
        if (text == null || text.isEmpty()) return;
        setText(text);
        fade.stop();
        setOpacity(1);
        fade.playFromStart();
    }
}
