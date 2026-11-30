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

    @Test void allSavePathsBackUpMalformedOriginalAndAllowFutureSaves() throws Exception {
        String original = "key.LEFT=A\ndisplayMode=PORTRAIT\nbgmVolume=" + "\\" + "uZZZZ\n";
        for (int operation = 0; operation < 5; operation++) {
            Path file = temp.resolve("settings-" + operation + ".properties");
            Files.writeString(file, original);
            var manager = new SettingsManager(file);
            switch (operation) {
                case 0 -> manager.saveColorBlindMode(true);
                case 1 -> manager.saveDifficulty(Difficulty.HARD);
                case 2 -> manager.saveVolumes(10, 20, 30);
                case 3 -> manager.saveSettings(SettingsData.defaults());
                case 4 -> manager.saveSettings(SettingsData.defaults(), Difficulty.NORMAL);
            }
            java.util.List<Path> backups;
            try (var files = Files.list(temp)) {
                backups = files.filter(p -> p.getFileName().toString().startsWith(file.getFileName() + ".broken-")).toList();
            }
            assertEquals(1, backups.size());
            assertEquals(original, Files.readString(backups.getFirst()));
            manager.saveDifficulty(Difficulty.EASY);
            assertEquals(Difficulty.EASY, new SettingsManager(file).loadDifficulty());
            try (var reader = Files.newBufferedReader(file)) {
                assertDoesNotThrow(() -> new java.util.Properties().load(reader));
            }
        }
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
