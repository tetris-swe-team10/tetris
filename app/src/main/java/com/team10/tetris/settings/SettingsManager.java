package com.team10.tetris.settings;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.EnumMap;
import java.util.Objects;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.input.GameKeyBindings;
import javafx.scene.input.KeyCode;

/** 게임 설정을 파일에 저장하고 다음 실행 때 불러온다. */
public class SettingsManager {

    /** 색맹 모드 설정 키. 값은 true 또는 false. */
    public static final String COLOR_BLIND_MODE_KEY = "colorBlindMode";

    private final Path filePath;

    public SettingsManager() {
        this(
                Path.of(
                        System.getProperty("user.home"),
                        ".team10-tetris",
                        "settings.properties"
                )
        );
    }

    public SettingsManager(Path filePath) {
        this.filePath = filePath;
    }

    /** 설정 파일이 들어 있는 폴더. 같은 폴더에 프로필 파일을 둔다(테스트는 임시 폴더라 서로 섞이지 않는다). */
    public Path directory() {
        return filePath.toAbsolutePath().getParent();
    }

    /** 색맹 모드 값을 저장한다. 파일에 있던 다른 설정은 그대로 둔다. */
    public void saveColorBlindMode(boolean colorBlindMode) throws IOException {
        Properties properties;

        try {
            properties = load();
        } catch (IOException | IllegalArgumentException exception) {
            // 기존 파일이 깨져 있으면 새로 쓴다
            properties = new Properties();
        }

        properties.setProperty(
                COLOR_BLIND_MODE_KEY,
                String.valueOf(colorBlindMode)
        );

        write(properties);
    }

    /** 마지막으로 고른 난이도 키. 값은 {@link Difficulty} 이름. */
    public static final String DIFFICULTY_KEY = "difficulty";

    /** 마지막으로 고른 난이도를 저장한다. 파일에 있던 다른 설정은 그대로 둔다. */
    public void saveDifficulty(Difficulty difficulty) throws IOException {
        Properties properties;
        try { properties = load(); }
        catch (IOException | IllegalArgumentException exception) { properties = new Properties(); }
        properties.setProperty(DIFFICULTY_KEY, Objects.requireNonNull(difficulty).name());
        write(properties);
    }

    /** 저장된 난이도. 파일이 없거나 값이 잘못됐으면 Normal. */
    public Difficulty loadDifficulty() {
        try { return readEnum(load(), DIFFICULTY_KEY, Difficulty.NORMAL); }
        catch (IOException | IllegalArgumentException exception) { return Difficulty.NORMAL; }
    }

    public SettingsData loadSettings() {
        Properties properties;
        try { properties = load(); }
        catch (IOException | IllegalArgumentException exception) { return SettingsData.defaults(); }
        GameKeyBindings keys;
        try {
            EnumMap<GameCommand, KeyCode> mapping = new EnumMap<>(GameCommand.class);
            for (GameCommand action : GameKeyBindings.ACTIONS) {
                KeyCode fallback = GameKeyBindings.defaults().keyFor(action);
                try { mapping.put(action, KeyCode.valueOf(properties.getProperty("key." + action.name(), fallback.name()).trim())); }
                // 잘못된 키만 기본값으로. 그 기본값이 다른 사용자 지정 키와 겹치면 아래 생성자가 거절해 전부 기본값이 된다(겹친 키 설정이 남는 것보다 안전해서 의도한 동작).
                catch (IllegalArgumentException exception) { mapping.put(action, fallback); }
            }
            keys = new GameKeyBindings(mapping);
        } catch (IllegalArgumentException exception) { keys = GameKeyBindings.defaults(); }
        int lines = 1;
        try { lines = Integer.parseInt(properties.getProperty("demoItemLines", "1").trim()); }
        catch (NumberFormatException ignored) { }
        if (lines < 1 || lines > 100) lines = 1;
        return new SettingsData(Boolean.parseBoolean(properties.getProperty(COLOR_BLIND_MODE_KEY, "false").trim()),
                // 낙하 속도 선택은 설정 화면에서 없앴다(요구사항에 없음). 예전 파일의 값은 무시하고 기본 속도로 이행한다.
                DropSpeed.NORMAL,
                readEnum(properties, "displayMode", DisplayMode.WINDOWED),
                Boolean.parseBoolean(properties.getProperty("demoMode", "false").trim()), lines, keys,
                Boolean.parseBoolean(properties.getProperty("screenShake", "true").trim()),
                readVolume(properties, "bgmVolume", SettingsData.DEFAULT_BGM_VOLUME),
                readVolume(properties, "effectVolume", SettingsData.DEFAULT_EFFECT_VOLUME),
                readVolume(properties, "attackVolume", SettingsData.DEFAULT_ATTACK_VOLUME));
    }

    private static int readVolume(Properties properties, String name, int fallback) {
        try {
            int value = Integer.parseInt(properties.getProperty(name, "").trim());
            return value < 0 || value > 100 ? fallback : value;
        } catch (NumberFormatException exception) { return fallback; }
    }

    /** 음량 세 값만 저장한다. 파일에 있던 다른 설정은 그대로 둔다. */
    public void saveVolumes(int bgm, int effect, int attack) throws IOException {
        Properties properties;
        try { properties = load(); }
        catch (IOException | IllegalArgumentException exception) { properties = new Properties(); }
        properties.setProperty("bgmVolume", Integer.toString(bgm));
        properties.setProperty("effectVolume", Integer.toString(effect));
        properties.setProperty("attackVolume", Integer.toString(attack));
        write(properties);
    }

    private static <E extends Enum<E>> E readEnum(Properties properties, String name, E fallback) {
        try { return Enum.valueOf(fallback.getDeclaringClass(), properties.getProperty(name, fallback.name()).trim()); }
        catch (IllegalArgumentException exception) { return fallback; }
    }

    public void saveSettings(SettingsData data) throws IOException {
        saveSettings(data, null);
    }

    /**
     * 설정과 난이도를 파일 한 번 쓰기로 함께 저장한다(설정 초기화가 반쯤만 저장되는 일을 막는다).
     * {@code difficulty}가 null이면 저장된 난이도는 그대로 둔다.
     */
    public void saveSettings(SettingsData data, Difficulty difficulty) throws IOException {
        Properties properties;
        try { properties = load(); }
        catch (IOException | IllegalArgumentException exception) { properties = new Properties(); }
        if (difficulty != null) properties.setProperty(DIFFICULTY_KEY, difficulty.name());
        properties.setProperty(COLOR_BLIND_MODE_KEY, Boolean.toString(data.colorBlindMode()));
        properties.setProperty("dropSpeed", data.dropSpeed().name());
        properties.setProperty("displayMode", data.displayMode().name());
        properties.setProperty("demoMode", Boolean.toString(data.demoMode()));
        properties.setProperty("screenShake", Boolean.toString(data.screenShake()));
        properties.setProperty("demoItemLines", Integer.toString(data.demoItemLines()));
        properties.setProperty("bgmVolume", Integer.toString(data.bgmVolume()));
        properties.setProperty("effectVolume", Integer.toString(data.effectVolume()));
        properties.setProperty("attackVolume", Integer.toString(data.attackVolume()));
        for (GameCommand action : GameKeyBindings.ACTIONS)
            properties.setProperty("key." + action.name(), data.keyBindings().keyFor(action).name());
        write(properties);
    }

    private void write(Properties properties) throws IOException {
        com.team10.tetris.io.AtomicFile.store(filePath, properties, "Tetris settings", false);
    }

    private Properties load() throws IOException {
        Properties properties = new Properties();

        if (!Files.exists(filePath)) {
            return properties;
        }

        try (Reader reader = Files.newBufferedReader(
                filePath,
                StandardCharsets.UTF_8
        )) {
            properties.load(reader);
        }

        return properties;
    }
}
