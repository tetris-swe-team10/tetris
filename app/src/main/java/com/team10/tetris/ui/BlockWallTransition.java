package com.team10.tetris.ui;

import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.util.Duration;

/** 1인 게임 진입 시 돌 블록으로 화면을 덮었다가 걷어낸다. */
public final class BlockWallTransition extends Pane {
    private static final double COVERED = 0.55;
    private final Canvas canvas = new Canvas();
    private final Transition animation;

    public BlockWallTransition(Runnable onCovered, Runnable onFinished) {
        setId("solo-block-wall-transition");
        setFocusTraversable(true);
        setPickOnBounds(true);
        getChildren().add(canvas);
        canvas.widthProperty().bind(widthProperty());
        canvas.heightProperty().bind(heightProperty());
        addEventFilter(KeyEvent.ANY, KeyEvent::consume);

        animation = new Transition() {
            private boolean covered;
            {
                setCycleDuration(Duration.millis(900));
                setInterpolator(Interpolator.LINEAR);
            }

            @Override
            protected void interpolate(double progress) {
                draw(progress);
                if (!covered && progress >= COVERED) {
                    covered = true;
                    onCovered.run();
                }
            }
        };
        animation.setOnFinished(event -> onFinished.run());
        sceneProperty().addListener((observable, previous, current) -> {
            if (current == null) animation.stop();
        });
    }

    public void play() {
        requestFocus();
        animation.play();
    }

    private void draw(double progress) {
        var gc = canvas.getGraphicsContext2D();
        double width = canvas.getWidth();
        double height = canvas.getHeight();
        gc.clearRect(0, 0, width, height);
        gc.setImageSmoothing(false);

        int columns = Math.max(1, (int) Math.ceil(width / 54));
        double tile = Math.max(1, width / columns);
        int rows = (int) Math.ceil(height / tile);
        for (int row = 0; row < rows; row++) {
            double y = height - (row + 1) * tile;
            for (int col = 0; col < columns; col++) {
                double x = col * tile;
                if (progress < COVERED) {
                    double delay = 0.38 * row / rows + 0.065 * ((col * 7 + row * 3) % 11) / 10;
                    double arrive = Math.clamp((progress - delay) / 0.09, 0, 1);
                    if (arrive > 0) {
                        gc.drawImage(BlockArtwork.GARBAGE, x, y - tile * 1.8 * Math.pow(1 - arrive, 2), tile + 0.5, tile + 0.5);
                    }
                } else {
                    double release = ((row * 13 + col * 7) % 17) / 145.0;
                    double fall = Math.clamp((progress - COVERED - release) / (1 - COVERED - release), 0, 1);
                    double direction = col < columns * 0.5 ? -1 : 1;
                    gc.save();
                    gc.translate(x + tile / 2 + direction * fall * tile * 2.5,
                            y + tile / 2 - fall * tile * 1.5 + fall * fall * height * 0.72);
                    gc.rotate(direction * fall * (50 + (row + col) % 4 * 25));
                    gc.setGlobalAlpha(1 - fall * fall);
                    gc.drawImage(BlockArtwork.GARBAGE, -tile / 2, -tile / 2, tile + 0.5, tile + 0.5);
                    gc.restore();
                }
            }
        }
    }
}
