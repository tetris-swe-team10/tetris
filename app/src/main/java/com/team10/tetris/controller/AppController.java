package com.team10.tetris.controller;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;

import com.team10.tetris.App;
import com.team10.tetris.audio.MenuMusic;
import com.team10.tetris.achievement.AchievementManager;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.versus.AiLevel;
import com.team10.tetris.game.versus.LocalVersusMatch;
import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.game.versus.VersusAi;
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
import com.team10.tetris.ui.V13Dialog;
import com.team10.tetris.ui.GameOverView;
import com.team10.tetris.ui.GameView;
import com.team10.tetris.ui.AchievementToast;
import com.team10.tetris.ui.BlockPalette;
import com.team10.tetris.ui.LocalVersusView;
import com.team10.tetris.ui.ScoreboardView;
import com.team10.tetris.ui.StartupIntro;
import com.team10.tetris.ui.BlockWallTransition;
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
import javafx.stage.WindowEvent;
import javafx.scene.media.MediaException;

/** 화면 전환과 사용자 흐름을 담당하는 애플리케이션 컨트롤러. */
public final class AppController {
    private static final System.Logger LOGGER = System.getLogger(AppController.class.getName());
    private static final int WINDOW_WIDTH = 960;
    private static final int WINDOW_HEIGHT = 640;

    private final Stage stage;
    private final GameSettings settings;
    private final ScoreboardManager scoreboardManager;
    private final AchievementManager achievements;
    private final MenuMusic menuMusic = new MenuMusic();
    private Scene scene;
    private double windowFrameWidth;
    private double windowFrameHeight;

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

    /** 시작 메뉴를 바로 표시한다. */
    public void start() {
        start(false);
    }

    /** 앱 진입 시 필요하면 시작 메뉴 앞에 인트로를 재생한다. */
    public void start(boolean playIntro) {
        StartScreen startScreen = createStartScreen();
        StartupIntro intro = playIntro ? createStartupIntro() : null;
        scene = new Scene(intro == null ? startScreen : intro, WINDOW_WIDTH, WINDOW_HEIGHT, javafx.scene.paint.Color.BLACK);
        menuMusic.setVolume(settings.getBgmVolume() / 100.0);
        settings.bgmVolumeProperty().addListener((observable, previous, volume) -> menuMusic.setVolume(volume.intValue() / 100.0));
        scene.rootProperty().addListener((observable, previous, current) -> menuMusic.updateForScreen(current));
        scene.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
            Parent root = scene.getRoot();
            if (!settings.isDemoMode() || event.isAltDown() || event.isControlDown()
                    || event.isMetaDown() || event.isShiftDown()
                    || event.getTarget() instanceof javafx.scene.control.TextInputControl) return;
            if (!(root instanceof GameView || root instanceof LocalVersusView
                    || root instanceof com.team10.tetris.p2p.P2pGameView
                    || root instanceof com.team10.tetris.multi.MultiGameView)) return;
            if (event.getCode() == javafx.scene.input.KeyCode.DIGIT9
                    || event.getCode() == javafx.scene.input.KeyCode.NUMPAD9) {
                menuMusic.playDemoTrack();
                event.consume();
            }
        });
        stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> {
            if (intro != null) intro.close();
            menuMusic.close();
        });
        addStylesheet("start-screen.css");
        addStylesheet("settings.css");
        stage.setTitle("Tetris");
        stage.setMinWidth(800);
        stage.setMinHeight(560);
        stage.setScene(scene);
        stage.show();
        windowFrameWidth = Math.max(0, stage.getWidth() - scene.getWidth());
        windowFrameHeight = Math.max(0, stage.getHeight() - scene.getHeight());
        applyDisplayMode(settings.getDisplayMode());
        if (intro == null) {
            menuMusic.updateForScreen(startScreen);
            startScreen.requestMenuFocus();
        } else {
            intro.play();
        }
    }

    private StartupIntro createStartupIntro() {
        try {
            return new StartupIntro(this::fadeInStartMenu);
        } catch (IOException | MediaException exception) {
            LOGGER.log(System.Logger.Level.WARNING, "시작 인트로를 열 수 없어 메뉴로 이동합니다.", exception);
            return null;
        }
    }

    private void fadeInStartMenu() {
        StartScreen menu = createStartScreen();
        menu.setOpacity(0);
        showScreen(menu);
        menu.requestMenuFocus();
        var fade = new javafx.animation.FadeTransition(javafx.util.Duration.millis(650), menu);
        fade.setToValue(1);
        fade.play();
    }

    private void addStylesheet(String name) {
        scene.getStylesheets().add(Objects.requireNonNull(
                App.class.getResource("/com/team10/tetris/" + name)).toExternalForm());
    }

    private StartScreen createStartScreen() {
        StartScreen[] self = new StartScreen[1];
        self[0] = new StartScreen(Map.of(
                StartMenuAction.START_GAME, this::showModeSelection,
                StartMenuAction.LOCAL_VERSUS, this::showVersusSelection,
                StartMenuAction.P2P_VERSUS, this::showP2pConnect,
                StartMenuAction.AI_VERSUS, () -> self[0].openAiDialog(this::showAiVersus),
                StartMenuAction.OPEN_SETTINGS, this::showSettingsScreen,
                StartMenuAction.OPEN_SHOP, this::showShop,
                StartMenuAction.OPEN_SCOREBOARD, this::showScoreboard,
                StartMenuAction.EXIT, Platform::exit), MenuKeyBindings.defaults());
        return self[0];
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
        chat.setMyNickname(settings.getNickname()); // 상대에게 내 닉네임을 알린다(대기실·게임·채팅 줄에 표시)
        ConnectionChannel channel = chat;
        P2pGameLauncher launcher = new P2pGameScreenLauncher(this::showScreen, settings.getKeyBindings(), settings.isColorBlindMode(),
                outcome -> {
                    menuMusic.pause();
                    AchievementToast.showAll(stage, achievements.recordP2pResult(outcome));
                }, chat).withAttackVolume(settings::getAttackVolume).withEffectVolume(settings::getEffectVolume)
                .withScreenShake(settings::isScreenShake)
                .withFinalScore(score -> rewardPoints(com.team10.tetris.shop.ShopRules.pointsForScore(score)))
                .withSettingsWindow(settings, this::applyDisplayMode); // 게임 중 ESC 설정 창·기권(#201)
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
                settings.isColorBlindMode()).withEffectVolume(settings::getEffectVolume)
                .withScreenShake(settings::isScreenShake).withAttackVolume(settings::getAttackVolume)
                .withCharacterSkin(() -> com.team10.tetris.shop.SkinCatalog.characterOf(settings.getProfile()))
                .withSettingsWindow(settings, this::applyDisplayMode);
        MultiLobbyFlow lobby = new MultiLobbyFlow(channel, myId, server, launcher);
        launcher.withDemoMode(settings::isDemoMode);
        launcher.withChat(new com.team10.tetris.multi.RoomChatFeed(lobby.chat()));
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
            settings.setDifficulty(config.difficulty());
            showVersus(config);
        }, this::showStartMenu, settings.getDifficulty());
        showScreen(view);
        view.requestMenuFocus();
    }

    private void showAiVersus(AiLevel level) {
        var config = VersusConfig.of(VersusRule.NORMAL, com.team10.tetris.game.Difficulty.NORMAL);
        var renderer = new CanvasBoardRenderer();
        renderer.setPalette(BlockPalette.of(settings.isColorBlindMode()));
        var view = new LocalVersusView(
                new LocalVersusMatch(config, createVersusEngine(config), createVersusEngine(config)), renderer,
                () -> showAiVersus(level), this::showStartMenu);
        view.setAi(new VersusAi(PlayerSide.PLAYER2, level, new java.util.Random()), settings.getKeyBindings());
        view.setOnFinished(result -> menuMusic.pause());
        view.setAttackVolume(settings::getAttackVolume);
        view.setEffectVolume(settings::getEffectVolume);
        view.setScreenShake(settings::isScreenShake);
        showScreen(view);
    }

    private void showVersus(VersusConfig config) {
        var renderer = new CanvasBoardRenderer(true);
        renderer.setPalette(BlockPalette.of(settings.isColorBlindMode()));
        LocalVersusView view = new LocalVersusView(
                new LocalVersusMatch(config, createVersusEngine(config), createVersusEngine(config)), renderer,
                () -> showVersus(config), this::showStartMenu);
        view.setDisplayMode(settings::getDisplayMode);
        view.setOnFinished(result -> menuMusic.pause());
        view.setAttackVolume(settings::getAttackVolume);
        view.setEffectVolume(settings::getEffectVolume);
        view.setScreenShake(settings::isScreenShake);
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
                    if (scene.getRoot() instanceof ModeSelectionScreen selection) {
                        startSoloGame(selection, new GameConfig(mode, difficulty));
                    }
                }, this::showScoreboard, this::showStartMenu, settings.getDifficulty());
        showScreen(view);
        view.requestMenuFocus();
    }

    private void startSoloGame(ModeSelectionScreen selection, GameConfig config) {
        settings.setDifficulty(config.difficulty());
        StackPane entrance = new StackPane();
        GameView game = createGameView(config);
        game.deferStart();
        BlockWallTransition wall = new BlockWallTransition(
                () -> entrance.getChildren().set(0, game),
                () -> {
                    entrance.getChildren().remove(game);
                    game.finishEntrance();
                    showScreen(game);
                });
        scene.setRoot(entrance);
        entrance.getChildren().addAll(selection, wall);
        wall.play();
    }

    private GameView createGameView(GameConfig config) {
        GameEngine engine = new GameEngine(config);
        GameView view = new GameView(engine, settings);
        view.setOnSettingsRequested(() -> showPauseSettings(view));
        view.setOnMainMenuRequested(this::showStartMenu);
        view.setOnGameOver(() -> showGameOver(view.getScore(), engine.getTotalClearedLines(), config, engine.snapshot(), view.getPlayTimeMs()));
        return view;
    }

    private void showShop() {
        showScreen(new com.team10.tetris.shop.ShopScreen(settings, this::showStartMenu));
    }

    /** 점수를 쌓고 알림을 띄운다(받을 게 없으면 아무것도 하지 않는다). */
    private void rewardPoints(int points) {
        if (points <= 0) return;
        settings.updateProfile(profile -> com.team10.tetris.shop.ShopRules.earn(profile, points));
        AchievementToast.showPoints(stage, points);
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
                }, gameView::exitToMainMenu);
        layeredGame.getChildren().addAll(gameView, settingsPane);
        showScreen(layeredGame);
        settingsPane.requestFocus();
    }

    private void applyDisplayMode(DisplayMode mode) {
        stage.setFullScreenExitHint("");
        stage.setFullScreenExitKeyCombination(javafx.scene.input.KeyCombination.NO_MATCH);
        stage.setFullScreen(mode == DisplayMode.FULL_SCREEN);
        if (mode == DisplayMode.FULL_SCREEN) return;
        if (mode == DisplayMode.PORTRAIT) {
            stage.setMaximized(false);
            var screens = javafx.stage.Screen.getScreensForRectangle(stage.getX(), stage.getY(),
                    Math.max(1, stage.getWidth()), Math.max(1, stage.getHeight()));
            var area = (screens.isEmpty() ? javafx.stage.Screen.getPrimary() : screens.getFirst()).getVisualBounds();
            double height = com.team10.tetris.ui.AppWindow.fitPortraitSceneHeight(area.getWidth(), area.getHeight(),
                    windowFrameWidth, windowFrameHeight);
            double width = height * 640 / 900;
            stage.setMinWidth(Math.min(560 * 640.0 / 900, width) + windowFrameWidth);
            stage.setMinHeight(Math.min(560, height + windowFrameHeight));
            stage.setWidth(windowFrameWidth + width);
            stage.setHeight(windowFrameHeight + height);
            stage.setX(area.getMinX() + (area.getWidth() - stage.getWidth()) / 2);
            stage.setY(area.getMinY() + (area.getHeight() - stage.getHeight()) / 2);
        } else {
            stage.setMinWidth(800);
            stage.setMinHeight(560);
            stage.setWidth(windowFrameWidth + WINDOW_WIDTH);
            stage.setHeight(windowFrameHeight + WINDOW_HEIGHT);
        }
        if (mode != DisplayMode.PORTRAIT) stage.centerOnScreen();
    }

    /** 점수 초기화: V13 확인 창(3-3)에서 삭제를 고르면 기록을 지우고 완료 창(5-3)을 띄운다. 기본 선택은 취소다. */
    private void resetScores() {
        Runnable[] close = new Runnable[1];
        close[0] = showOverlay(V13Dialog.confirm("점수 초기화",
                "저장된 게임 기록을 모두 삭제합니다. 되돌릴 수 없어요. 계속할까요?", "취소", "삭제",
                () -> close[0].run(), () -> { close[0].run(); clearScores(); }));
    }

    private void clearScores() {
        Runnable[] close = new Runnable[1];
        V13Dialog result;
        try {
            scoreboardManager.clear();
            result = V13Dialog.notice("점수가 초기화되었습니다",
                    "저장된 게임 기록을 모두 지웠어요. 스코어보드가 비어 있는 상태로 돌아갑니다.", "확인", () -> close[0].run());
        } catch (IOException exception) {
            result = V13Dialog.notice("점수를 초기화하지 못했습니다.", String.valueOf(exception.getMessage()), "확인",
                    () -> close[0].run());
        }
        close[0] = showOverlay(result);
    }

    /** 지금 화면 위에 확인 창을 올린다. 창이 떠 있는 동안 키 입력은 창이 모두 받는다. 돌려주는 닫기 동작은 원래 화면을 되돌린다. */
    private Runnable showOverlay(V13Dialog dialog) {
        Parent base = scene.getRoot();
        StackPane host = new StackPane();
        scene.setRoot(host);
        host.getChildren().addAll(base, dialog.overlay());
        javafx.event.EventHandler<javafx.scene.input.KeyEvent> filter = event -> {
            dialog.handleKey(event.getCode());
            event.consume();
        };
        host.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, filter);
        return () -> {
            host.removeEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, filter);
            host.getChildren().clear();
            scene.setRoot(base);
            base.requestFocus();
        };
    }

    private void showGameOver(int score, int clearedLines, GameConfig config, GameSnapshot finalBoard, long playTimeMs) {
        GameOverView view = new GameOverView(scoreboardManager, settings.getDisplayMode(),
                com.team10.tetris.shop.SkinCatalog.backgroundOf(settings.getProfile()));
        view.setOnRestart(() -> showScreen(createGameView(config)));
        view.setOnMainMenu(this::showStartMenu);
        view.setOnQuit(Platform::exit);
        showScreen(view);
        view.showResult(score, clearedLines, config, finalBoard, playTimeMs);
        AchievementToast.showAll(stage, achievements.recordScore(score));
        rewardPoints(com.team10.tetris.shop.ShopRules.pointsForScore(score));
    }

    private void showScreen(Parent screen) {
        scene.setRoot(screen);
        screen.requestFocus();
    }
}
