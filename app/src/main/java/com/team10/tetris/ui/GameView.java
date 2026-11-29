package com.team10.tetris.ui;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameController;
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
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

public class GameView extends BorderPane {

    private static final int CELL_SIZE = 28;
    private static final int TIMER_STEP_MS = 50;
    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";

    private final GameEngine engine;
    private final GameController controller;
    private GameSnapshot snapshot;
    private final Canvas boardCanvas;
    private final Canvas nextCanvas;
    private final Canvas holdCanvas = new Canvas(84, 84);
    private final Label holdCaption = new Label();
    private boolean holdPressed;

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

    public GameView(GameEngine engine, GameSettings settings) {
        this(engine);

        this.gameSettings = settings;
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
        nextCanvas = new Canvas(84, 84);

        // V12 Wall Siege B4(몰입형 미니멀): 960x640 시안 좌표대로 배치하고 창 크기에 맞춰 통째로 줄이고 늘린다. 스크롤 없음.
        getStyleClass().add("game-screen");
        getStylesheets().add(java.util.Objects.requireNonNull(
                GameView.class.getResource("/com/team10/tetris/game-screen.css")).toExternalForm());
        Label scoreCaption = caption("SCORE", 80, 40, true);
        scoreLabel.getStyleClass().add("game-score");
        scoreLabel.setStyle(DISPLAY_FONT);
        placeRight(scoreLabel, 80, 56, 220);
        Label linesCaption = caption("LINES", 80, 128, true);
        linesLabel.getStyleClass().add("game-lines");
        linesLabel.setStyle(DISPLAY_FONT);
        placeRight(linesLabel, 80, 144, 220);
        difficultyLabel.setId("current-difficulty");
        difficultyLabel.getStyleClass().add("game-difficulty");
        placeRight(difficultyLabel, 80, 198, 220);
        modeLabel.setId("current-mode");
        modeLabel.getStyleClass().add("game-mode");
        modeLabel.relocate(660, 300);
        speedGauge.getStyleClass().add("game-gauge");
        speedGauge.setPrefSize(14, 330);
        speedGauge.setMinSize(14, 330);
        speedGauge.setMaxSize(14, 330);
        speedGauge.relocate(286, 250);
        speedFill.getStyleClass().add("game-gauge-fill");
        speedFill.relocate(0.5, 0.5);
        speedGauge.getChildren().add(speedFill);
        for (int tick = 1; tick <= 9; tick++) {
            Region mark = new Region();
            mark.getStyleClass().add("game-gauge-tick");
            mark.setPrefSize(10, 1);
            mark.setMinSize(10, 1);
            mark.setMaxSize(10, 1);
            mark.relocate(0.5, 330 * tick / 10.0 - 1);
            speedGauge.getChildren().add(mark);
        }
        Label speedCaption = caption("속도", 230, 560, false);
        speedCaption.setPrefWidth(48);
        speedCaption.setAlignment(javafx.geometry.Pos.TOP_RIGHT);
        Region frame = new Region();
        frame.getStyleClass().add("game-board-frame");
        frame.setPrefSize(300, 580);
        frame.setMinSize(300, 580);
        frame.setMaxSize(300, 580);
        frame.relocate(330, 20);
        frame.setMouseTransparent(true);
        boardCanvas.relocate(336, 26);
        Label nextCaption = caption("NEXT", 660, 40, false);
        nextCanvas.relocate(660, 64);
        itemLabel.setId("next-item-description");
        itemLabel.setWrapText(true);
        nextItemPictogram.setFitWidth(16);
        nextItemPictogram.setFitHeight(16);
        nextItemPictogram.setPreserveRatio(true);
        itemLabel.setPrefWidth(250);
        itemLabel.getStyleClass().add("game-note");
        itemLabel.relocate(660, 276);
        for (Label label : new Label[] {penaltyLabel, statusLabel, demoLabel}) {
            label.setWrapText(true);
            label.setPrefWidth(250);
            label.getStyleClass().add("game-note");
        }
        statusLabel.relocate(660, 332);
        penaltyLabel.relocate(660, 360);
        demoLabel.relocate(660, 384);
        for (Button button : new Button[] {resultButton, settingsButton}) {
            button.setFocusTraversable(false);
            button.getStyleClass().add("game-button");
            button.setStyle(DISPLAY_FONT);
            button.setPrefSize(118, 36);
            button.setMinSize(118, 36);
            button.setMaxSize(118, 36);
        }
        resultButton.relocate(660, 470);
        settingsButton.relocate(790, 470);
        Label hint = new Label("ESC 설정 · 일시정지\nC 보관");
        hint.getStyleClass().add("game-hint");
        hint.relocate(660, 534);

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
        DesignStage designStage = new DesignStage();
        designStage.fullBleed(sky);
        designStage.fullBleed(wall);
        designStage.fullBleed(dim);
        designStage.layer(frame, boardCanvas, scoreCaption, scoreLabel, linesCaption, linesLabel, difficultyLabel,
                speedGauge, speedCaption, nextCaption, nextCanvas, itemLabel, modeLabel,
                statusLabel, penaltyLabel, demoLabel, resultButton, settingsButton, hint);
        setCenter(designStage);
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
                case GameKeyInput.Action.Hold hold -> {
                    if (!holdPressed) controller.hold();
                    holdPressed = true;
                }
            }

            redraw();
            checkGameOver();
            event.consume();
        });

        installHoldPreview();

        setOnKeyReleased(event -> {
            if (event.getCode() == javafx.scene.input.KeyCode.C) holdPressed = false;
        });
        focusedProperty().addListener((observable, oldValue, focused) -> {
            if (!focused) holdPressed = false;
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

    private void installHoldPreview() {
        Pane previewParent = (Pane) nextCanvas.getParent();
        double x = nextCanvas.getLayoutX() + nextCanvas.getWidth() + 8;
        double y = nextCanvas.getLayoutY();
        holdCaption.getStyleClass().addAll("game-note", "v13-body");
        holdCaption.relocate(x, y + 5);
        holdCanvas.setId("hold-preview");
        holdCanvas.relocate(x, y + 23);
        previewParent.getChildren().addAll(holdCaption, holdCanvas);
    }

    private void redrawHold() {
        renderer.drawHold(holdCanvas, snapshot);
        var bindings = gameSettings == null ? GameKeyBindings.defaults() : gameSettings.getKeyBindings();
        holdCaption.setText(bindings.commandFor(javafx.scene.input.KeyCode.C).isEmpty()
                ? "HOLD · C" : "HOLD");
        holdCanvas.setAccessibleText(snapshot.holdBlock() == null
                ? "보관한 블록 없음" : "보관한 블록 " + snapshot.holdBlock().type());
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

    private static Label caption(String text, double x, double y, boolean right) {
        Label label = new Label(text);
        label.getStyleClass().add("game-caption");
        if (right) placeRight(label, x, y, 220);
        else label.relocate(x, y);
        return label;
    }

    /** 오른쪽 끝을 x+width에 맞춰 글자를 오른쪽 정렬한다. */
    private static void placeRight(Label label, double x, double y, double width) {
        label.setPrefWidth(width);
        label.setMinWidth(width);
        label.setMaxWidth(width);
        label.setAlignment(javafx.geometry.Pos.TOP_RIGHT);
        label.relocate(x, y);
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
        penaltyLabel.setText(snapshot.blackoutActive()
                ? "B 암전 · 현재 블록 착지까지"
                : snapshot.rotationLocked() ? "K 회전 잠금 · 현재 블록" : "");

        demoLabel.setWrapText(true);
        demoLabel.setVisible(engine.isItemDemoEnabled());
        demoLabel.setManaged(engine.isItemDemoEnabled());
        demoLabel.setText("데모 · 1 폭탄 / 2 암전 / 3 회전 잠금 / 4 무게추 / 5 줄 삭제\n새 NEXT에 지급 · 벌칙 중에는 해제 후 지급"
                + (engine.demoRequestedSymbol().isEmpty() ? "" : "\n예약: " + engine.demoRequestedSymbol()));
        scoreLabel.setText(String.format("%06d", snapshot.score()));
        String speedName = gameSettings == null ? "보통" : gameSettings.getDropSpeed().label();
        difficultyLabel.setText(engine.getConfig().difficulty().toString().toUpperCase() + " · " + speedName + " 속도");
        modeLabel.setText(engine.getConfig().mode() + " 모드");
        double progress = 1.0 - (double) (snapshot.dropIntervalMs() - 200) / (GameEngine.INITIAL_DROP_INTERVAL_MS - 200);
        speedFill.setPrefSize(10, 327 * Math.max(0.03, Math.min(1.0, progress)));
        speedFill.setMinSize(10, 327 * Math.max(0.03, Math.min(1.0, progress)));
        speedFill.setMaxSize(10, 327 * Math.max(0.03, Math.min(1.0, progress)));
        speedFill.relocate(0.5, 0.5 + 327 - speedFill.getPrefHeight());
        linesLabel.setText(String.format("%02d", snapshot.totalClearedLines()));
        var nextItem = snapshot.nextBlock().item();
        itemLabel.setText(nextItem == null ? "" : nextItem.description());
        var pictogram = nextItem == null ? null : ItemPictogram.image(nextItem.symbol());
        nextItemPictogram.setImage(pictogram);
        itemLabel.setGraphic(pictogram == null ? null : nextItemPictogram);
        itemLabel.setVisible(nextItem != null);
        itemLabel.setManaged(nextItem != null);
        redrawHold();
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
