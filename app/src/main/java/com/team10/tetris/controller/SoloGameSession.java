package com.team10.tetris.controller;

import com.team10.tetris.game.GameController;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.input.GameKeyInput;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.ui.GameLoop;

import java.util.function.IntConsumer;

/** 1인 게임의 타이머, 모델 명령, 일시정지 및 종료 흐름을 관리한다. */
public final class SoloGameSession {
    private static final int TIMER_STEP_MS = 50;

    private final GameEngine engine;
    private final GameController controller;
    private final GameLoop loop;
    private boolean settingsOpen;
    private boolean gameOverReported;

    public SoloGameSession(GameEngine engine, IntConsumer onFrame) {
        this.engine = engine;
        this.controller = new GameController(engine);
        this.loop = new GameLoop(TIMER_STEP_MS, onFrame);
    }

    public boolean isSettingsOpen() {
        return settingsOpen;
    }

    public void sceneChanged(boolean attached) {
        if (!attached) {
            loop.stop();
            return;
        }
        loop.resetClock();
        if (!engine.isGameOver() && !settingsOpen) loop.start();
    }

    public void handle(GameKeyInput.Action.Command command) {
        controller.handle(command.command());
    }

    public void handle(GameKeyInput.Action.DemoItem item) {
        engine.requestDemoItem(item.number());
    }

    public boolean requestDemo(int shortcut) {
        return (shortcut == 6 || shortcut == 7) && engine.requestDemoClear(shortcut == 6 ? 1 : 4);
    }

    public void advance(int elapsedMs) {
        controller.advance(elapsedMs);
    }

    public GameSnapshot snapshot() {
        return controller.snapshot();
    }

    public void applySettings(GameSettings settings) {
        engine.configureDemoItems(settings.isDemoMode(), settings.getDemoItemLines());
    }

    public boolean openSettings() {
        if (engine.isGameOver() || settingsOpen) return false;
        settingsOpen = true;
        loop.stop();
        controller.pause();
        loop.resetClock();
        return true;
    }

    public void returnFromSettings(boolean attached) {
        settingsOpen = false;
        if (!engine.isGameOver()) {
            controller.resume();
            if (attached) loop.start();
        }
        loop.resetClock();
    }

    public boolean reportGameOver() {
        if (!engine.isGameOver() || gameOverReported) return false;
        gameOverReported = true;
        loop.stop();
        return true;
    }

    public boolean pauseForResult() {
        boolean resume = !engine.isPaused() && !engine.isGameOver();
        controller.pause();
        return resume;
    }

    public void returnFromResult(boolean resume) {
        if (resume) controller.resume();
        loop.resetClock();
    }
}
