package com.team10.tetris.ui;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.StrokeLineCap;
import javafx.util.Duration;

/**
 * 공격 연출 층. 공격하는 보드에서 받는 보드로 빛줄기가 날아가 부딪히고, 받는 보드가 붉게 번쩍이며 「+줄 수」가 떠오른다.
 * 줄 수가 많을수록 크고 오래간다. 시안 좌표(화면 전체) 위에 겹쳐 쓰는 마우스를 막지 않는 층이며, 호출 한 번이 연출 한 번이다
 * (대기 공격이 보드에 끼워 들어가거나 화면이 다시 그려져도 새로 만들지 않는다).
 */
public final class AttackFx extends Pane {
    static final int FLIGHT_MS = 300;
    static final int IMPACT_MS = 500;
    private static final Color CORE = Color.web("#ffd27a");
    private static final Color TRAIL = Color.web("#ff6a3a");

    private int running;

    public AttackFx() {
        setMouseTransparent(true);
        setPickOnBounds(false);
    }

    /** 진행 중인 연출 수(테스트용). */
    public int running() { return running; }

    /** from 보드에서 to 보드로 {@code lines}줄 공격이 가는 연출을 한 번 시작한다. */
    public void fire(Rectangle2D from, Rectangle2D to, int lines) {
        boolean toRight = to.getMinX() > from.getMinX();
        double x0 = toRight ? from.getMaxX() : from.getMinX();
        double y0 = from.getMinY() + from.getHeight() / 2;
        double x1 = toRight ? to.getMinX() : to.getMaxX();
        double y1 = to.getMinY() + to.getHeight() / 2;
        double strength = Math.min(1.0, Math.max(1, lines) / 4.0);

        Circle head = new Circle(5 + 6 * strength, CORE);
        head.setEffect(new DropShadow(14 + 10 * strength, TRAIL));
        Line trail = new Line(x0, y0, x0, y0);
        trail.setStroke(TRAIL);
        trail.setOpacity(0.75);
        trail.setStrokeWidth(3 + 5 * strength);
        trail.setStrokeLineCap(StrokeLineCap.ROUND);
        getChildren().addAll(trail, head);
        running++;

        DoubleProperty progress = new SimpleDoubleProperty();
        progress.addListener((observable, before, value) -> {
            double v = value.doubleValue(), tail = Math.max(0, v - 0.35);
            head.setCenterX(x0 + (x1 - x0) * v);
            head.setCenterY(y0 + (y1 - y0) * v - 36 * Math.sin(Math.PI * v));
            trail.setStartX(x0 + (x1 - x0) * tail);
            trail.setStartY(y0 + (y1 - y0) * tail - 36 * Math.sin(Math.PI * tail));
            trail.setEndX(head.getCenterX());
            trail.setEndY(head.getCenterY());
        });
        Timeline flight = new Timeline(new KeyFrame(Duration.ZERO, new KeyValue(progress, 0)),
                new KeyFrame(Duration.millis(FLIGHT_MS), new KeyValue(progress, 1, Interpolator.EASE_IN)));
        flight.setOnFinished(event -> {
            getChildren().removeAll(trail, head);
            impact(to, lines, strength);
        });
        flight.play();
    }

    private void impact(Rectangle2D to, int lines, double strength) {
        Region flash = new Region();
        flash.setMouseTransparent(true);
        flash.relocate(to.getMinX(), to.getMinY());
        flash.setPrefSize(to.getWidth(), to.getHeight());
        flash.setStyle("-fx-background-color: rgba(255, 70, 40, " + (0.18 + 0.2 * strength) + ");"
                + " -fx-border-color: #ff5a3a; -fx-border-width: " + (3 + 2 * strength) + ";");
        Label plus = new Label("+" + lines);
        plus.setMouseTransparent(true);
        plus.setAlignment(Pos.CENTER);
        plus.setPrefWidth(to.getWidth());
        plus.relocate(to.getMinX(), to.getMinY() + 24);
        plus.setStyle("-fx-text-fill: #ffd27a; -fx-font-weight: bold; -fx-font-size: " + (28 + 14 * strength) + "px;"
                + " -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.9), 6, 0.6, 0, 2);");
        getChildren().addAll(flash, plus);

        int ms = IMPACT_MS + (int) (300 * strength);
        FadeTransition fade = new FadeTransition(Duration.millis(ms), flash);
        fade.setFromValue(1);
        fade.setToValue(0);
        TranslateTransition rise = new TranslateTransition(Duration.millis(ms), plus);
        rise.setByY(-30);
        FadeTransition plusFade = new FadeTransition(Duration.millis(ms), plus);
        plusFade.setFromValue(1);
        plusFade.setToValue(0);
        plusFade.setInterpolator(Interpolator.EASE_IN);
        plusFade.setOnFinished(event -> {
            getChildren().removeAll(flash, plus);
            running--;
        });
        fade.play();
        rise.play();
        plusFade.play();
    }
}
