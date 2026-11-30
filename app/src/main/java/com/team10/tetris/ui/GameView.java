package com.team10.tetris.ui;

import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameController;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.input.GameKeyInput;
import com.team10.tetris.settings.GameSettings;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.Pane;
import javafx.scene.Node;

public class GameView extends BorderPane {

    private static final int TIMER_STEP_MS = 50;
    /** V13 overlay design size shared by existing overlays. */
    public static final double V13_WIDTH = 1180, V13_HEIGHT = 750;

    private final GameEngine engine;
    private final GameController controller;
    private final SoloHud hud;
    private GameSnapshot snapshot;
    private final Canvas boardCanvas;
    private final Canvas nextCanvas;
    private final Canvas holdCanvas;
    private final Button resultButton;
    private final Button settingsButton;
    private Pane modalLayer, characterLayer;
    private final GameLoop gameLoop;
    private boolean entrancePlaying;
    private final ScreenShake shake = new ScreenShake();
    private final GlowPulse glow = new GlowPulse();
    private final CharacterCutIn characterCutIn;
    private final Region skinArtwork = new Region();
    private final com.team10.tetris.audio.LandingSound landingSound = new com.team10.tetris.audio.LandingSound(
            () -> this.gameSettings == null ? 100 : this.gameSettings.getEffectVolume());
    private int seenLandings = -1, seenCleared = -1;
    private long playTimeMs;
    private boolean portrait, fullscreenLayout, orientationApplied;

    private boolean settingsOpen = false;
    /** 열려 있는 가운데 창(일시정지 메뉴·현재 결과). 없으면 null. */
    private V13Modal modal;
    private final DesignStage stage;
    private Runnable onMainMenuRequested;
    private boolean resumeAfterModal;
    private GameSettings gameSettings;
    private boolean gameOverNotified = false;

    private BlockPalette palette = BlockPalette.NORMAL;
    private final CanvasBoardRenderer renderer = new CanvasBoardRenderer(true);

    // 설정이 바뀌면 즉시 다시 그림 (설정 쪽은 약한 참조로 들고 있어 끝난 게임 화면이 남지 않음)
    private final ChangeListener<Boolean> colorBlindModeListener =
            (observable, oldValue, newValue) -> setColorBlindMode(newValue);

    private boolean hasSettingsCallback;
    private Runnable onSettingsRequested = () -> {
    };
    private Runnable onGameOver = () -> {
    };

    /** 벽 뒤에서 첫 프레임을 그리되 화면이 드러날 때까지 낙하 타이머를 시작하지 않는다. */
    public void deferStart() { entrancePlaying = true; }

    public void finishEntrance() { entrancePlaying = false; }

    public GameView() {
        this(new GameEngine(GameConfig.DEFAULT));
    }
    public void setSkin(com.team10.tetris.shop.Skin skin) {
        setSkins(skin, skin);
    }

    private void setSkins(com.team10.tetris.shop.Skin background, com.team10.tetris.shop.Skin character) {
        com.team10.tetris.shop.SkinArtwork.apply(skinArtwork, background);
        skinArtwork.setOpacity(.55);
        characterCutIn.useImage(character.characterImage());
    }

    public GameView(GameEngine engine, GameSettings settings) {
        this(engine);

        this.gameSettings = settings;
        var profile = settings.getProfile();
        setSkins(com.team10.tetris.shop.SkinCatalog.backgroundOf(profile),
                com.team10.tetris.shop.SkinCatalog.characterOf(profile));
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
        characterCutIn = new CharacterCutIn();
        characterCutIn.setVolumeSupplier(() -> gameSettings == null ? 100 : gameSettings.getEffectVolume());
        getStyleClass().add("game-screen");
        getStylesheets().add(java.util.Objects.requireNonNull(
                GameView.class.getResource("/com/team10/tetris/game-screen.css")).toExternalForm());
        skinArtwork.setId("equipped-skin-background");
        stage = new DesignStage();
        hud = new SoloHud(stage, skinArtwork, engine.getConfig().mode());
        boardCanvas = hud.boardCanvas;
        nextCanvas = hud.nextCanvas;
        holdCanvas = hud.holdCanvas;
        resultButton = hud.resultButton;
        settingsButton = hud.settingsButton;
        characterLayer = stage.clippedLayer(characterCutIn);
        characterLayer.setMouseTransparent(true);
        applyV13Fonts(stage);
        setCenter(stage);
        applyOrientation();
        resultButton.setOnAction(event -> showCurrentResult());
        settingsButton.setOnAction(event -> {
            if (onMainMenuRequested != null || !hasSettingsCallback) openPauseMenu();
            else requestSettings();
        });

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
            int shortcut = GameKeyInput.demoShortcut(event.getCode(), modifierDown);
            if (engine.isDemoEnabled() && (shortcut == 6 || shortcut == 7)) {
                engine.requestDemoClear(shortcut == 6 ? 1 : 4);
                redraw();
                event.consume();
                return;
            }
            var bindings = gameSettings == null ? GameKeyBindings.defaults() : gameSettings.getKeyBindings();
            var action = GameKeyInput.resolve(event.getCode(), modifierDown, bindings, engine.isItemDemoEnabled());
            if (action.isEmpty()) return;
            switch (action.get()) {
                case GameKeyInput.Action.OpenSettings open -> {
                    if (onMainMenuRequested != null || !hasSettingsCallback) openPauseMenu();
                    else requestSettings();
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

                        if (!engine.isGameOver() && !settingsOpen && !entrancePlaying) {
                            gameLoop.start();
                        }

                        Platform.runLater(() -> {
                            if (getScene() != null && !settingsOpen && !entrancePlaying) requestFocus();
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
        hasSettingsCallback = callback != null;
        settingsButton.setDisable(engine.isGameOver());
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
        characterCutIn.advance(elapsed);
        if (!engine.isPaused() && !engine.isGameOver()) {
            long previousSecond = playTimeMs / 1000;
            playTimeMs += elapsed;
            if (playTimeMs / 1000 != previousSecond) hud.updateTime(playTimeMs);
        }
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
                () -> {
                    closeModal(onMainMenuRequested == null);
                    if (onMainMenuRequested != null) exitToMainMenu();
                }), true);
    }

    private void showModal(V13Modal created, boolean resume) {
        resumeAfterModal = resume;
        modal = created;
        gameLoop.stop();
        controller.pause();
        gameLoop.resetClock();
        created.fit(designWidth(), designHeight());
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
            if (classes.contains("solo-result-title") || classes.contains("solo-pause-title")) family = AppFonts.DISPLAY_FAMILY;
            else if ("solo-pause".equals(labeled.getId())) family = AppFonts.FAMILY;
            else if (classes.contains("v13-title") || classes.contains("settings-title") || classes.contains("p2p-result-title")) family = AppFonts.TITLE_FAMILY;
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

    private void applyOrientation() {
        boolean wantPortrait = gameSettings != null && gameSettings.getDisplayMode() == com.team10.tetris.settings.DisplayMode.PORTRAIT;
        boolean fullscreen = gameSettings != null
                && gameSettings.getDisplayMode() == com.team10.tetris.settings.DisplayMode.FULL_SCREEN;
        if (orientationApplied && portrait == wantPortrait && fullscreen == fullscreenLayout) return;
        orientationApplied = true;
        portrait = wantPortrait;
        fullscreenLayout = fullscreen;
        hud.fit(portrait, fullscreen);
        characterCutIn.layoutFor(portrait);
        if (modal != null) modal.fit(designWidth(), designHeight());
    }

    private double designWidth() { return SoloHud.width(portrait, fullscreenLayout); }
    private double designHeight() { return SoloHud.height(portrait); }
    public long getPlayTimeMs() { return playTimeMs; }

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
        characterCutIn.observeCleared(cleared);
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
        hud.clearBanner.update(engine.getClearBannerSeq(), engine.getClearBanner());
        var piece = engine.getCurrentBlock();
        var item = piece == null ? null : piece.getItem();
        var effectItem = item == null ? null : new com.team10.tetris.game.PieceSnapshot.ItemMarker(
                item.item().symbol(), item.item().description(), piece.getRow() + item.row(), piece.getCol() + item.col());
        renderer.drawBoard(boardCanvas, snapshot, effectItem);
        renderer.drawOverflow(hud.overflowCanvas, snapshot);
        renderer.drawNext(nextCanvas, snapshot);
        renderer.drawHold(holdCanvas, snapshot);
        String speedName = gameSettings == null ? "보통" : gameSettings.getDropSpeed().label();
        hud.update(engine, snapshot, speedName);
        var nextItem = snapshot.nextBlock().item();
        holdCanvas.setAccessibleText(snapshot.holdBlock() == null ? "보관한 블록 없음" : "보관한 블록 " + snapshot.holdBlock().type());
        nextCanvas.setAccessibleText(nextItem == null ? "다음 블록 " + snapshot.nextBlock().type()
                : "다음 블록 " + nextItem.symbol() + " " + nextItem.description());
        var activeItem = snapshot.currentBlock() == null ? null : snapshot.currentBlock().item();
        boardCanvas.setAccessibleText(activeItem == null ? "게임 보드"
                : "게임 보드, 현재 블록 " + activeItem.symbol() + " " + activeItem.description());

        if (engine.isGameOver()) settingsButton.setDisable(true);
    }
}
