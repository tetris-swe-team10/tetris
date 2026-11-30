package com.team10.tetris.settings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SettingsManagerTest {

    @TempDir
    Path tempDir;

    private Path settingsFile() {
        return tempDir.resolve("settings.properties");
    }

    @Test
    void screenShakeIsOnByDefaultAndTheChoiceIsSaved() throws IOException {
        SettingsManager manager = new SettingsManager(settingsFile());
        assertTrue(manager.loadSettings().screenShake(), "파일이 없으면 켜짐");
        Files.writeString(settingsFile(), "colorBlindMode=true" + System.lineSeparator(), StandardCharsets.UTF_8);
        assertTrue(manager.loadSettings().screenShake(), "예전 파일에 값이 없으면 켜짐");
        GameSettings settings = new GameSettings(manager);
        settings.setScreenShake(false);
        settings.save();
        assertFalse(new SettingsManager(settingsFile()).loadSettings().screenShake());
        assertFalse(new GameSettings(new SettingsManager(settingsFile())).isScreenShake());
        settings.resetDefaults();
        assertTrue(settings.isScreenShake(), "기본값으로 되돌리면 켜짐");
    }

    @Test
    void oldDropSpeedInAnExistingFileIsMigratedToTheDefault() throws IOException {
        Files.writeString(settingsFile(), "dropSpeed=FAST" + System.lineSeparator(), StandardCharsets.UTF_8);
        assertEquals(DropSpeed.NORMAL, new SettingsManager(settingsFile()).loadSettings().dropSpeed());
        assertEquals(DropSpeed.NORMAL, new GameSettings(new SettingsManager(settingsFile())).getDropSpeed());
    }

    @Test
    void oneInvalidKeyKeepsTheOtherCustomKeys() throws IOException {
        Files.writeString(settingsFile(), "key.LEFT=A" + System.lineSeparator() + "key.RIGHT=NOT_A_KEY" + System.lineSeparator(),
                StandardCharsets.UTF_8);
        var keys = new SettingsManager(settingsFile()).loadSettings().keyBindings();
        assertEquals(javafx.scene.input.KeyCode.A, keys.keyFor(com.team10.tetris.game.GameCommand.LEFT));
        assertEquals(javafx.scene.input.KeyCode.RIGHT, keys.keyFor(com.team10.tetris.game.GameCommand.RIGHT));
    }

    @Test
    void colorBlindModeIsOffWhenFileDoesNotExist() {
        SettingsManager manager = new SettingsManager(settingsFile());

        assertFalse(manager.loadSettings().colorBlindMode());
    }

    @Test
    void savesAndLoadsColorBlindMode()
            throws IOException {

        SettingsManager manager = new SettingsManager(settingsFile());

        manager.saveColorBlindMode(true);
        assertTrue(manager.loadSettings().colorBlindMode());

        manager.saveColorBlindMode(false);
        assertFalse(manager.loadSettings().colorBlindMode());
    }

    @Test
    void savedValueIsLoadedOnNextRun()
            throws IOException {

        new SettingsManager(settingsFile()).saveColorBlindMode(true);

        // 다음 실행을 흉내 내기 위해 새 객체로 다시 읽음
        SettingsManager nextRun = new SettingsManager(settingsFile());

        assertTrue(nextRun.loadSettings().colorBlindMode());
    }

    @Test
    void createsParentDirectoriesWhenSaving()
            throws IOException {

        Path file = tempDir.resolve("nested").resolve("settings.properties");
        SettingsManager manager = new SettingsManager(file);

        manager.saveColorBlindMode(true);

        assertTrue(Files.exists(file));
        assertTrue(manager.loadSettings().colorBlindMode());
    }

    @Test
    void readsHandWrittenSettingsFile()
            throws IOException {

        Files.writeString(
                settingsFile(),
                "colorBlindMode=true\n",
                StandardCharsets.UTF_8
        );

        assertTrue(new SettingsManager(settingsFile()).loadSettings().colorBlindMode());
    }

    @Test
    void invalidValueIsTreatedAsOff()
            throws IOException {

        Files.writeString(
                settingsFile(),
                "colorBlindMode=yes please\n",
                StandardCharsets.UTF_8
        );

        assertFalse(new SettingsManager(settingsFile()).loadSettings().colorBlindMode());
    }

    @Test
    void unreadableFileIsTreatedAsOff()
            throws IOException {

        // 파일 자리에 폴더가 있으면 읽을 수 없음
        Files.createDirectories(settingsFile());

        assertFalse(new SettingsManager(settingsFile()).loadSettings().colorBlindMode());
    }

    @Test
    void savingKeepsOtherSettings()
            throws IOException {

        Files.writeString(
                settingsFile(),
                "screenSize=large\n",
                StandardCharsets.UTF_8
        );

        new SettingsManager(settingsFile()).saveColorBlindMode(true);

        String content = Files.readString(settingsFile(), StandardCharsets.UTF_8);

        assertTrue(content.contains("screenSize=large"));
        assertTrue(content.contains("colorBlindMode=true"));
    }
}
