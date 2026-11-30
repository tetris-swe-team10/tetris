package com.team10.tetris.settings;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import com.team10.tetris.game.Difficulty;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsReadFailureTest {
    @TempDir Path temp;

    @Test void allSavePathsPreserveMalformedOriginal() throws Exception {
        Path file = temp.resolve("settings.properties");
        String original = "key.LEFT=A\ndisplayMode=PORTRAIT\nbgmVolume=" + "\\" + "uZZZZ\n";
        Files.writeString(file, original);
        var manager = new SettingsManager(file);
        assertThrows(IOException.class, () -> manager.saveColorBlindMode(true));
        assertThrows(IOException.class, () -> manager.saveDifficulty(Difficulty.HARD));
        assertThrows(IOException.class, () -> manager.saveVolumes(10, 20, 30));
        assertThrows(IOException.class, () -> manager.saveSettings(SettingsData.defaults()));
        assertThrows(IOException.class, () -> manager.saveSettings(SettingsData.defaults(), Difficulty.NORMAL));
        assertEquals(original, Files.readString(file));
    }

    @Test void ioReadFailureDoesNotReplaceTheOriginalPath() throws Exception {
        Path file = Files.createDirectory(temp.resolve("settings.properties"));
        Path marker = Files.writeString(file.resolve("keep"), "original");
        var manager = new SettingsManager(file);
        assertThrows(IOException.class, () -> manager.saveColorBlindMode(true));
        assertThrows(IOException.class, () -> manager.saveDifficulty(Difficulty.EASY));
        assertThrows(IOException.class, () -> manager.saveVolumes(10, 20, 30));
        assertThrows(IOException.class, () -> manager.saveSettings(SettingsData.defaults()));
        assertEquals("original", Files.readString(marker));
    }
}
