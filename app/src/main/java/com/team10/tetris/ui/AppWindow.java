package com.team10.tetris.ui;

import java.util.Objects;

import com.team10.tetris.App;
import com.team10.tetris.settings.DisplayMode;

import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

/** 관리 중인 화면을 창에 표시하고 화면 모드와 크기를 적용한다. */
public final class AppWindow {
    private static final int WINDOW_WIDTH = 960;
    private static final int WINDOW_HEIGHT = 640;
    private static final double PORTRAIT_MIN_HEIGHT = 560, PORTRAIT_MAX_HEIGHT = 1200;

    private final Stage stage;
    private Scene scene;
    private Parent currentScreen;
    private DisplayMode displayMode;

    public AppWindow(Stage stage) {
        this.stage = Objects.requireNonNull(stage);
    }

    public void open(Parent startScreen, DisplayMode mode) {
        currentScreen = startScreen;
        scene = new Scene(startScreen, WINDOW_WIDTH, WINDOW_HEIGHT);
        addStylesheet("start-screen.css");
        addStylesheet("settings.css");
        stage.setTitle("Tetris");
        stage.setMinWidth(800);
        stage.setMinHeight(560);
        stage.setScene(scene);
        stage.show();
        applyDisplayMode(mode);
        rewrapCurrentScreen();
    }

    private void addStylesheet(String name) {
        scene.getStylesheets().add(Objects.requireNonNull(
                App.class.getResource("/com/team10/tetris/" + name)).toExternalForm());
    }

    public void applyDisplayMode(DisplayMode mode) {
        displayMode = mode;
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

    public static double fitPortraitSceneHeight(double workWidth, double workHeight,
                                         double frameWidth, double frameHeight) {
        return Math.max(1, Math.min(PORTRAIT_MAX_HEIGHT,
                Math.min(workHeight - frameHeight, (workWidth - frameWidth) * 900 / 640)));
    }

    public void show(Parent screen) {
        currentScreen = screen;
        scene.setRoot(rootFor(screen, displayMode));
        screen.requestFocus();
    }

    /** 세로 모드면 화면을 {@link PortraitFrame}에 넣어, 창이 가로로 넓어져도(최대화) 세로 배치를 유지한다. */
    private Parent rootFor(Parent screen, DisplayMode mode) {
        if (mode == DisplayMode.PORTRAIT && screen instanceof Region region) {
            return new PortraitFrame(region);
        }
        return screen;
    }

    private void rewrapCurrentScreen() {
        if (scene == null || currentScreen == null) return;
        Parent root = scene.getRoot();
        boolean wrapped = root instanceof PortraitFrame;
        boolean wantWrapped = displayMode == DisplayMode.PORTRAIT && currentScreen instanceof Region;
        if (wrapped == wantWrapped) return;
        if (root instanceof PortraitFrame frame) frame.getChildren().clear();
        scene.setRoot(rootFor(currentScreen, displayMode));
        currentScreen.requestFocus();
    }
}
