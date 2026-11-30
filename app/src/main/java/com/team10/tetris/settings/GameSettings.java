package com.team10.tetris.settings;

import java.io.IOException;
import java.util.Objects;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.profile.GuestProfile;
import com.team10.tetris.profile.LocalProfileStore;
import com.team10.tetris.profile.Nickname;
import com.team10.tetris.profile.ProfileStore;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;

/** 모든 설정 화면과 게임이 공유하는 설정 상태. */
public final class GameSettings {
    private final SettingsManager settingsManager;
    private final ProfileStore profileStore;
    private GuestProfile profile;
    private final BooleanProperty colorBlindMode =
            new SimpleBooleanProperty(this, "colorBlindMode", false);

    private final IntegerProperty bgmVolume =
            new SimpleIntegerProperty(this, "bgmVolume", SettingsData.DEFAULT_BGM_VOLUME);
    private int effectVolume = SettingsData.DEFAULT_EFFECT_VOLUME;
    private int attackVolume = SettingsData.DEFAULT_ATTACK_VOLUME;

    private DropSpeed dropSpeed = DropSpeed.NORMAL;
    private DisplayMode displayMode = DisplayMode.WINDOWED;
    private boolean demoMode;
    private boolean screenShake = true;
    private boolean loading;
    private int demoItemLines = 1;
    private final ObjectProperty<GameKeyBindings> keyBindings = new SimpleObjectProperty<>(GameKeyBindings.defaults());
    private Difficulty difficulty = Difficulty.NORMAL;

    public GameKeyBindings getKeyBindings() { return keyBindings.get(); }
    /** 설정 화면의 키 안내가 바뀐 키를 바로 보여 주도록 관찰할 수 있게 한다. */
    public ObjectProperty<GameKeyBindings> keyBindingsProperty() { return keyBindings; }
    public void setKeyBindings(GameKeyBindings keys) { keyBindings.set(Objects.requireNonNull(keys)); }
    public SettingsData snapshot() {
        return new SettingsData(isColorBlindMode(), dropSpeed, displayMode, demoMode, demoItemLines, getKeyBindings(), screenShake,
                bgmVolume.get(), effectVolume, attackVolume);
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
            demoMode = data.demoMode(); demoItemLines = data.demoItemLines(); keyBindings.set(data.keyBindings());
            screenShake = data.screenShake();
            effectVolume = data.effectVolume(); attackVolume = data.attackVolume();
            bgmVolume.set(data.bgmVolume());
        } finally { loading = false; }
    }

    /** 설정창의 미저장 변경을 파일에 쓰지 않고 되돌린다. */
    void restore(SettingsData data) { apply(Objects.requireNonNull(data)); }

    void previewColorBlindMode(boolean value) {
        loading = true;
        try { colorBlindMode.set(value); }
        finally { loading = false; }
    }
    /** 음량(0~100). 바꾸면 바로 저장한다. 배경음은 값이 바뀔 때마다 알림을 받고, 효과음·공격음은 쓰는 쪽이 읽어 간다. */
    public IntegerProperty bgmVolumeProperty() { return bgmVolume; }
    public int getBgmVolume() { return bgmVolume.get(); }
    public void setBgmVolume(int volume) { setBgmVolume(volume, true); }

    /** @param save false면 값만 바꾸고 파일에는 쓰지 않는다(슬라이더를 끄는 동안). 끝나면 {@link #saveVolumes()}로 저장한다 */
    public void setBgmVolume(int volume, boolean save) { bgmVolume.set(checkVolume(volume)); if (save) saveVolumes(); }
    public int getEffectVolume() { return effectVolume; }
    public void setEffectVolume(int volume) { setEffectVolume(volume, true); }
    public void setEffectVolume(int volume, boolean save) { effectVolume = checkVolume(volume); if (save) saveVolumes(); }
    public int getAttackVolume() { return attackVolume; }
    public void setAttackVolume(int volume) { setAttackVolume(volume, true); }
    public void setAttackVolume(int volume, boolean save) { attackVolume = checkVolume(volume); if (save) saveVolumes(); }

    private static int checkVolume(int volume) {
        if (volume < 0 || volume > 100) throw new IllegalArgumentException("Expected volume 0..100");
        return volume;
    }

    /** 음량 세 값을 파일에 저장한다. */
    public void saveVolumes() {
        if (loading) return;
        try { settingsManager.saveVolumes(bgmVolume.get(), effectVolume, attackVolume); }
        catch (IOException exception) { System.err.println("음량 설정을 저장하지 못했습니다: " + exception.getMessage()); }
    }

    /** 이 PC의 게스트 프로필(처음 부를 때 읽거나 새로 만든다). 설정 초기화로는 바뀌지 않는다. */
    public GuestProfile getProfile() {
        if (profile == null) profile = profileStore.load();
        return profile;
    }

    public String getNickname() { return getProfile().nickname(); }

    /** 프로필을 바꾸고 바로 저장한다(점수·스킨). 저장에 실패해도 이번 실행에서는 바뀐 값을 쓴다. */
    public void updateProfile(java.util.function.UnaryOperator<GuestProfile> change) {
        GuestProfile changed = change.apply(getProfile());
        profile = changed;
        try { profileStore.save(changed); }
        catch (IOException exception) { System.err.println("프로필을 저장하지 못했습니다: " + exception.getMessage()); }
    }

    /** 닉네임을 바꾸고 바로 저장한다. 규칙({@link Nickname})에 맞지 않으면 IllegalArgumentException. */
    public void setNickname(String nickname) {
        GuestProfile changed = getProfile().withNickname(nickname);
        profile = changed;
        try { profileStore.save(changed); }
        catch (IOException exception) { System.err.println("프로필을 저장하지 못했습니다: " + exception.getMessage()); }
    }

    /**
     * 프로필을 저장하고 **저장에 성공했을 때만** 화면이 쓰는 캐시를 바꾼다. 실패하면 IOException을 그대로 던지고 캐시와 파일은 그대로다.
     * 상점 구매·장착 시 저장 성공을 확인해야 할 때 쓴다.
     * (저장 실패를 로그만 남기고 넘어가는 {@link #updateProfile}·{@link #setNickname}과 다르다.)
     */
    public void saveProfile(GuestProfile changed) throws IOException {
        profileStore.save(Objects.requireNonNull(changed));
        profile = changed;
    }

    /**
     * 설정·상점이 보는 캐시와 **같은 값을 읽고 쓰는** {@link ProfileStore}.
     * load는 {@link #getProfile}, save는 {@link #saveProfile}에 위임한다.
     */
    public ProfileStore profileStore() {
        return new ProfileStore() {
            @Override public GuestProfile load() { return getProfile(); }
            @Override public void save(GuestProfile changed) throws IOException { saveProfile(changed); }
        };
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
        this.profileStore = new LocalProfileStore(settingsManager.directory().resolve("profile.properties"));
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
