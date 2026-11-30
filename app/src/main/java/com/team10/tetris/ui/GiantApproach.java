package com.team10.tetris.ui;

import com.team10.tetris.game.GameEngine;

import javafx.scene.canvas.Canvas;
import javafx.scene.effect.BlendMode;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Background;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;

/** Final v2, section S. The five layers are the isolated giant artwork from each layout. */
final class GiantApproach extends Pane {
    private static final int STAGES = 5;
    private static final double[] WIDE_X = {762, 734, 679, 598, 480};
    private static final double[] WIDE_Y = {450, 380, 300, 200, 90};
    private static final double[] PORTRAIT_X = {450, 419, 363, 328, 268};
    private static final double[] PORTRAIT_Y = {700, 590, 440, 450, 400};
    private static final int[] HORIZON_COLORS = {0x6b5e4f, 0x80664d, 0x996645, 0xb25c38, 0x994026};
    private static final double[] HORIZON_START = {.62, .50, .36, .18, .35};
    private static final double[] HORIZON_OPACITY = {.45, .55, .65, .75, .75};

    private final Image[] wide = load("wide");
    private final Image[] narrow = load("portrait");
    private final Region horizon = new Region();
    private final ImageView giant = new ImageView();
    private final Canvas wall = new Canvas();
    private final Rectangle clip = new Rectangle();
    private boolean portrait;
    private double rightMargin;
    private int stage = -1;

    GiantApproach() {
        setId("giant-approach");
        setManaged(false);
        setMouseTransparent(true);
        setClip(clip);
        giant.setId("approaching-giant");
        giant.setBlendMode(BlendMode.MULTIPLY);
        getChildren().addAll(giant, wall);
    }

    static int stageFor(int dropIntervalMs) {
        double progress = (GameEngine.INITIAL_DROP_INTERVAL_MS - dropIntervalMs)
                / (double) (GameEngine.INITIAL_DROP_INTERVAL_MS - GameEngine.MIN_DROP_INTERVAL_MS);
        return Math.clamp(1 + (int) (progress * STAGES), 1, STAGES);
    }

    void install(DesignStage stage, Region artwork) {
        Region base = new Region();
        base.getStyleClass().add("solo-base");
        stage.fullBleed(base);
        if (artwork != null) stage.fullBleed(artwork);
        stage.fullBleed(horizon);
        stage.layer(this);
        Region dim = new Region();
        dim.getStyleClass().add("solo-backdrop-dim");
        stage.fullBleed(dim);
    }

    void fit(double width, double height, boolean portrait, double rightMargin) {
        this.portrait = portrait;
        this.rightMargin = rightMargin;
        clip.setWidth(width);
        clip.setHeight(height);
        wall.setWidth(width);
        wall.setHeight(70);
        wall.relocate(0, height - 70);
        var graphics = wall.getGraphicsContext2D();
        graphics.clearRect(0, 0, width, 70);
        graphics.setFill(Color.web("#211A16"));
        graphics.fillRect(0, 16, width, 54);
        for (double x = 8; x < width; x += 64) graphics.fillRect(x, 0, 36, 16);
        positionGiant();
    }

    void update(int speedStage) {
        int next = speedStage - 1;
        if (stage == next) return;
        stage = next;
        positionGiant();
        int rgb = HORIZON_COLORS[stage];
        Color tint = Color.rgb(rgb >> 16, (rgb >> 8) & 255, rgb & 255);
        horizon.setBackground(Background.fill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, tint.deriveColor(0, 1, 1, stage == 4 ? .20 : 0)),
                new Stop(HORIZON_START[stage], tint.deriveColor(0, 1, 1, stage == 4 ? .45 : 0)),
                new Stop(.92, tint.deriveColor(0, 1, 1, HORIZON_OPACITY[stage])))));
    }

    private void positionGiant() {
        if (stage < 0) return;
        giant.setImage((portrait ? narrow : wide)[stage]);
        giant.relocate(portrait ? PORTRAIT_X[stage] : WIDE_X[stage] + rightMargin,
                portrait ? PORTRAIT_Y[stage] : WIDE_Y[stage]);
    }

    private static Image[] load(String layout) {
        Image[] images = new Image[STAGES];
        for (int i = 0; i < STAGES; i++) {
            String path = "/com/team10/tetris/wallsiege/approach/giant-" + layout + "-" + (i + 1) + ".png";
            images[i] = new Image(GiantApproach.class.getResourceAsStream(path));
        }
        return images;
    }
}
