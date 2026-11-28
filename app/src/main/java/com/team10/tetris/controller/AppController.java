package com.team10.tetris.controller;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;

import com.team10.tetris.App;
import com.team10.tetris.audio.MenuMusic;
import com.team10.tetris.achievement.AchievementManager;
import com.team10.tetris.game.Difficulty;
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
import com.team10.tetris.multi.MultiConnector;
import com.team10.tetris.multi.MultiGameScreenLauncher;
import com.team10.tetris.multi.MultiLobbyFlow;
import com.team10.tetris.multi.MultiServer;
import com.team10.tetris.screen.p2p.MultiConnectFlow;
import com.team10.tetris.screen.p2p.MultiConnectScreen;
import com.team10.tetris.screen.p2p.MultiLobbyScreen;
import com.team10.tetris.settings.DisplayMode;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.settings.PauseSettingsPane;
import com.team10.tetris.settings.SettingsScreen;
import com.team10.tetris.ui.GameOverView;
import com.team10.tetris.ui.GameView;
import com.team10.tetris.ui.AchievementToast;
import com.team10.tetris.ui.BlockPalette;
import com.team10.tetris.ui.LocalVersusView;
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
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/** 화면 전환과 사용자 흐름을 담당하는 애플리케이션 컨트롤러. */
public final class AppController {
    private static final int WINDOW_WIDTH = 960;
    private static final int WINDOW_HEIGHT = 640;

    private final Stage stage;
    private final GameSettings settings;
    private final ScoreboardManager scoreboardManager;
    private final AchievementManager achievements;
    private final MenuMusic menuMusic = new MenuMusic();
    private Scene scene;
    private Difficulty lastSelectedDifficulty = Difficulty.NORMAL;

    public AppController(Stage stage, GameSettings settings, ScoreboardManager scoreboardManager) {
        this(stage, settings, scoreboardManager, new AchievementManager());
    }

    public AppController(Stage stage, GameSettings settings, ScoreboardManager scoreboardManager,
            AchievementManager achievements) {
        this.stage = Objects.requireNonNull(stage);
        this.settings = Objects.requireNonNull(settings);
        this.scoreboardManager = Objects.requireNonNull(scoreboardManager);
        this.achievements = Objects.requireNonNull(achievements);
    }

    public void start() {
        StartScreen startScreen = createStartScreen();
        scene = new Scene(startScreen, WINDOW_WIDTH, WINDOW_HEIGHT);
        scene.rootProperty().addListener((observable, previous, current) -> menuMusic.updateForScreen(current));
        stage.addEventHandler(javafx.stage.WindowEvent.WINDOW_HIDDEN, event -> menuMusic.close());
        addStylesheet("start-screen.css");
        addStylesheet("settings.css");
        stage.setTitle("Tetris");
        stage.setMinWidth(800);
        stage.setMinHeight(560);
        stage.setScene(scene);
        stage.show();
        menuMusic.updateForScreen(startScreen);
        applyDisplayMode(settings.getDisplayMode());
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
        view.setOnMultiVersus(this::showMultiConnect);
        showScreen(view);
        view.focusDefault();
    }

    /** P2P 대기실. 시작하면 P2P 게임 화면으로 넘어간다. */
    private void showP2pLobby(ConnectionChannel rawChannel, P2pRole role) {
        // 채팅은 연결 통로를 감싸서 처리한다. 대기실·게임은 감싼 통로를 그대로 쓴다.
        com.team10.tetris.chat.ChatSession chat = new com.team10.tetris.chat.ChatSession(rawChannel);
        ConnectionChannel channel = chat;
        P2pGameLauncher launcher = new P2pGameScreenLauncher(this::showScreen, settings.getKeyBindings(), settings.isColorBlindMode(),
                outcome -> {
                    menuMusic.pause();
                    AchievementToast.showAll(stage, achievements.recordP2pResult(outcome));
                }, chat);
        P2pLobbyFlow lobby = new P2pLobbyFlow(channel, role, launcher);
        P2pLobbyScreen view = new P2pLobbyScreen(lobby, chat);
        lobby.setOnReturnToLobby(() -> {
            showScreen(view);
            view.focusDefault();
        });
        lobby.setOnLeave(this::showP2pConnect);
        showScreen(view);
        view.focusDefault();
        lobby.start();
    }

    /** 다인 대전(도전 과제, 3~4명) 첫 화면: 닉네임, 방 만들기 / 들어가기. P2P 대전 첫 화면에서 들어온다. */
    private void showMultiConnect() {
        showMultiConnect("");
    }

    private String multiNickname = "";

    private void showMultiConnect(String notice) {
        MultiConnectFlow flow = new MultiConnectFlow(MultiConnector.socket(), new RecentHosts(RecentHosts.defaultFile()));
        flow.setName(multiNickname);
        flow.setOnJoined((channel, myId, server) -> {
            multiNickname = flow.name();
            showMultiLobby(channel, myId, server);
        });
        if (!notice.isEmpty()) flow.showNotice(notice, true);
        MultiConnectScreen view = new MultiConnectScreen(flow, this::showP2pConnect);
        showScreen(view);
        view.focusDefault();
    }

    /** 다인 대기실. 방장이 시작하면 다인 게임 화면으로 넘어간다. */
    private void showMultiLobby(ConnectionChannel channel, int myId, MultiServer server) {
        MultiGameScreenLauncher launcher = new MultiGameScreenLauncher(this::showScreen, settings.getKeyBindings(),
                settings.isColorBlindMode());
        MultiLobbyFlow lobby = new MultiLobbyFlow(channel, myId, server, launcher);
        MultiLobbyScreen view = new MultiLobbyScreen(lobby);
        lobby.setOnReturnToLobby(() -> {
            showScreen(view);
            view.focusDefault();
        });
        lobby.setOnLeave(this::showMultiConnect);
        showScreen(view);
        view.focusDefault();
        lobby.start();
    }

    /** 같은 PC 대전 설정 화면(모드·난이도·2인 키). 시작하면 바로 대전이 열린다. */
    private void showVersusSelection() {
        LocalVersusSetupScreen view = new LocalVersusSetupScreen(config -> {
            lastSelectedDifficulty = config.difficulty();
            showVersus(config);
        }, this::showStartMenu, lastSelectedDifficulty);
        showScreen(view);
        view.requestMenuFocus();
    }

    private void showVersus(VersusConfig config) {
        var renderer = new CanvasBoardRenderer();
        renderer.setPalette(BlockPalette.of(settings.isColorBlindMode()));
        LocalVersusView view = new LocalVersusView(
                new LocalVersusMatch(config, createVersusEngine(config), createVersusEngine(config)), renderer,
                () -> showVersus(config), this::showStartMenu);
        view.setOnFinished(result -> menuMusic.pause());
        showScreen(view);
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
                    lastSelectedDifficulty = difficulty;
                    showScreen(createGameView(new GameConfig(mode, difficulty)));
                }, this::showScoreboard, this::showStartMenu, lastSelectedDifficulty);
        showScreen(view);
        view.requestMenuFocus();
    }

    private GameView createGameView(GameConfig config) {
        GameEngine engine = new GameEngine(config);
        GameView view = new GameView(engine, settings);
        view.setOnSettingsRequested(() -> showPauseSettings(view));
        view.setOnGameOver(() -> showGameOver(view.getScore(), engine.getTotalClearedLines(), config));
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
        if (mode == DisplayMode.FULL_SCREEN) return;
        stage.setMinWidth(mode == DisplayMode.PORTRAIT ? 600 : 800);
        stage.setWidth(mode == DisplayMode.PORTRAIT ? 640 : WINDOW_WIDTH);
        stage.setHeight(mode == DisplayMode.PORTRAIT ? 900 : WINDOW_HEIGHT);
        stage.centerOnScreen();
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

    private void showGameOver(int score, int clearedLines, GameConfig config) {
        GameOverView view = new GameOverView(scoreboardManager);
        view.setOnRestart(() -> showScreen(createGameView(config)));
        view.setOnMainMenu(this::showStartMenu);
        view.setOnExit(Platform::exit);
        showScreen(view);
        view.showResult(score, clearedLines, config);
        AchievementToast.showAll(stage, achievements.recordScore(score));
    }

    private void showScreen(Parent screen) {
        scene.setRoot(screen);
        screen.requestFocus();
    }
}
