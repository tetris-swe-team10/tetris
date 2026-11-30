package com.team10.tetris.ui;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameController;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.GameState;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.input.GameKeyInput;
import com.team10.tetris.settings.GameSettings;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.Pane;
import javafx.scene.Node;

public class GameView extends BorderPane {

    private static final int CELL_SIZE = 32;
    private static final int TIMER_STEP_MS = 50;
    /** V13 시안 크기. */
    public static final double V13_WIDTH = 1180, V13_HEIGHT = 750;
    private static final double GAUGE_INNER = 317;

    private final GameEngine engine;
    private final GameController controller;
    private GameSnapshot snapshot;
    private final Canvas boardCanvas;
    private final Canvas nextCanvas;
    private final Canvas holdCanvas;

    private final Label scoreLabel = new Label();
    private final Label linesLabel = new Label();
    private final Label statusLabel = new Label();
    private final ClearBanner clearBanner = new ClearBanner(430, 200, 320);
    private final Label penaltyLabel = new Label();
    private final Label demoLabel = new Label();
    private final Label itemLabel = new Label();
    private final javafx.scene.image.ImageView nextItemPictogram = new javafx.scene.image.ImageView();

    private final Button resultButton = new Button("결과 보기");
    private final Label difficultyLabel = new Label();
    private final Label speedLabel = new Label();
    private final Region statusDot = new Region();
    private final Pane controlRows = new Pane();
    private Label holdPanelKey, holdKeyHint;
    private Pane controlsPanel, demoPanel, itemPanel, modalLayer, characterLayer;
    private final Label modeLabel = new Label();
    private final javafx.scene.layout.Pane speedGauge = new javafx.scene.layout.Pane();
    private final Region speedFill = new Region();
    private final Button settingsButton = new Button("설정");

    private final GameLoop gameLoop;
    private final ScreenShake shake = new ScreenShake();
    private final GlowPulse glow = new GlowPulse();
    private final CharacterCutIn characterCutIn;
    private final Region skinArtwork = new Region();
    private final Region backgroundDim = new Region();
    private final com.team10.tetris.audio.LandingSound landingSound = new com.team10.tetris.audio.LandingSound(
            () -> this.gameSettings == null ? 100 : this.gameSettings.getEffectVolume());
    private int seenLandings = -1, seenCleared = -1;

    /** 세로 모드(V13 6-4)에서 오른쪽 카드를 줄이는 배율. */
    private static final double PORTRAIT_SCALE = 0.7125;
    private static final double PORTRAIT_WIDTH = 640, PORTRAIT_HEIGHT = 900;

    /** 가로 배치 좌표와 세로 배치 좌표(왼쪽 위 기준, 배율은 카드 가운데를 기준으로 줄인다). */
    private record Spot(Node node, double landscapeX, double landscapeY, double portraitX, double portraitY,
            double scale, double width, double height) { }
    private final java.util.List<Spot> spots = new java.util.ArrayList<>();
    private boolean portrait;
    private boolean orientationApplied;

    private boolean settingsOpen = false;
    /** 열려 있는 가운데 창(일시정지 메뉴·현재 결과). 없으면 null. */
    private V13Modal modal;
    private DesignStage stage;
    private Runnable onMainMenuRequested;
    private boolean resumeAfterModal;
    private GameSettings gameSettings;
    private boolean gameOverNotified = false;

    private BlockPalette palette = BlockPalette.NORMAL;
    private final BoardRenderer renderer = new CanvasBoardRenderer();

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
    public void setSkin(com.team10.tetris.shop.Skin skin) {
        boolean hasArtwork = com.team10.tetris.shop.SkinArtwork.apply(skinArtwork, skin);
        backgroundDim.setOpacity(hasArtwork ? 0.32 : 1.0);
        if (characterCutIn != null) characterCutIn.useImage(skin.characterImage());
    }

    public GameView(GameEngine engine, GameSettings settings) {
        this(engine);

        this.gameSettings = settings;
        setSkin(com.team10.tetris.shop.SkinCatalog.of(settings.getProfile()));
        refreshControls();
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
        characterCutIn = new CharacterCutIn(null);
        if (characterCutIn != null) characterCutIn.setVolumeSupplier(
                () -> gameSettings == null ? 100 : gameSettings.getEffectVolume());

        boardCanvas = new Canvas(
                Board.WIDTH * CELL_SIZE,
                Board.HEIGHT * CELL_SIZE);

        nextCanvas = new Canvas(130, 130);
        holdCanvas = new Canvas(130, 130);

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

        scoreLabel.getStyleClass().add("v13-num-big");
        scoreLabel.relocate(20, 34);
        Pane scorePanel = panel(60, 124, 320, 122, text("SCORE", "v13-cap", 20, 16), scoreLabel);

        linesLabel.getStyleClass().add("v13-num-mid");
        linesLabel.relocate(18, 30);
        Pane linesPanel = panel(60, 262, 150, 104, text("LINES", "v13-cap", 18, 14), linesLabel);

        difficultyLabel.setId("current-difficulty");
        difficultyLabel.getStyleClass().add("v13-head");
        difficultyLabel.relocate(18, 38);
        speedLabel.setId("current-speed");
        speedLabel.getStyleClass().add("v13-dim");
        speedLabel.relocate(18, 70);
        Pane levelPanel = panel(222, 262, 158, 104, text("LEVEL", "v13-cap", 18, 14), difficultyLabel, speedLabel);

        controlsPanel = panel(60, 382, 320, 322, text("CONTROLS", "v13-cap", 20, 16));
        Label controlsNote = text("조작 키는 설정에서 바꿀 수 있어요", "v13-dim", 20, 40);
        controlsPanel.getChildren().add(controlsNote);
        controlsPanel.getChildren().add(controlRows);
        refreshControls();

        demoPanel = panel(60, 382, 320, 322, text("DEMO · 데모 모드", "v13-sub", 20, 16),
                text("숫자 키로 다음 아이템 예약", "v13-dim", 20, 40));
        String[] demoNames = {"작은 폭탄", "암전", "회전 잠금", "무게추", "줄 삭제"};
        for (int i = 0; i < demoNames.length; i++) {
            demoPanel.getChildren().addAll(keycap(String.valueOf(i + 1), 20, 80 + 36 * i, 30),
                    text(demoNames[i], "v13-body", 62, 86 + 36 * i));
        }
        Label demoNote = text("새 NEXT에 지급 · 벌칙 중에는 해제 후 지급", "v13-dim", 20, 262);
        demoLabel.getStyleClass().add("v13-body");
        demoLabel.relocate(20, 284);
        demoPanel.getChildren().addAll(demoNote, demoLabel);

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
        holdCanvas.setClip(new javafx.scene.shape.Rectangle(130, 118));
        Pane nextPanel = panel(800, 40, 320, 150, text("NEXT", "v13-cap", 18, 14), nextCanvas);
        holdCanvas.relocate(93, 25);
        Label holdNote = text("한 블록에 한 번", "v13-dim", 0, 126);
        holdNote.setPrefWidth(320);
        holdNote.setAlignment(Pos.CENTER);
        holdNote.setStyle("-fx-font-size: 11px;");
        Label holdPanelKey = keycap("C", 274, 10, 30);
        this.holdPanelKey = holdPanelKey;
        Pane holdPanel = panel(800, 206, 320, 150, text("HOLD", "v13-cap", 18, 14), holdPanelKey,
                holdCanvas, holdNote);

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
        Pane modePanel = panel(800, 372, 320, 96, text("모드", "v13-sub", 20, 16), modeLabel,
                text("상태", "v13-sub", 188, 16), statusDot, statusLabel);

        itemLabel.setId("next-item-description");
        itemLabel.setWrapText(true);
        nextItemPictogram.setFitWidth(28);
        nextItemPictogram.setFitHeight(28);
        nextItemPictogram.setPreserveRatio(true);
        itemLabel.setGraphicTextGap(10);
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
        Label holdKeyHint = keycap("C", 966, 664, 30);
        this.holdKeyHint = holdKeyHint;
        refreshControls();
        Node escKey = keycap("ESC", 800, 664, 44);
        Label escHint = text("설정 · 일시정지", "v13-body", 854, 668);
        Node holdKey = holdKeyHint;
        Label holdHint = text("보관", "v13-body", 1006, 668);

        Region sky = new Region();
        sky.getStyleClass().add("game-sky");
        sky.setEffect(new javafx.scene.effect.GaussianBlur(5));
        sky.setCache(true);
        Region wall = new Region();
        wall.getStyleClass().add("game-wall");
        wall.setEffect(new javafx.scene.effect.GaussianBlur(5));
        wall.setCache(true);
        backgroundDim.getStyleClass().add("game-dim");
        skinArtwork.setId("equipped-skin-background");
        DesignStage designStage = new DesignStage(V13_WIDTH, V13_HEIGHT);
        stage = designStage;
        designStage.fullBleed(sky);
        designStage.fullBleed(wall);
        designStage.fullBleed(skinArtwork);
        designStage.fullBleed(backgroundDim);
        designStage.layer(logo, scorePanel, linesPanel, levelPanel, controlsPanel, demoPanel, speedGauge,
                speedCaption, frame, well, boardCanvas, crenels[0], crenels[1], crenels[2], crenels[3], crenels[4],
                crenels[5], crenels[6], crenels[7], nextPanel, holdPanel, modePanel, itemPanel, penaltyLabel,
                resultButton, settingsButton, escKey, escHint, holdKey, holdHint, clearBanner);
        if (characterCutIn != null) {
            characterLayer = designStage.layer(characterCutIn);
            characterLayer.setMouseTransparent(true);
            characterLayer.setClip(new javafx.scene.shape.Rectangle(V13_WIDTH, V13_HEIGHT));
        }
        double s = PORTRAIT_SCALE;
        spot(logo, 24, 22);
        spot(scorePanel, 388, 110, s, 320, 122); spot(linesPanel, 388, 209, s, 150, 104);
        spot(levelPanel, 502.875, 209, s, 158, 104);
        spot(controlsPanel, 388, 613, s, 320, 322); spot(demoPanel, 388, 613, s, 320, 322);
        spot(speedGauge, 370, 454); spot(speedCaption, 366, 778);
        spot(frame, 24, 110); spot(well, 36, 122); spot(boardCanvas, 36, 122);
        for (int i = 0; i < crenels.length; i++) spot(crenels[i], 28 + 42 * i, 114);
        spot(nextPanel, 388, 295, s, 320, 150); spot(holdPanel, 388, 414, s, 320, 150);
        spot(modePanel, 388, 533, s, 320, 96); spot(itemPanel, 388, 613, s, 320, 104);
        spot(penaltyLabel, 96, 736);
        spot(resultButton, 24, 790); spot(settingsButton, 202, 790);
        spot(escKey, 24, 852); spot(escHint, 76, 858);
        spot(holdKey, 202, 852); spot(holdHint, 242, 858);
        spot(clearBanner, 36, 270);
        applyV13Fonts(designStage);
        setCenter(designStage);
        applyOrientation();
        resultButton.setOnAction(event -> showCurrentResult());

        settingsButton.setFocusTraversable(false);
        settingsButton.setDisable(true);

        settingsButton.setOnAction(event -> requestSettings());

        setFocusTraversable(true);

        setOnKeyPressed(event -> {
            if (modal != null) {
                handleModalKey(event.getCode());
                event.consume();
                return;
            }
            if (settingsOpen) {
                event.consume();
                return;
            }
            boolean modifierDown = event.isAltDown() || event.isControlDown() || event.isMetaDown() || event.isShiftDown();
            var bindings = gameSettings == null ? GameKeyBindings.defaults() : gameSettings.getKeyBindings();
            var action = GameKeyInput.resolve(event.getCode(), modifierDown, bindings, engine.isItemDemoEnabled());
            if (action.isEmpty()) return;
            switch (action.get()) {
                case GameKeyInput.Action.OpenSettings open -> {
                    if (onMainMenuRequested != null) openPauseMenu(); else requestSettings();
                }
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
                        if (characterCutIn != null) {
                            if (settingsOpen) characterCutIn.setPlaybackPaused(true);
                            else characterCutIn.stopVoice();
                        }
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
        if (characterCutIn != null) characterCutIn.advance(elapsed);
        controller.advance(elapsed);
        redraw();
        applyEffects();
        checkGameOver();
    }

    /** 설정하면 ESC가 시안의 일시정지 메뉴(게임 계속·설정·시작 화면)를 연다. 설정하지 않으면 바로 설정으로 간다. */
    public void setOnMainMenuRequested(Runnable callback) {
        onMainMenuRequested = callback;
    }

    /** 설정 화면에서 게임을 떠날 때도 일시정지한 음성을 해제한다. */
    public void exitToMainMenu() {
        settingsOpen = false;
        gameLoop.stop();
        if (characterCutIn != null) characterCutIn.dismiss();
        if (onMainMenuRequested != null) onMainMenuRequested.run();
    }

    private void openPauseMenu() {
        if (engine.isGameOver() || settingsOpen || modal != null) return;
        showModal(V13Modal.pause(() -> closeModal(true), () -> { closeModal(false); requestSettings(); },
                () -> { closeModal(false); exitToMainMenu(); }), true);
    }

    private void showModal(V13Modal created, boolean resume) {
        resumeAfterModal = resume;
        modal = created;
        gameLoop.stop();
        controller.pause();
        gameLoop.resetClock();
        if (portrait) created.fit(PORTRAIT_WIDTH, PORTRAIT_HEIGHT);
        modalLayer = stage.layer(created);
        applyV13Fonts(created);
        redraw();
    }

    /** 가운데 창을 닫는다. resume이 참이고 창을 열 때 게임이 돌고 있었으면 이어서 진행한다. */
    private void closeModal(boolean resume) {
        if (modal == null) return;
        stage.removeLayer(modalLayer);
        modal = null;
        modalLayer = null;
        if (resume && resumeAfterModal && !engine.isGameOver()) {
            controller.resume();
            if (getScene() != null) gameLoop.start();
        }
        gameLoop.resetClock();
        redraw();
        requestFocus();
    }

    private void handleModalKey(javafx.scene.input.KeyCode code) {
        switch (code) {
            case UP -> modal.move(-1);
            case DOWN -> modal.move(1);
            case ENTER, SPACE -> modal.activate();
            case ESCAPE -> closeModal(true);
            default -> { }
        }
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
        if (gameSettings != null) {
            engine.setBaseDropIntervalMs(gameSettings.adjustDropInterval(GameEngine.INITIAL_DROP_INTERVAL_MS));
            engine.configureDemoItems(gameSettings.isDemoMode(), gameSettings.getDemoItemLines());
        }
        settingsOpen = false;
        refreshControls();
        applyOrientation();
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

    /**
     * V13 글꼴을 글자 칸에 직접 지정한다. 공통 글꼴 규칙(fonts.css의 `*`)이 CSS 클래스의 글꼴 이름보다 먼저 적용되는
     * 것이 확인돼, 기존 화면처럼 인라인으로 지정한다(글자 크기·색은 CSS 클래스가 정한다).
     */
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
            double width = portrait ? 166 : 154;
            button.setPrefSize(width, 48);
            button.setMinSize(width, 48);
            button.setMaxSize(width, 48);
        }
        if (characterCutIn != null) characterCutIn.layoutFor(portrait);
        if (characterLayer != null)
            characterLayer.setClip(new javafx.scene.shape.Rectangle(designWidth(), designHeight()));
        if (modal != null) modal.fit(designWidth(), designHeight());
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

    /** 조작 안내 칸의 키캡과 설명을 현재 키 설정으로 다시 만든다. */
    private void refreshControls() {
        var bindings = gameSettings == null ? GameKeyBindings.defaults() : gameSettings.getKeyBindings();
        controlRows.getChildren().clear();
        controlRows.setMouseTransparent(true);
        String[][] fixed = {{"ESC", "설정 · 일시정지"}};
        String holdKey = KeyText.of(bindings.keyFor(GameCommand.HOLD));
        if (holdPanelKey != null) { holdPanelKey.setText(holdKey); holdKeyHint.setText(holdKey); }
        java.util.List<String[]> rows = new java.util.ArrayList<>();
        for (GameCommand action : GameKeyBindings.ACTIONS)
            rows.add(new String[] {KeyText.of(bindings.keyFor(action)), GameKeyBindings.label(action)});
        rows.addAll(java.util.Arrays.asList(fixed));
        for (int i = 0; i < rows.size(); i++) {
            String key = rows.get(i)[0];
            double width = key.length() <= 1 ? 30 : 64;
            controlRows.getChildren().addAll(keycap(key, 20, 70 + 34 * i, width),
                    text(rows.get(i)[1], "v13-body", 20 + width + 10, 74 + 34 * i));
        }
    }

    private void showCurrentResult() {
        if (modal != null || settingsOpen) return;
        showModal(V13Modal.result(engine.getScore(), engine.getTotalClearedLines(), () -> closeModal(true)),
                !engine.isPaused() && !engine.isGameOver());
    }

    /** 보드를 그리는 캔버스. 테스트와 연출이 보드 그림을 읽을 때 쓴다. */
    public Canvas getBoardCanvas() { return boardCanvas; }

    /** 블록이 내려앉으면 약하게, 줄이 지워질 블록이면 크게 위아래로 흔들고, 줄이 사라지면 한 번 빛낸다. */
    private void detectEffects() {
        int landings = engine.getLandingCount(), cleared = engine.getTotalClearedLines();
        if (seenLandings >= 0 && landings != seenLandings) {
            if (snapshot.clearingRows().isEmpty()) shake.start(ScreenShake.LAND_PX, ScreenShake.LAND_MS);
            else if (snapshot.clearingRows().size() >= 4) shake.start(ScreenShake.TETRIS_PX, ScreenShake.TETRIS_MS);
            else shake.start(ScreenShake.CLEAR_PX, ScreenShake.CLEAR_MS);
        }
        if (seenCleared >= 0 && cleared > seenCleared) {
            if (cleared - seenCleared >= 4) glow.startTetris(); else glow.start();
        }
        if (characterCutIn != null) characterCutIn.observeCleared(cleared);
        landingSound.observe(landings);
        seenLandings = landings;
        seenCleared = cleared;
    }

    private void applyEffects() {
        boardCanvas.setTranslateY(gameSettings == null || gameSettings.isScreenShake() ? shake.offsetY() : 0);
        boardCanvas.setEffect(glow.active() ? new javafx.scene.effect.Glow(glow.level()) : null);
    }

    public void redraw() {
        snapshot = controller.snapshot();
        if (characterCutIn != null) {
            characterCutIn.setPlaybackPaused(engine.isPaused() || settingsOpen);
        }
        detectEffects();
        if (characterCutIn != null && engine.isGameOver()) characterCutIn.stopVoice();
        clearBanner.update(engine.getClearBannerSeq(), engine.getClearBanner());
        renderer.drawBoard(boardCanvas, snapshot);
        renderer.drawNext(nextCanvas, snapshot);
        renderer.drawHold(holdCanvas, snapshot);
        penaltyLabel.setText(snapshot.blackoutActive()
                ? "B 암전 · 현재 블록 착지까지"
                : snapshot.rotationLocked() ? "K 회전 잠금 · 현재 블록" : "");
        penaltyLabel.setVisible(!penaltyLabel.getText().isEmpty());

        boolean demo = engine.isItemDemoEnabled();
        // 세로 모드에서는 아이템 카드가 조작 칸 자리를 쓴다.
        controlsPanel.setVisible(!demo && !(portrait && snapshot.nextBlock().item() != null));
        demoPanel.setVisible(demo);
        demoLabel.setText(engine.demoRequestedSymbol().isEmpty() ? "" : "예약: " + engine.demoRequestedSymbol());
        scoreLabel.setText(String.format("%06d", snapshot.score()));
        String speedName = gameSettings == null ? "보통" : gameSettings.getDropSpeed().label();
        difficultyLabel.setText(engine.getConfig().difficulty().toString().toUpperCase());
        speedLabel.setText(speedName + " 속도");
        modeLabel.setText(engine.getConfig().mode() + " 모드");
        double progress = 1.0 - (double) (snapshot.dropIntervalMs() - 200) / (GameEngine.INITIAL_DROP_INTERVAL_MS - 200);
        double fillHeight = (GAUGE_INNER - 1) * Math.max(0.03, Math.min(1.0, progress));
        speedFill.setPrefSize(12, fillHeight);
        speedFill.setMinSize(12, fillHeight);
        speedFill.setMaxSize(12, fillHeight);
        speedFill.relocate(0.5, GAUGE_INNER - 0.5 - fillHeight);
        linesLabel.setText(String.format("%02d", snapshot.totalClearedLines()));
        var nextItem = snapshot.nextBlock().item();
        itemLabel.setText(nextItem == null ? "" : nextItem.symbol() + " " + nextItem.description());
        var pictogram = nextItem == null ? null : ItemPictogram.image(nextItem.symbol());
        nextItemPictogram.setImage(pictogram);
        itemLabel.setGraphic(pictogram == null ? null : nextItemPictogram);
        itemPanel.setVisible(nextItem != null);
        holdCanvas.setAccessibleText(snapshot.holdBlock() == null ? "보관한 블록 없음" : "보관한 블록 " + snapshot.holdBlock().type());
        nextCanvas.setAccessibleText(nextItem == null ? "다음 블록 " + snapshot.nextBlock().type()
                : "다음 블록 " + nextItem.symbol() + " " + nextItem.description());
        var activeItem = snapshot.currentBlock() == null ? null : snapshot.currentBlock().item();
        boardCanvas.setAccessibleText(activeItem == null ? "게임 보드"
                : "게임 보드, 현재 블록 " + activeItem.symbol() + " " + activeItem.description());

        String dot = engine.isGameOver() ? "#cf3529" : engine.isPaused() ? "#e0b060" : "#6fbf5a";
        statusDot.setStyle("-fx-background-color: " + dot + ";");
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
