package com.team10.tetris.controller;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;

import com.team10.tetris.App;
import com.team10.tetris.achievement.AchievementManager;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.versus.LocalVersusMatch;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.MenuKeyBindings;
import com.team10.tetris.input.VersusKeyBindings;
import com.team10.tetris.score.ScoreboardManager;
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
import com.team10.tetris.ui.AchievementToast;
import com.team10.tetris.ui.BlockPalette;
import com.team10.tetris.ui.LocalVersusView;
import com.team10.tetris.ui.VersusKeyDialog;
import com.team10.tetris.ui.VersusKeyGuidePanel;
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
import javafx.scene.effect.GaussianBlur;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.StackPane;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/** 화면 전환과 사용자 흐름을 담당하는 애플리케이션 컨트롤러. */
public final class AppController {
    private static final int WINDOW_WIDTH = 960;
    private static final int WINDOW_HEIGHT = 640;

    private final Stage stage;
    private final GameSettings settings;
    private final ScoreboardManager scoreboardManager;
    private final AchievementManager achievements;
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
        addStylesheet("start-screen.css");
        addStylesheet("settings.css");
        stage.setTitle("Tetris");
        stage.setMinWidth(800);
        stage.setMinHeight(560);
        stage.setScene(scene);
        stage.show();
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
        showScreen(view);
        view.focusDefault();
    }

    /** P2P 대기실. 시작하면 P2P 게임 화면으로 넘어간다. */
    private void showP2pLobby(ConnectionChannel channel, P2pRole role) {
        P2pGameLauncher launcher = new P2pGameScreenLauncher(this::showScreen, settings.getKeyBindings(), settings.isColorBlindMode());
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

    /** 같은 PC 대전: 조작키 안내 창을 먼저 보여 주고, 시작하면 모드·난이도를 고른다. */
    private void showVersusSelection() {
        Parent background = scene.getRoot();
        VersusKeyBindings keys = VersusKeyBindings.load(LocalVersusView.KEY_FILE);
        VersusKeyGuidePanel panel = new VersusKeyGuidePanel(keys);
        Stage guide = new Stage(StageStyle.UNDECORATED);
        guide.initOwner(stage);
        guide.initModality(Modality.WINDOW_MODAL);
        guide.setScene(new Scene(panel));
        background.setEffect(new GaussianBlur(14));
        guide.setOnHidden(e -> background.setEffect(null));
        guide.setOnShown(e -> {
            guide.setX(stage.getX() + (stage.getWidth() - guide.getWidth()) / 2);
            guide.setY(stage.getY() + (stage.getHeight() - guide.getHeight()) / 2);
        });
        panel.setOnConfigure(() -> VersusKeyDialog.show(guide, VersusKeyBindings.load(LocalVersusView.KEY_FILE), LocalVersusView.KEY_FILE)
                .ifPresent(panel::setKeys));
        panel.setOnCancel(guide::close);
        panel.setOnStart(() -> { guide.close(); chooseVersusRule(); });
        panel.setOnKeyPressed(e -> { if (e.getCode() == KeyCode.ESCAPE) guide.close(); });
        guide.show();
        panel.startButton().requestFocus();
    }

    private void chooseVersusRule() {
        var rules = VersusRule.values();
        var dialog = new ChoiceDialog<>(rules[0], rules);
        dialog.initOwner(stage); dialog.setTitle("같은 PC 대전"); dialog.setHeaderText("대전 모드를 선택하세요.");
        styleDialog(dialog.getDialogPane(), "difficulty-dialog");
        dialog.showAndWait().ifPresent(rule -> {
            var difficulty = new ChoiceDialog<>(lastSelectedDifficulty, Difficulty.values());
            difficulty.initOwner(stage); difficulty.setTitle("대전 난이도"); difficulty.setHeaderText("두 플레이어에게 같은 난이도를 적용합니다.");
            styleDialog(difficulty.getDialogPane(), "difficulty-dialog");
            difficulty.showAndWait().ifPresent(selected -> {
                lastSelectedDifficulty = selected;
                showVersus(VersusConfig.of(rule, selected));
            });
        });
    }

    private void showVersus(VersusConfig config) {
        var renderer = new CanvasBoardRenderer();
        renderer.setPalette(BlockPalette.of(settings.isColorBlindMode()));
        LocalVersusView view = new LocalVersusView(
                new LocalVersusMatch(config, createVersusEngine(config), createVersusEngine(config)), renderer,
                () -> showVersus(config), this::showStartMenu);
        view.setOnFinished(result -> AchievementToast.showAll(stage, achievements.recordVersusResult(result)));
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
                this::chooseDifficulty, this::showScoreboard, this::showStartMenu);
        showScreen(view);
        view.requestMenuFocus();
    }

    private void chooseDifficulty(GameMode mode) {
        ChoiceDialog<Difficulty> dialog = new ChoiceDialog<>(lastSelectedDifficulty, Difficulty.values());
        dialog.initOwner(scene.getWindow());
        dialog.setTitle("게임 난이도 선택");
        dialog.setHeaderText(mode + " 모드의 난이도를 선택하세요.");
        dialog.setContentText("난이도");
        styleDialog(dialog.getDialogPane(), "difficulty-dialog");
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).setText("게임 시작");
        dialog.showAndWait().ifPresent(difficulty -> {
            lastSelectedDifficulty = difficulty;
            showScreen(createGameView(new GameConfig(mode, difficulty)));
        });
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
