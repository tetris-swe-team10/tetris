package com.team10.tetris.ui;

import java.util.ArrayList;
import java.util.List;

import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.GameSnapshot;

import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import static com.team10.tetris.ui.GameView.text;

/** Common solo board and HUD for the S and T designs. */
final class SoloHud {
    static final double FULLSCREEN_WIDTH = 1920 / (1080.0 / 640);
    private static final PseudoClass FILLED = PseudoClass.getPseudoClass("filled");
    private record Spot(Node node, double x, double y, double portraitX, double portraitY) {}

    final Canvas boardCanvas = new Canvas();
    /** 보드 위로 튀어나온 조작 블록을 그리는 칸(숨은 줄 높이). */
    final Canvas overflowCanvas = CanvasBoardRenderer.overflowAbove(boardCanvas);
    final Canvas nextCanvas = new Canvas();
    final Canvas holdCanvas = new Canvas();
    final Button resultButton = new Button("결과 보기");
    final Button settingsButton = new Button();
    final ClearBanner clearBanner = new ClearBanner(340, 200, 320);
    private final Label scoreLabel = new Label();
    private final Label linesLabel = new Label();
    private final Label speedLabel = new Label();
    private final Label statusLabel = new Label();
    private final ParallelTransition statusEntrance = statusEntrance();
    private final Label playTimeLabel = new Label("00:00");
    private final GiantApproach giantApproach = new GiantApproach();
    private final Region boardFrame = new Region();
    private final Region[] speedSegments = new Region[5];
    private final List<Spot> spots = new ArrayList<>();
    private final DesignStage stage;
    private final SoloItemHud items;
    private Pane nextPanel, holdPanel;
    private HBox speedGauge;
    private int displayedStage;

    SoloHud(DesignStage stage, Region skinArtwork, GameMode mode) {
        this.stage = stage;
        items = mode == GameMode.ITEM ? new SoloItemHud() : null;
        stage.getStyleClass().add("solo-hud");
        scoreLabel.getStyleClass().add("v13-num-big");
        linesLabel.getStyleClass().add("v13-num-mid");
        speedLabel.getStyleClass().add("v13-dim");
        statusLabel.getStyleClass().add("v13-status");
        for (Button button : List.of(resultButton, settingsButton)) {
            button.setFocusTraversable(false);
            button.getStyleClass().add("v13-button");
        }
        build(stage, skinArtwork);
    }

    static double width(boolean portrait, boolean fullscreen) {
        return portrait ? 640 : fullscreen ? FULLSCREEN_WIDTH : 960;
    }

    static double height(boolean portrait) { return portrait ? 900 : 640; }

    void update(GameEngine engine, GameSnapshot snapshot, String speedName) {
        scoreLabel.setText(String.format("%06d", snapshot.score()));
        linesLabel.setText(String.format("%02d", snapshot.totalClearedLines()));
        var config = engine.getConfig();
        speedLabel.setText(items == null ? config.difficulty().name() + " · " + speedName + " 속도"
                : "아이템 모드 · " + config.difficulty().name());
        int speedStage = GiantApproach.stageFor(snapshot.dropIntervalMs());
        if (displayedStage != speedStage) {
            displayedStage = speedStage;
            giantApproach.update(speedStage);
            for (int i = 0; i < speedSegments.length; i++) {
                speedSegments[i].pseudoClassStateChanged(FILLED, i < speedStage);
            }
        }
        if (items != null) items.update(engine, snapshot);
        showStatus(switch (snapshot.state()) {
            case GAME_OVER -> "GAME OVER";
            case PAUSED -> "PAUSED";
            case ITEM_EFFECT -> "BOOM!";
            case CLEARING -> "LINE CLEAR";
            default -> "";
        });
    }

    private ParallelTransition statusEntrance() {
        Duration duration = Duration.millis(180);
        FadeTransition fade = new FadeTransition(duration, statusLabel);
        fade.setFromValue(.35);
        fade.setToValue(1);
        TranslateTransition slide = new TranslateTransition(duration, statusLabel);
        slide.setFromY(4);
        slide.setToY(0);
        return new ParallelTransition(fade, slide);
    }

    private void showStatus(String status) {
        if (status.equals(statusLabel.getText())) return;
        statusEntrance.stop();
        statusLabel.setText(status);
        if (!status.isEmpty()) statusEntrance.playFromStart();
    }

    void updateTime(long playTimeMs) {
        long seconds = playTimeMs / 1000;
        playTimeLabel.setText(String.format("%02d:%02d", seconds / 60, seconds % 60));
    }

    private void build(DesignStage designStage, Region skinArtwork) {
        Region frame = boardFrame;
        frame.getStyleClass().add("v13-board-frame");
        giantApproach.install(designStage, skinArtwork);
        Pane hud = designStage.layer();
        place(hud, frame, 330, 30, 20, 116);
        place(hud, boardCanvas, 340, 40, 33, 129);
        hud.getChildren().add(overflowCanvas);
        place(hud, text("SCORE", "v13-cap", 0, 0), 48, 40, 20, 22);
        place(hud, scoreLabel, 48, 56, 20, 38);
        place(hud, text("LINES", "v13-cap", 0, 0), 48, 114, 250, 22);
        place(hud, linesLabel, 48, 130, 250, 38);
        place(hud, text("PLAY TIME", "v13-cap", 0, 0), 168, 114, 370, 22);
        playTimeLabel.setId("play-time");
        playTimeLabel.getStyleClass().add("v13-num-mid");
        place(hud, playTimeLabel, 168, 130, 370, 38);
        place(hud, text("속도", "solo-speed-title", 0, 0), 48, 220, 426, 366);
        place(hud, speedLabel, 48, 178, 426, 406);

        HBox segments = new HBox(6);
        segments.setId("solo-speed-gauge");
        for (int i = 0; i < speedSegments.length; i++) {
            Region segment = new Region();
            segment.getStyleClass().add("solo-speed-segment");
            segment.setMinWidth(0);
            segment.setMaxWidth(Double.MAX_VALUE);
            segment.setPrefHeight(8);
            HBox.setHgrow(segment, Priority.ALWAYS);
            speedSegments[i] = segment;
            segments.getChildren().add(segment);
        }
        speedGauge = segments;
        place(hud, speedGauge, 48, 240, 426, 386);

        nextPanel = preview("NEXT", nextCanvas);
        holdPanel = preview("HOLD", holdCanvas);
        place(hud, nextPanel, 660, 40, 426, 116);
        place(hud, holdPanel, 796, 40, 426, 232);
        settingsButton.setText("Ⅱ  일시정지");
        settingsButton.setAccessibleText("일시정지");
        settingsButton.setId("solo-pause");
        place(hud, settingsButton, 821, 166, 426, 424);
        var resultStatus = new javafx.scene.layout.VBox(6, resultButton, statusLabel);
        resultStatus.setAlignment(javafx.geometry.Pos.TOP_RIGHT);
        resultStatus.setPrefWidth(150);
        statusLabel.setId("solo-game-status");
        place(hud, resultStatus, -3, items == null ? 280 : 354, 484, 426);
        place(hud, clearBanner, 340, 200, 33, 270);
        if (items != null) {
            place(hud, items.progress(), 48, 270, 426, 474);
            place(hud, items.card(), 660, 220, 426, 528);
            place(hud, items.penalty(), 340, 42, 33, 131);
        }
    }

    private void place(Pane parent, Node node, double x, double y, double portraitX, double portraitY) {
        node.relocate(x, y);
        parent.getChildren().add(node);
        spots.add(new Spot(node, x, y, portraitX, portraitY));
    }

    private Pane preview(String title, Canvas canvas) {
        Region accent = new Region();
        accent.getStyleClass().add("solo-preview-accent");
        fixedSize(accent, 18, 2);
        accent.relocate(14, 32);
        canvas.setClip(null);
        Pane card = new Pane(text(title, "v13-cap", 14, 12), accent, canvas);
        card.getStyleClass().add("solo-preview-card");
        return card;
    }

    void fit(boolean portrait, boolean fullscreen) {
        double width = width(portrait, fullscreen);
        double height = height(portrait);
        stage.setDesignSize(width, height);
        double margin = (FULLSCREEN_WIDTH - 960) / 2;
        for (Spot spot : spots) {
            double x = portrait ? spot.portraitX() : spot.x();
            if (fullscreen) {
                if (x >= 660) x += 2 * margin;
                else if (x >= 330) x += margin;
            }
            spot.node().relocate(x, portrait ? spot.portraitY() : spot.y());
        }
        double boardWidth = portrait ? 364 : 280;
        double border = portrait ? 13 : 10;
        fixedSize(boardFrame, boardWidth + border * 2, boardWidth * 2 + border * 2);
        boardCanvas.setWidth(boardWidth);
        boardCanvas.setHeight(boardWidth * 2);
        double previewWidth = portrait ? 194 : 124;
        for (Pane preview : new Pane[] {nextPanel, holdPanel}) {
            fixedSize(preview, previewWidth, portrait ? 104 : 112);
        }
        for (Canvas canvas : new Canvas[] {nextCanvas, holdCanvas}) {
            canvas.setWidth(120);
            canvas.setHeight(66);
            canvas.relocate((previewWidth - 120) / 2, 36);
        }
        double gaugeWidth = portrait ? 194 : 240;
        fixedSize(speedGauge, gaugeWidth, 8);
        fixedSize(settingsButton, 99, 36);
        fixedSize(resultButton, 99, 32);
        if (items != null) items.fit(portrait);
        giantApproach.fit(width, height, portrait, fullscreen ? FULLSCREEN_WIDTH - 960 : 0);
    }

    static void fixedSize(Region node, double width, double height) {
        node.setMinSize(width, height);
        node.setPrefSize(width, height);
        node.setMaxSize(width, height);
    }

}
