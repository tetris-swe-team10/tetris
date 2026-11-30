package com.team10.tetris.ui;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameController;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.GameState;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.input.GameKeyInput;
import com.team10.tetris.settings.GameSettings;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.Pane;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

public class GameView extends BorderPane {

    private static final int CELL_SIZE = 32;
    private static final double V13_WIDTH = 1180, V13_HEIGHT = 750;
    private static final double PORTRAIT_WIDTH = 640, PORTRAIT_HEIGHT = 900;
    private static final double PORTRAIT_SCALE = 0.7125;
    /** 세로 시안(I-P2)의 보드: 가로 보드(344×664 틀, 320×640 칸)를 이 배율로 줄이면 300×580 틀, 280×560 칸이 된다. */
    private static final double PORTRAIT_BOARD_SCALE = 0.875;
    private static final double GAUGE_INNER = 317;
    private final java.util.List<Spot> spots = new java.util.ArrayList<>();
    private record Spot(Node node, double landscapeX, double landscapeY, double portraitX, double portraitY,
            double scale, double width, double height) {}
    private DesignStage stage;
    private boolean portrait;
    private boolean orientationApplied;
    private Pane itemPanel;
    private javafx.scene.image.ImageView logoView;
    private Pane scorePanel, linesPanel, levelPanel, nextPanel, modePanel;
    private Label linesCaption;
    private final Label portraitLevel = new Label();
    private final java.util.List<Node> portraitPlain = new java.util.ArrayList<>();
    private final Label speedLabel = new Label();
    private final Region statusDot = new Region();
    private static final int TIMER_STEP_MS = 50;

    private final GameEngine engine;
    private final GameController controller;
    private GameSnapshot snapshot;
    private final Canvas boardCanvas;
    private final Canvas nextCanvas;

    private final Label scoreLabel = new Label();
    private final Label linesLabel = new Label();
    private final Label statusLabel = new Label();
    private final Label penaltyLabel = new Label();
    private final Label demoLabel = new Label();
    private final Label itemLabel = new Label();
    private final ImageView nextItemPictogram = new ImageView();

    private final Button resultButton = new Button("결과 보기");
    private final Label difficultyLabel = new Label();
    private final Label modeLabel = new Label();
    private final javafx.scene.layout.Pane speedGauge = new javafx.scene.layout.Pane();
    private final Region speedFill = new Region();
    private final Button settingsButton = new Button("설정");

    private final GameLoop gameLoop;
    private final ScreenShake shake = new ScreenShake();
    private final GlowPulse glow = new GlowPulse();
    private int seenLandings = -1, seenCleared = -1;

    private boolean settingsOpen = false;
    private GameSettings gameSettings;
    private boolean gameOverNotified = false;

    private BlockPalette palette = BlockPalette.NORMAL;
    private final BoardRenderer renderer = new CanvasBoardRenderer(true);

    // 설정이 바뀌면 즉시 다시 그림 (설정 쪽은 약한 참조로 들고 있어 끝난 게임 화면이 남지 않음)
    private final ChangeListener<Boolean> colorBlindModeListener =
            (observable, oldValue, newValue) -> setColorBlindMode(newValue);

    private Runnable onSettingsRequested = () -> {
    };
    private Runnable onGameOver = () -> {
    };

    public GameView() {
        this(new GameEngine(GameConfig.DEFAULT));
    }

    public GameView(GameEngine engine, GameSettings settings) {
        this(engine);

        this.gameSettings = settings;
        applyOrientation();
        engine.setBaseDropIntervalMs(settings.adjustDropInterval(GameEngine.INITIAL_DROP_INTERVAL_MS));
        engine.configureDemoItems(settings.isDemoMode(), settings.getDemoItemLines());
        setColorBlindMode(settings.isColorBlindMode());
        settings.colorBlindModeProperty().addListener(
                new WeakChangeListener<>(colorBlindModeListener));
    }

    public GameView(GameEngine engine) {
        AppFonts.apply(this);
        this.engine = engine;
        controller = new GameController(engine);

        boardCanvas = new Canvas(
                Board.WIDTH * CELL_SIZE,
                Board.HEIGHT * CELL_SIZE);

        boardCanvas.setId("game-board");
        nextCanvas = new Canvas(130, 130);

        // V13 진격풍 시안(1180x750) 좌표대로 배치하고 창 크기에 맞춰 통째로 줄이고 늘린다. 스크롤 없음.
        getStyleClass().add("game-screen");
        getStylesheets().add(java.util.Objects.requireNonNull(
                GameView.class.getResource("/com/team10/tetris/game-screen.css")).toExternalForm());

        var logo = new javafx.scene.image.ImageView(new javafx.scene.image.Image(
                java.util.Objects.requireNonNull(GameView.class.getResource(
                        "/com/team10/tetris/wallsiege/logo-tetris.png")).toExternalForm()));
        logo.setId("game-logo");
        logo.setAccessibleText("TETRIS");
        logo.setFitWidth(270);
        logo.setFitHeight(76);
        logo.setPreserveRatio(true);
        logo.setMouseTransparent(true);
        logo.relocate(60, 22);
        logoView = logo;

        scoreLabel.getStyleClass().add("v13-num-big");
        scoreLabel.relocate(20, 34);
        scorePanel = panel(60, 124, 320, 122, text("SCORE", "v13-cap", 20, 16), scoreLabel);

        linesLabel.getStyleClass().add("v13-num-mid");
        linesLabel.relocate(18, 30);
        linesCaption = text("LINES", "v13-cap", 18, 14);
        linesPanel = panel(60, 262, 150, 104, linesCaption, linesLabel);

        difficultyLabel.setId("current-difficulty");
        difficultyLabel.getStyleClass().add("v13-head");
        difficultyLabel.relocate(18, 38);
        speedLabel.setId("current-speed");
        speedLabel.getStyleClass().add("v13-dim");
        speedLabel.relocate(18, 70);
        levelPanel = panel(222, 262, 158, 104, text("LEVEL", "v13-cap", 18, 14), difficultyLabel, speedLabel);

        speedGauge.getStyleClass().add("game-gauge");
        speedGauge.setPrefSize(16, 320);
        speedGauge.setMinSize(16, 320);
        speedGauge.setMaxSize(16, 320);
        speedGauge.relocate(392, 384);
        speedFill.getStyleClass().add("game-gauge-fill");
        speedGauge.getChildren().add(speedFill);
        for (int tick = 1; tick <= 9; tick++) {
            Region mark = new Region();
            mark.getStyleClass().add("game-gauge-tick");
            mark.setPrefSize(12, 1);
            mark.setMinSize(12, 1);
            mark.setMaxSize(12, 1);
            mark.relocate(0.5, GAUGE_INNER * tick / 10.0);
            speedGauge.getChildren().add(mark);
        }
        Label speedCaption = text("속도", "v13-dim", 386, 712);
        speedCaption.setStyle("-fx-font-size: 11px; -fx-text-fill: #e0b060;");

        Region frame = new Region();
        frame.getStyleClass().add("v13-board-frame");
        frame.setPrefSize(344, 664);
        frame.setMinSize(344, 664);
        frame.setMaxSize(344, 664);
        frame.relocate(418, 40);
        frame.setMouseTransparent(true);
        Region well = new Region();
        well.getStyleClass().add("v13-well");
        well.setPrefSize(320, 640);
        well.setMinSize(320, 640);
        well.setMaxSize(320, 640);
        well.relocate(430, 52);
        well.setMouseTransparent(true);
        boardCanvas.relocate(430, 52);
        Region[] crenels = new Region[8];
        for (int i = 0; i < crenels.length; i++) {
            crenels[i] = new Region();
            crenels[i].getStyleClass().add("v13-crenel");
            crenels[i].setPrefSize(39, 5);
            crenels[i].setMinSize(39, 5);
            crenels[i].setMaxSize(39, 5);
            crenels[i].relocate(422 + 42 * i, 44);
            crenels[i].setMouseTransparent(true);
        }

        nextCanvas.relocate(93, 21);
        nextCanvas.setClip(new javafx.scene.shape.Rectangle(130, 124));
        nextPanel = panel(800, 40, 320, 150, text("NEXT", "v13-cap", 18, 14), nextCanvas);

        modeLabel.setId("current-mode");
        modeLabel.getStyleClass().add("v13-head");
        modeLabel.relocate(20, 34);
        statusLabel.getStyleClass().add("v13-status");
        statusLabel.relocate(204, 34);
        statusDot.getStyleClass().add("v13-dot");
        statusDot.setPrefSize(10, 10);
        statusDot.setMinSize(10, 10);
        statusDot.setMaxSize(10, 10);
        statusDot.relocate(188, 47);
        modePanel = panel(800, 372, 320, 96, text("모드", "v13-sub", 20, 16), modeLabel,
                text("상태", "v13-sub", 188, 16), statusDot, statusLabel);

        itemLabel.setId("next-item-description");
        itemLabel.setWrapText(true);
        nextItemPictogram.setFitWidth(16);
        nextItemPictogram.setFitHeight(16);
        nextItemPictogram.setPreserveRatio(true);
        itemLabel.setPrefWidth(280);
        itemLabel.getStyleClass().add("v13-body");
        itemLabel.relocate(20, 40);
        itemPanel = panel(800, 480, 320, 104, text("아이템", "v13-sub", 20, 14), itemLabel);

        penaltyLabel.getStyleClass().add("v13-penalty");
        penaltyLabel.setPrefSize(200, 30);
        penaltyLabel.setMinSize(200, 30);
        penaltyLabel.setMaxSize(200, 30);
        penaltyLabel.setAlignment(Pos.CENTER);
        penaltyLabel.relocate(490, 652);

        for (Button button : new Button[] {resultButton, settingsButton}) {
            button.setFocusTraversable(false);
            button.getStyleClass().add("v13-button");
            button.setPrefSize(154, 48);
            button.setMinSize(154, 48);
            button.setMaxSize(154, 48);
        }
        resultButton.relocate(800, 600);
        settingsButton.relocate(966, 600);
        Node escKey = keycap("ESC", 800, 664, 44);
        Label escHint = text("설정 · 일시정지", "v13-body", 854, 668);
        demoLabel.setWrapText(true);
        demoLabel.setPrefWidth(320);
        demoLabel.getStyleClass().add("v13-dim");
        demoLabel.relocate(800, 706);

        Region sky = new Region();
        sky.getStyleClass().add("game-sky");
        sky.setEffect(new javafx.scene.effect.GaussianBlur(5));
        sky.setCache(true);
        Region wall = new Region();
        wall.getStyleClass().add("game-wall");
        wall.setEffect(new javafx.scene.effect.GaussianBlur(5));
        wall.setCache(true);
        Region dim = new Region();
        dim.getStyleClass().add("game-dim");
        DesignStage designStage = new DesignStage(V13_WIDTH, V13_HEIGHT);
        stage = designStage;
        designStage.fullBleed(sky);
        designStage.fullBleed(wall);
        designStage.fullBleed(dim);
        portraitLevel.getStyleClass().add("v13-dim");
        portraitLevel.setVisible(false);
        portraitLevel.relocate(40, 108);
        designStage.layer(logo, scorePanel, linesPanel, levelPanel, portraitLevel, speedGauge,
                speedCaption, frame, well, boardCanvas, crenels[0], crenels[1], crenels[2], crenels[3], crenels[4],
                crenels[5], crenels[6], crenels[7], nextPanel, modePanel, itemPanel, penaltyLabel,
                resultButton, settingsButton, escKey, escHint, demoLabel);
        // 세로 배치(Final v2 I-P2, 640×900): 판 없이 글자만 놓은 점수·줄 수, 300×580 보드 틀, 오른쪽에 NEXT·모드·속도 막대.
        double s = PORTRAIT_SCALE, b = PORTRAIT_BOARD_SCALE;
        spot(scorePanel, 20, 12);
        spot(linesPanel, 380, 12);
        spot(speedGauge, 349, 390); spot(speedCaption, 310, 724);
        spot(frame, 40, 140, b, 344, 664);
        spot(well, 50, 150, b, 320, 640);
        spot(boardCanvas, 50, 150, b, 320, 640);
        for (int i = 0; i < crenels.length; i++) spot(crenels[i], 43.5 + 36.75 * i, 143.5, b, 39, 5);
        spot(nextPanel, 372, 126);
        spot(modePanel, 372, 366);
        spot(itemPanel, 372, 470, s, 320, 104);
        spot(demoLabel, 372, 590, s, 320, 50);
        spot(penaltyLabel, 400, 650);
        spot(resultButton, 40, 744); spot(settingsButton, 330, 744);
        spot(escKey, 40, 812); spot(escHint, 92, 818);
        portraitPlain.addAll(java.util.List.of(scorePanel, linesPanel, nextPanel, modePanel, itemPanel));
        applyV13Fonts(designStage);
        setCenter(designStage);
        applyOrientation();
        resultButton.setOnAction(event -> showCurrentResult());

        settingsButton.setFocusTraversable(false);
        settingsButton.setDisable(true);

        settingsButton.setOnAction(event -> requestSettings());

        setFocusTraversable(true);

        setOnKeyPressed(event -> {
            if (settingsOpen) {
                event.consume();
                return;
            }
            boolean modifierDown = event.isAltDown() || event.isControlDown() || event.isMetaDown() || event.isShiftDown();
            var bindings = gameSettings == null ? GameKeyBindings.defaults() : gameSettings.getKeyBindings();
            var action = GameKeyInput.resolve(event.getCode(), modifierDown, bindings, engine.isItemDemoEnabled());
            if (action.isEmpty()) return;
            switch (action.get()) {
                case GameKeyInput.Action.OpenSettings open -> requestSettings();
                case GameKeyInput.Action.DemoItem demo -> engine.requestDemoItem(demo.number());
                case GameKeyInput.Action.Command command -> controller.handle(command.command());
            }

            redraw();
            checkGameOver();
            event.consume();
        });

        gameLoop = new GameLoop(TIMER_STEP_MS, this::updateGame);

        sceneProperty().addListener(
                (observable, oldScene, newScene) -> {
                    if (newScene == null) {
                        gameLoop.stop();
                    } else {
                        gameLoop.resetClock();

                        if (!engine.isGameOver() && !settingsOpen) {
                            gameLoop.start();
                        }

                        Platform.runLater(() -> {
                            if (getScene() != null && !settingsOpen) requestFocus();
                        });
                    }
                });

        setOnMouseClicked(event -> requestFocus());

        redraw();
    }

    public GameEngine getEngine() {
        return engine;
    }

    public int getScore() {
        return engine.getScore();
    }

    public boolean isColorBlindMode() {
        return palette == BlockPalette.COLOR_BLIND;
    }

    // 설정 화면 담당자가 색맹 모드 토글에서 호출
    public void setColorBlindMode(boolean colorBlindMode) {
        palette = BlockPalette.of(colorBlindMode);
        renderer.setPalette(palette);
        redraw();
    }

    public void setOnSettingsRequested(Runnable callback) {
        settingsButton.setDisable(callback == null || engine.isGameOver());
        onSettingsRequested = callback != null
                ? callback
                : () -> {
                };
    }

    public void setOnGameOver(Runnable callback) {
        onGameOver = callback != null
                ? callback
                : () -> {
                };
    }

    void updateGame(int elapsed) {
        shake.advance(elapsed);
        glow.advance(elapsed);
        controller.advance(elapsed);
        redraw();
        applyEffects();
        checkGameOver();
    }

    private void requestSettings() {
        if (engine.isGameOver() || settingsOpen) {
            return;
        }

        settingsOpen = true;
        gameLoop.stop();
        controller.pause();
        gameLoop.resetClock();

        redraw();
        onSettingsRequested.run();
    }

    // 설정 화면 담당자가 돌아가기 버튼에서 호출
    public void returnFromSettings() {
        applyOrientation();
        if (gameSettings != null) {
            engine.setBaseDropIntervalMs(gameSettings.adjustDropInterval(GameEngine.INITIAL_DROP_INTERVAL_MS));
            engine.configureDemoItems(gameSettings.isDemoMode(), gameSettings.getDemoItemLines());
        }
        settingsOpen = false;
        if (!engine.isGameOver()) {
            controller.resume();
            if (getScene() != null) gameLoop.start();
        }

        gameLoop.resetClock();
        redraw();

        Platform.runLater(() -> {
            if (getScene() != null && !settingsOpen) requestFocus();
        });
    }

    private void checkGameOver() {
        if (!engine.isGameOver() || gameOverNotified) {
            return;
        }

        gameOverNotified = true;
        gameLoop.stop();

        redraw();
        onGameOver.run();
    }

    public static void applyV13Fonts(Node root) {
        String family = null;
        if (root instanceof javafx.scene.control.Labeled labeled) {
            var classes = labeled.getStyleClass();
            if (classes.contains("v13-title") || classes.contains("settings-title") || classes.contains("p2p-result-title")) family = AppFonts.TITLE_FAMILY;
            else if (classes.contains("v13-modal-title") || classes.contains("v13-modal-title-small")) family = AppFonts.TITLE_FAMILY;
            else if (classes.contains("v13-cap") || classes.contains("v13-num-big") || classes.contains("v13-num-mid")
                    || classes.contains("v13-status") || classes.contains("v13-modal-eyebrow") || classes.contains("settings-eyebrow")
                    || classes.contains("v13-modal-num")) family = AppFonts.NUMERIC_FAMILY;
            else if (classes.contains("v13-head") || classes.contains("v13-sub") || classes.contains("v13-button")
                    || classes.contains("v13-penalty") || classes.contains("v13-modal-button") || classes.contains("achievement-head")
                    || classes.contains("achievement-name") || classes.contains("p2p-result-name")
                    || classes.contains("v13-chip") || classes.contains("settings-section-title") || classes.contains("primary-button")
                    || classes.contains("secondary-button") || classes.contains("danger-button") || classes.contains("switch-button")
                    || classes.contains("v13-seg")) family = AppFonts.HEADING_FAMILY;
            if (family != null) labeled.setStyle("-fx-font-family: '" + family + "'; " + labeled.getStyle());
        }
        if (root instanceof javafx.scene.Parent parent)
            for (Node child : parent.getChildrenUnmodifiable()) applyV13Fonts(child);
    }

    private void spot(Node node, double portraitX, double portraitY, double scale, double width, double height) {
        spots.add(new Spot(node, node.getLayoutX(), node.getLayoutY(), portraitX, portraitY, scale, width, height));
    }

    /** 배율 없이 자리만 옮기는 항목. */
    private void spot(Node node, double portraitX, double portraitY) {
        spot(node, portraitX, portraitY, 1, 0, 0);
    }

    /** 설정의 화면 모드가 세로면 시안 6-4 배치로, 아니면 가로 배치로 맞춘다. */
    private void applyOrientation() {
        boolean wantPortrait = gameSettings != null
                && gameSettings.getDisplayMode() == com.team10.tetris.settings.DisplayMode.PORTRAIT;
        if (orientationApplied && wantPortrait == portrait) return;
        portrait = wantPortrait;
        orientationApplied = true;
        stage.setDesignSize(designWidth(), designHeight());
        for (Spot spot : spots) {
            double x = portrait ? spot.portraitX : spot.landscapeX, y = portrait ? spot.portraitY : spot.landscapeY;
            double scale = portrait ? spot.scale : 1;
            spot.node.setScaleX(scale);
            spot.node.setScaleY(scale);
            // 배율은 가운데를 기준으로 줄어들어서 왼쪽 위가 맞도록 옮긴다.
            spot.node.setLayoutX(x - spot.width * (1 - scale) / 2);
            spot.node.setLayoutY(y - spot.height * (1 - scale) / 2);
        }
        for (Button button : new Button[] {resultButton, settingsButton}) {
            double width = portrait ? 270 : 154, height = portrait ? 44 : 48;
            button.setPrefSize(width, height);
            button.setMinSize(width, height);
            button.setMaxSize(width, height);
        }
        applyPortraitDetails();
    }

    /** 세로 시안에서만 달라지는 안쪽 배치: 판 모양 없애기, 줄 수 오른쪽 맞춤, NEXT 칸 크기, 모드·상태 줄. */
    private void applyPortraitDetails() {
        logoView.setVisible(!portrait);
        levelPanel.setVisible(!portrait);
        portraitLevel.setVisible(portrait);
        for (Node panel : portraitPlain) {
            if (portrait) { if (!panel.getStyleClass().contains("portrait-plain")) panel.getStyleClass().add("portrait-plain"); }
            else panel.getStyleClass().remove("portrait-plain");
        }
        if (portrait) {
            scoreLabel.relocate(20, 32);
            linesCaption.setPrefWidth(220);
            linesCaption.setAlignment(Pos.TOP_RIGHT);
            linesCaption.relocate(0, 16);
            linesLabel.setPrefWidth(220);
            linesLabel.setAlignment(Pos.TOP_RIGHT);
            linesLabel.relocate(0, 32);
            // NEXT: 130×130 그림 칸을 84×84로 줄여 (18,38)에 놓는다
            double shrink = 84.0 / 130;
            nextCanvas.setScaleX(shrink);
            nextCanvas.setScaleY(shrink);
            nextCanvas.relocate(18 - 130 * (1 - shrink) / 2, 38 - 130 * (1 - shrink) / 2);
            statusDot.relocate(20, 72);
            statusLabel.relocate(36, 66);
        } else {
            scoreLabel.relocate(20, 34);
            linesCaption.setPrefWidth(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            linesCaption.setAlignment(Pos.TOP_LEFT);
            linesCaption.relocate(18, 14);
            linesLabel.setPrefWidth(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            linesLabel.setAlignment(Pos.TOP_LEFT);
            linesLabel.relocate(18, 30);
            nextCanvas.setScaleX(1);
            nextCanvas.setScaleY(1);
            nextCanvas.relocate(93, 21);
            statusDot.relocate(188, 47);
            statusLabel.relocate(204, 34);
        }
    }

    private double designWidth() { return portrait ? PORTRAIT_WIDTH : V13_WIDTH; }
    private double designHeight() { return portrait ? PORTRAIT_HEIGHT : V13_HEIGHT; }

    static Label text(String value, String styleClass, double x, double y) {
        Label label = new Label(value);
        label.getStyleClass().add(styleClass);
        label.relocate(x, y);
        return label;
    }

    static Label keycap(String value, double x, double y, double width) {
        Label key = text(value, "v13-key", x, y);
        key.setPrefSize(width, 28);
        key.setMinSize(width, 28);
        key.setMaxSize(width, 28);
        key.setAlignment(Pos.CENTER);
        return key;
    }

    /** V13 카드: 어두운 판 · 테두리 · 윗선 · 네 귀퉁이 못. 좌표는 카드 왼쪽 위 기준이다. */
    static Pane panel(double x, double y, double width, double height, Node... children) {
        Pane panel = new Pane();
        panel.getStyleClass().add("v13-panel");
        panel.setPrefSize(width, height);
        panel.setMinSize(width, height);
        panel.setMaxSize(width, height);
        panel.relocate(x, y);
        Region highlight = new Region();
        highlight.getStyleClass().add("v13-highlight");
        highlight.setPrefSize(width - 4, 1);
        highlight.setMinSize(width - 4, 1);
        highlight.setMaxSize(width - 4, 1);
        highlight.relocate(2, 2);
        panel.getChildren().add(highlight);
        double[][] rivets = {{6, 6}, {width - 10, 6}, {6, height - 10}, {width - 10, height - 10}};
        for (double[] at : rivets) {
            Region rivet = new Region();
            rivet.getStyleClass().add("v13-rivet");
            rivet.setPrefSize(4, 4);
            rivet.setMinSize(4, 4);
            rivet.setMaxSize(4, 4);
            rivet.relocate(at[0], at[1]);
            panel.getChildren().add(rivet);
        }
        panel.getChildren().addAll(children);
        return panel;
    }

    private void showCurrentResult() {
        boolean resume = !engine.isPaused() && !engine.isGameOver();
        controller.pause();
        Alert result = new Alert(Alert.AlertType.INFORMATION,
                "SCORE  " + engine.getScore() + "\nLINES  " + engine.getTotalClearedLines(), ButtonType.OK);
        AppFonts.apply(result.getDialogPane());
        result.setTitle("현재 결과");
        result.setHeaderText("현재 게임 기록");
        if (getScene() != null && getScene().getWindow() != null) result.initOwner(getScene().getWindow());
        result.showAndWait();
        if (resume) controller.resume();
        gameLoop.resetClock();
        redraw(); requestFocus();
    }

    /** 보드를 그리는 캔버스. 테스트와 연출이 보드 그림을 읽을 때 쓴다. */
    public Canvas getBoardCanvas() { return boardCanvas; }

    /** 블록이 내려앉으면 약하게, 줄이 지워질 블록이면 크게 위아래로 흔들고, 줄이 사라지면 한 번 빛낸다. */
    private void detectEffects() {
        int landings = engine.getLandingCount(), cleared = engine.getTotalClearedLines();
        if (seenLandings >= 0 && landings != seenLandings) {
            if (snapshot.clearingRows().isEmpty()) shake.start(ScreenShake.LAND_PX, ScreenShake.LAND_MS);
            else shake.start(ScreenShake.CLEAR_PX, ScreenShake.CLEAR_MS);
        }
        if (seenCleared >= 0 && cleared > seenCleared) glow.start();
        seenLandings = landings;
        seenCleared = cleared;
    }

    private void applyEffects() {
        boardCanvas.setTranslateY(gameSettings == null || gameSettings.isScreenShake() ? shake.offsetY() : 0);
        boardCanvas.setEffect(glow.active() ? new javafx.scene.effect.Glow(glow.level()) : null);
    }

    public void redraw() {
        snapshot = controller.snapshot();
        detectEffects();
        renderer.drawBoard(boardCanvas, snapshot);
        renderer.drawNext(nextCanvas, snapshot);
        statusDot.setStyle("-fx-background-color: " + (engine.isGameOver() ? "#cf3529" : engine.isPaused() ? "#e0b060" : "#6fbf5a") + ";");
        penaltyLabel.setText(snapshot.blackoutActive()
                ? "B 암전 · 현재 블록 착지까지"
                : snapshot.rotationLocked() ? "K 회전 잠금 · 현재 블록" : "");
        penaltyLabel.setVisible(!penaltyLabel.getText().isEmpty());

        demoLabel.setWrapText(true);
        demoLabel.setVisible(engine.isItemDemoEnabled());
        demoLabel.setManaged(engine.isItemDemoEnabled());
        demoLabel.setText("데모 · 1 폭탄 / 2 암전 / 3 회전 잠금 / 4 무게추 / 5 줄 삭제\n새 NEXT에 지급 · 벌칙 중에는 해제 후 지급"
                + (engine.demoRequestedSymbol().isEmpty() ? "" : "\n예약: " + engine.demoRequestedSymbol()));
        scoreLabel.setText(String.format("%06d", snapshot.score()));
        String speedName = gameSettings == null ? "보통" : gameSettings.getDropSpeed().label();
        difficultyLabel.setText(engine.getConfig().difficulty().toString().toUpperCase());
        speedLabel.setText(speedName + " 속도");
        portraitLevel.setText(difficultyLabel.getText() + " · " + speedLabel.getText());
        modeLabel.setText(engine.getConfig().mode() + " 모드");
        double progress = 1.0 - (double) (snapshot.dropIntervalMs() - 200) / (GameEngine.INITIAL_DROP_INTERVAL_MS - 200);
        speedFill.setPrefSize(10, (GAUGE_INNER - 1) * Math.max(0.03, Math.min(1.0, progress)));
        speedFill.setMinSize(10, (GAUGE_INNER - 1) * Math.max(0.03, Math.min(1.0, progress)));
        speedFill.setMaxSize(10, (GAUGE_INNER - 1) * Math.max(0.03, Math.min(1.0, progress)));
        speedFill.relocate(0.5, GAUGE_INNER - 0.5 - speedFill.getPrefHeight());
        linesLabel.setText(String.format("%02d", snapshot.totalClearedLines()));
        var nextItem = snapshot.nextBlock().item();
        itemLabel.setText(nextItem == null ? "" : nextItem.description());
        var pictogram = nextItem == null ? null : ItemPictogram.image(nextItem.symbol());
        nextItemPictogram.setImage(pictogram);
        itemLabel.setGraphic(pictogram == null ? null : nextItemPictogram);
        itemPanel.setVisible(nextItem != null);
        itemLabel.setVisible(nextItem != null);
        itemLabel.setManaged(nextItem != null);
        nextCanvas.setAccessibleText(nextItem == null ? "다음 블록 " + snapshot.nextBlock().type()
                : "다음 블록 " + nextItem.symbol() + " " + nextItem.description());
        var activeItem = snapshot.currentBlock() == null ? null : snapshot.currentBlock().item();
        boardCanvas.setAccessibleText(activeItem == null ? "게임 보드"
                : "게임 보드, 현재 블록 " + activeItem.symbol() + " " + activeItem.description());

        if (engine.isGameOver()) {
            statusLabel.setText("GAME OVER");
            settingsButton.setDisable(true);
        } else if (engine.isPaused()) {
            statusLabel.setText("PAUSED");
        } else if (snapshot.state() == GameState.ITEM_EFFECT) {
            statusLabel.setText("BOOM!");
        } else if (snapshot.state() == GameState.CLEARING) {
            statusLabel.setText("LINE CLEAR");
        } else {
            statusLabel.setText("PLAYING");
        }
    }
}
