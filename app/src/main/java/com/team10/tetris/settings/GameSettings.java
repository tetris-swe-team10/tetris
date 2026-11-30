package com.team10.tetris.settings;

import java.io.IOException;
import java.util.Objects;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.input.GameKeyBindings;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;

/** 모든 설정 화면과 게임이 공유하는 설정 상태. */
public final class GameSettings {
    private final SettingsManager settingsManager;
    private final BooleanProperty colorBlindMode =
            new SimpleBooleanProperty(this, "colorBlindMode", false);

    private DropSpeed dropSpeed = DropSpeed.NORMAL;
    private DisplayMode displayMode = DisplayMode.WINDOWED;
    private boolean demoMode;
    private boolean screenShake = true;
    private boolean loading;
    private int demoItemLines = 1;
    private GameKeyBindings keyBindings = GameKeyBindings.defaults();
    private Difficulty difficulty = Difficulty.NORMAL;

    public GameKeyBindings getKeyBindings() { return keyBindings; }
    public void setKeyBindings(GameKeyBindings keys) { keyBindings = Objects.requireNonNull(keys); }
    public SettingsData snapshot() {
        return new SettingsData(isColorBlindMode(), dropSpeed, displayMode, demoMode, demoItemLines, keyBindings, screenShake);
    }
    public void save() throws IOException { settingsManager.saveSettings(snapshot()); }
    public void resetDefaults() throws IOException {
        SettingsData defaults = SettingsData.defaults();
        settingsManager.saveSettings(defaults, Difficulty.NORMAL); // 한 번에 써서 실패하면 파일과 화면 모두 그대로
        apply(defaults);
        difficulty = Difficulty.NORMAL;
    }

    /** 마지막으로 고른 난이도. 다음 실행에서도 그대로 선택돼 있다. */
    public Difficulty getDifficulty() { return difficulty; }

    /** 게임 시작 때 고른 난이도를 기억하고 바로 파일에 저장한다. 저장에 실패해도 이번 실행에서는 유지한다. */
    public void setDifficulty(Difficulty value) {
        difficulty = Objects.requireNonNull(value);
        try {
            settingsManager.saveDifficulty(value);
        } catch (IOException exception) {
            System.err.println("난이도 설정을 저장하지 못했습니다: " + exception.getMessage());
        }
    }
    private void apply(SettingsData data) {
        loading = true;
        try {
            colorBlindMode.set(data.colorBlindMode());
            dropSpeed = data.dropSpeed(); displayMode = data.displayMode();
            demoMode = data.demoMode(); demoItemLines = data.demoItemLines(); keyBindings = data.keyBindings();
            screenShake = data.screenShake();
        } finally { loading = false; }
    }
    /** 설정창의 미저장 변경을 파일에 쓰지 않고 되돌린다. */
    void restore(SettingsData data) { apply(Objects.requireNonNull(data)); }

    void previewColorBlindMode(boolean value) {
        loading = true;
        try { colorBlindMode.set(value); }
        finally { loading = false; }
    }

    public int getDemoItemLines() { return demoItemLines; }
    public void setDemoItemLines(int lines) {
        if (lines < 1 || lines > 100) throw new IllegalArgumentException("Expected 1..100 lines");
        demoItemLines = lines;
    }
    public int getItemLineInterval() { return demoMode ? demoItemLines : 10; }

    public GameSettings() {
        this(new SettingsManager());
    }

    public GameSettings(SettingsManager settingsManager) {
        this.settingsManager = Objects.requireNonNull(settingsManager);
        apply(settingsManager.loadSettings());
        difficulty = settingsManager.loadDifficulty();
        colorBlindMode.addListener(
                (observable, oldValue, newValue) -> saveColorBlindMode(newValue));
    }

    public DropSpeed getDropSpeed() {
        return dropSpeed;
    }

    public void setDropSpeed(DropSpeed dropSpeed) {
        this.dropSpeed = Objects.requireNonNull(dropSpeed);
    }

    public DisplayMode getDisplayMode() {
        return displayMode;
    }

    public void setDisplayMode(DisplayMode displayMode) {
        this.displayMode = Objects.requireNonNull(displayMode);
    }

    public BooleanProperty colorBlindModeProperty() {
        return colorBlindMode;
    }

    public boolean isColorBlindMode() {
        return colorBlindMode.get();
    }

    public void setColorBlindMode(boolean colorBlindMode) {
        this.colorBlindMode.set(colorBlindMode);
    }

    /** 1인 게임에서 블록이 떨어질 때 화면을 위아래로 흔드는 효과. 기본값은 켜짐. */
    public boolean isScreenShake() { return screenShake; }
    public void setScreenShake(boolean screenShake) { this.screenShake = screenShake; }

    public boolean isDemoMode() {
        return demoMode;
    }

    public void setDemoMode(boolean demoMode) {
        this.demoMode = demoMode;
    }

    public int adjustDropInterval(int baseIntervalMs) {
        return dropSpeed.adjustInterval(baseIntervalMs);
    }

    private void saveColorBlindMode(boolean value) {
        if (loading) return;
        try {
            settingsManager.saveColorBlindMode(value);
        } catch (IOException exception) {
            System.err.println("색맹 모드 설정을 저장하지 못했습니다: " + exception.getMessage());
        }
    }
}
