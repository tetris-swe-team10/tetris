package com.team10.tetris.settings;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.input.GameKeyBindings;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

@Tag("ui")
class SettingsDraftUiTest {
    @TempDir Path temp;
    private interface Body { void run() throws Exception; }
    private static void fx(Body body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); }
        catch (IllegalStateException ready) { }
        var task = new FutureTask<Void>(() -> { body.run(); return null; });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    private static GameKeyBindings changedKeys() {
        var map = new java.util.EnumMap<>(GameKeyBindings.defaults().asMap());
        map.put(GameCommand.LEFT, KeyCode.A);
        return new GameKeyBindings(map);
    }

    private static Parent screen(int type, GameSettings settings, Runnable leave) {
        Parent root = switch (type) {
            case 0 -> new SettingsScreen(settings, mode -> {}, () -> {}, leave);
            case 1 -> new PauseSettingsPane(settings, mode -> {}, () -> {}, leave, leave);
            default -> new P2pSettingsPane(settings, mode -> {}, leave, leave);
        };
        new Scene(root, 960, 900);
        root.applyCss(); root.layout();
        return root;
    }

    private static void toggle(Parent root, boolean enabled) {
        root.lookupAll(".toggle-button").stream().map(ToggleButton.class::cast)
                .filter(b -> ("색맹 모드 " + (enabled ? "ON" : "OFF")).equals(b.getAccessibleText()))
                .findFirst().orElseThrow().fire();
    }

    private static void leave(Parent root, int type, boolean escape) {
        if (escape) root.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                false, false, false, false));
        else root.lookupAll(".button").stream().map(Button.class::cast)
                .filter(b -> b.getText().equals(type == 0 ? "시작 화면으로" : "게임 계속"))
                .findFirst().orElseThrow().fire();
    }

    @Test void everySettingsScreenDiscardsUnsavedKeysAndPreviewsOnButtonAndEscape() throws Exception {
        fx(() -> {
            for (int type = 0; type < 3; type++) for (boolean escape : new boolean[] {false, true}) {
                Path file = temp.resolve("cancel-" + type + "-" + escape + ".properties");
                var settings = new GameSettings(new SettingsManager(file));
                settings.save();
                var original = settings.snapshot();
                String originalFile = Files.readString(file);
                var exits = new AtomicInteger();
                Parent root = screen(type, settings, exits::incrementAndGet);
                settings.setKeyBindings(changedKeys());
                toggle(root, true);
                @SuppressWarnings("unchecked") var modes = (ComboBox<DisplayMode>)root.lookup(".combo-box");
                modes.setValue(DisplayMode.PORTRAIT);
                for (var slider : root.lookupAll(".volume-slider")) ((Slider)slider).setValue(50);
                assertEquals(KeyCode.A, settings.getKeyBindings().keyFor(GameCommand.LEFT));
                assertTrue(settings.isColorBlindMode());
                assertEquals(originalFile, Files.readString(file), "미리보기는 파일에 쓰지 않는다");
                leave(root, type, escape);
                assertEquals(1, exits.get());
                assertEquals(original, settings.snapshot());
                assertEquals(originalFile, Files.readString(file));
            }
        });
    }

    @Test void savingSetsTheCheckpointAndLaterUnsavedChangesAreDiscarded() throws Exception {
        fx(() -> {
            for (int type = 0; type < 3; type++) {
                Path file = temp.resolve("save-" + type + ".properties");
                var settings = new GameSettings(new SettingsManager(file));
                Parent root = screen(type, settings, () -> {});
                settings.setKeyBindings(changedKeys());
                toggle(root, true);
                ((Button)root.lookup("#save-settings")).fire();
                var saved = settings.snapshot();
                settings.setKeyBindings(GameKeyBindings.defaults());
                toggle(root, false);
                leave(root, type, true);
                assertEquals(saved, settings.snapshot());
                var reloaded = new GameSettings(new SettingsManager(file));
                assertEquals(saved.keyBindings().asMap(), reloaded.getKeyBindings().asMap());
                assertEquals(saved.colorBlindMode(), reloaded.isColorBlindMode());
            }
        });
    }

    @Test void failedSaveDoesNotTurnDraftKeysIntoCommittedKeys() throws Exception {
        fx(() -> {
            Path file = temp.resolve("blocked.properties");
            Files.createDirectory(file);
            Files.writeString(file.resolve("keep"), "occupied");
            var settings = new GameSettings(new SettingsManager(file));
            var original = settings.snapshot();
            Parent root = screen(0, settings, () -> {});
            settings.setKeyBindings(changedKeys());
            ((Button)root.lookup("#save-settings")).fire();
            assertTrue(((Label)root.lookup("#settings-save-status")).getText().contains("못했습니다"));
            leave(root, 0, false);
            assertEquals(original, settings.snapshot());
            assertEquals("occupied", Files.readString(file.resolve("keep")));
        });
    }
}
