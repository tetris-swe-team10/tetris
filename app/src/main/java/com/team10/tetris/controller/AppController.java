package com.team10.tetris.controller;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;

import com.team10.tetris.App;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.versus.LocalVersusMatch;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.MenuKeyBindings;
import com.team10.tetris.score.ScoreboardManager;
import com.team10.tetris.screen.LocalVersusSetupScreen;
import com.team10.tetris.screen.ModeSelectionScreen;
import com.team10.tetris.screen.StartMenuAction;
import com.team10.tetris.screen.StartScreen;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.P2pGameLauncher;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.screen.p2p.P2pConnectFlow;
import com.team10.tetris.screen.p2p.P2pConnectScreen;
import com.team10.tetris.screen.p2p.P2pConnector;
import com.team10.tetris.screen.p2p.P2pLobbyFlow;
import com.team10.tetris.screen.p2p.P2pLobbyScreen;
import com.team10.tetris.p2p.P2pGameScreenLauncher;
import com.team10.tetris.screen.p2p.RecentHosts;
import com.team10.tetris.settings.DisplayMode;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.settings.PauseSettingsPane;
import com.team10.tetris.settings.SettingsScreen;
import com.team10.tetris.ui.GameOverView;
import com.team10.tetris.ui.GameView;
import com.team10.tetris.ui.BlockPalette;
import com.team10.tetris.ui.LocalVersusView;
import com.team10.tetris.ui.PortraitFrame;
import com.team10.tetris.ui.ScoreboardView;
import com.team10.tetris.ui.CanvasBoardRenderer;

import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/** 화면 전환과 사용자 흐름을 담당하는 애플리케이션 컨트롤러. */
public final class AppController {
    private static final int WINDOW_WIDTH = 960;
    private static final int WINDOW_HEIGHT = 640;

    private final Stage stage;
    private final GameSettings settings;
    /** 세로 모드 창(장면)의 높이 범위. 화면이 매우 낮거나 매우 커도 이 안에서 맞춘다. */
    private static final double PORTRAIT_MIN_HEIGHT = 560, PORTRAIT_MAX_HEIGHT = 1200;
    private final ScoreboardManager scoreboardManager;
    private Scene scene;
    private Parent currentScreen;

    public AppController(Stage stage, GameSettings settings, ScoreboardManager scoreboardManager) {
        this.stage = Objects.requireNonNull(stage);
        this.settings = Objects.requireNonNull(settings);
        this.scoreboardManager = Objects.requireNonNull(scoreboardManager);
    }

    public void start() {
        StartScreen startScreen = createStartScreen();
        currentScreen = startScreen;
        scene = new Scene(startScreen, WINDOW_WIDTH, WINDOW_HEIGHT);
        addStylesheet("start-screen.css");
        addStylesheet("settings.css");
        stage.setTitle("Tetris");
        stage.setMinWidth(800);
        stage.setMinHeight(560);
        stage.setScene(scene);
        stage.show();
        applyDisplayMode(settings.getDisplayMode());
        rewrapCurrentScreen();
        startScreen.requestMenuFocus();
    }

    private void addStylesheet(String name) {
        scene.getStylesheets().add(Objects.requireNonNull(
                App.class.getResource("/com/team10/tetris/" + name)).toExternalForm());
    }

    private StartScreen createStartScreen() {
        return new StartScreen(Map.of(
                StartMenuAction.START_GAME, this::showModeSelection,
                StartMenuAction.LOCAL_VERSUS, this::showVersusSelection,
                StartMenuAction.P2P_VERSUS, this::showP2pConnect,
                StartMenuAction.OPEN_SETTINGS, this::showSettingsScreen,
                StartMenuAction.OPEN_SCOREBOARD, this::showScoreboard,
                StartMenuAction.EXIT, Platform::exit), MenuKeyBindings.defaults());
    }

    private void showStartMenu() {
        StartScreen view = createStartScreen();
        showScreen(view);
        view.requestMenuFocus();
    }

    /** P2P 대전 접속 화면. 연결되면 대기실로 넘어간다. */
    private void showP2pConnect() {
        showP2pConnect("", false);
    }

    private void showP2pConnect(String notice, boolean error) {
        P2pConnectFlow flow = new P2pConnectFlow(P2pConnector.socket(), new RecentHosts(RecentHosts.defaultFile()));
        flow.setOnConnected(this::showP2pLobby);
        if (!notice.isEmpty()) flow.showNotice(notice, error);
        P2pConnectScreen view = new P2pConnectScreen(flow, this::showStartMenu);
        showScreen(view);
        view.focusDefault();
    }

    /** P2P 대기실. 시작하면 P2P 게임 화면으로 넘어간다. */
    private void showP2pLobby(ConnectionChannel channel, P2pRole role) {
        P2pGameLauncher launcher = new P2pGameScreenLauncher(this::showScreen, settings, this::applyDisplayMode);
        P2pLobbyFlow lobby = new P2pLobbyFlow(channel, role, launcher);
        P2pLobbyScreen view = new P2pLobbyScreen(lobby);
        lobby.setOnReturnToLobby(() -> {
            showScreen(view);
            view.focusDefault();
        });
        lobby.setOnLeave(this::showP2pConnect);
        showScreen(view);
        view.focusDefault();
        lobby.start();
    }

    /** 같은 PC 대전 설정 화면(모드·난이도·2인 키). 시작하면 바로 대전이 열린다. */
    private void showVersusSelection() {
        LocalVersusSetupScreen view = new LocalVersusSetupScreen(config -> {
            settings.setDifficulty(config.difficulty());
            showVersus(config);
        }, this::showStartMenu, settings.getDifficulty());
        showScreen(view);
        view.requestMenuFocus();
    }

    private void showVersus(VersusConfig config) {
        var renderer = new CanvasBoardRenderer(true);
        renderer.setPalette(BlockPalette.of(settings.isColorBlindMode()));
        showScreen(new LocalVersusView(
                new LocalVersusMatch(config, createVersusEngine(config), createVersusEngine(config)), renderer,
                () -> showVersus(config), this::showStartMenu));
    }

    private GameEngine createVersusEngine(VersusConfig config) {
        GameEngine engine = new GameEngine(new GameConfig(config.rule() == VersusRule.ITEM
                ? GameMode.ITEM : GameMode.NORMAL, config.difficulty()));
        engine.setBaseDropIntervalMs(settings.adjustDropInterval(GameEngine.INITIAL_DROP_INTERVAL_MS));
        engine.configureDemoItems(settings.isDemoMode(), settings.getDemoItemLines());
        return engine;
    }

    private void showModeSelection() {
        ModeSelectionScreen view = new ModeSelectionScreen(
                (mode, difficulty) -> {
                    settings.setDifficulty(difficulty);
                    showScreen(createGameView(new GameConfig(mode, difficulty)));
                }, this::showScoreboard, this::showStartMenu, settings.getDifficulty());
        showScreen(view);
        view.requestMenuFocus();
    }

    private GameView createGameView(GameConfig config) {
        GameEngine engine = new GameEngine(config);
        GameView view = new GameView(engine, settings);
        view.setOnSettingsRequested(() -> showPauseSettings(view));
        view.setOnGameOver(() -> showGameOver(view.getScore(), engine.getTotalClearedLines(), config, engine.snapshot()));
        return view;
    }

    private void showScoreboard() {
        ScoreboardView view = new ScoreboardView(scoreboardManager);
        view.setOnBackRequested(this::showStartMenu);
        showScreen(view);
    }

    private void showSettingsScreen() {
        showScreen(new SettingsScreen(settings, this::applyDisplayMode,
                this::resetScores, this::showStartMenu));
    }

    private void showPauseSettings(GameView gameView) {
        gameView.setDisable(true);
        StackPane layeredGame = new StackPane();
        PauseSettingsPane settingsPane = new PauseSettingsPane(settings, this::applyDisplayMode,
                this::resetScores, () -> {
                    layeredGame.getChildren().remove(gameView);
                    gameView.setDisable(false);
                    showScreen(gameView);
                    gameView.returnFromSettings();
                }, this::showStartMenu);
        layeredGame.getChildren().addAll(gameView, settingsPane);
        showScreen(layeredGame);
        settingsPane.requestFocus();
    }

    private void applyDisplayMode(DisplayMode mode) {
        stage.setFullScreenExitHint("");
        stage.setFullScreenExitKeyCombination(javafx.scene.input.KeyCombination.NO_MATCH);
        stage.setFullScreen(mode == DisplayMode.FULL_SCREEN);
        // 모드가 바뀌면 지금 화면을 세로 틀에 넣거나 꺼낸다(설정 화면의 선택 처리가 끝난 뒤에).
        if (scene != null) Platform.runLater(this::rewrapCurrentScreen);
        if (mode == DisplayMode.FULL_SCREEN) return;
        if (mode == DisplayMode.PORTRAIT) {
            fitPortraitWindow();
            return;
        }
        stage.setMaximized(false);
        stage.setMinWidth(800);
        stage.setMinHeight(560);
        stage.setWidth(WINDOW_WIDTH);
        stage.setHeight(WINDOW_HEIGHT);
        stage.centerOnScreen();
    }

    /**
     * 세로 모드 창: 고정 크기(640×900) 대신 이 화면의 작업 영역 높이에 맞춰 시안 비율(640:900)로 만들어 가운데에 놓는다.
     * 노트북처럼 화면이 낮으면 창도 그만큼 작아진다.
     */
    private void fitPortraitWindow() {
        stage.setMaximized(false);
        var areas = javafx.stage.Screen.getScreensForRectangle(stage.getX(), stage.getY(),
                Math.max(1, stage.getWidth()), Math.max(1, stage.getHeight()));
        var area = (areas.isEmpty() ? javafx.stage.Screen.getPrimary() : areas.get(0)).getVisualBounds();
        double frameWidth = scene == null ? 0 : Math.max(0, stage.getWidth() - scene.getWidth());
        double frameHeight = scene == null ? 0 : Math.max(0, stage.getHeight() - scene.getHeight());
        double sceneHeight = fitPortraitSceneHeight(area.getWidth(), area.getHeight(), frameWidth, frameHeight);
        double sceneWidth = sceneHeight * 640 / 900;
        // 작은 작업 영역에서는 기본 최소 크기보다 화면 안에 들어가는 것을 우선한다.
        stage.setMinWidth(Math.min(PORTRAIT_MIN_HEIGHT * 640 / 900, sceneWidth) + frameWidth);
        stage.setMinHeight(Math.min(PORTRAIT_MIN_HEIGHT, sceneHeight + frameHeight));
        stage.setWidth(sceneWidth + frameWidth);
        stage.setHeight(sceneHeight + frameHeight);
        stage.setX(area.getMinX() + (area.getWidth() - stage.getWidth()) / 2);
        stage.setY(area.getMinY() + (area.getHeight() - stage.getHeight()) / 2);
    }

    static double fitPortraitSceneHeight(double workWidth, double workHeight,
                                         double frameWidth, double frameHeight) {
        return Math.max(1, Math.min(PORTRAIT_MAX_HEIGHT,
                Math.min(workHeight - frameHeight, (workWidth - frameWidth) * 900 / 640)));
    }

    private void resetScores() {
        ButtonType confirmReset = new ButtonType("예", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelReset = new ButtonType("아니요", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "저장된 모든 점수를 삭제할까요?", confirmReset, cancelReset);
        confirmation.initOwner(stage);
        confirmation.setHeaderText("점수 초기화");
        styleDialog(confirmation.getDialogPane(), "score-reset-dialog");
        ButtonType selected = confirmation.showAndWait().orElse(cancelReset);
        if (!isResetConfirmed(selected)) return;
        Alert result;
        try {
            scoreboardManager.clear();
            result = new Alert(Alert.AlertType.INFORMATION);
            result.setHeaderText("점수가 초기화되었습니다.");
        } catch (IOException exception) {
            result = new Alert(Alert.AlertType.ERROR);
            result.setHeaderText("점수를 초기화하지 못했습니다.");
            result.setContentText(exception.getMessage());
        }
        result.initOwner(stage);
        styleDialog(result.getDialogPane(), "score-reset-dialog");
        result.showAndWait();
    }

    static boolean isResetConfirmed(ButtonType selected) {
        return selected != null && selected.getButtonData() == ButtonBar.ButtonData.OK_DONE;
    }

    private void styleDialog(DialogPane pane, String styleClass) {
        pane.getStylesheets().add(Objects.requireNonNull(
                App.class.getResource("/com/team10/tetris/dialog.css")).toExternalForm());
        pane.getStyleClass().addAll("tetris-dialog", styleClass);
    }

    private void showGameOver(int score, int clearedLines, GameConfig config,
                              com.team10.tetris.game.GameSnapshot finalBoard) {
        GameOverView view = new GameOverView(scoreboardManager);
        view.setOnRestart(() -> showScreen(createGameView(config)));
        view.setOnMainMenu(this::showStartMenu);
        view.setOnQuit(Platform::exit);
        showScreen(view);
        view.showResult(score, clearedLines, config, finalBoard);
    }

    private void showScreen(Parent screen) {
        currentScreen = screen;
        scene.setRoot(rootFor(screen));
        screen.requestFocus();
    }

    /** 세로 모드면 화면을 {@link PortraitFrame}에 넣어, 창이 가로로 넓어져도(최대화) 세로 배치를 유지한다. */
    private Parent rootFor(Parent screen) {
        if (settings.getDisplayMode() == DisplayMode.PORTRAIT && screen instanceof Region region) {
            return new PortraitFrame(region);
        }
        return screen;
    }

    private void rewrapCurrentScreen() {
        if (scene == null || currentScreen == null) return;
        Parent root = scene.getRoot();
        boolean wrapped = root instanceof PortraitFrame;
        boolean wantWrapped = settings.getDisplayMode() == DisplayMode.PORTRAIT && currentScreen instanceof Region;
        if (wrapped == wantWrapped) return;
        if (root instanceof PortraitFrame frame) frame.getChildren().clear();
        scene.setRoot(rootFor(currentScreen));
        currentScreen.requestFocus();
    }
}
