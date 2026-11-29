package com.team10.tetris.settings;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.input.GameKeyBindings;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 설정 화면 오른쪽의 키 안내가 지금 설정된 게임 키를 보여 주고, 키를 바꾸면 바로 따라 바뀌는지 확인한다. */
@Tag("ui")
class SettingsKeysPanelUiTest {
    @TempDir Path temp;

    private static void onFx(Runnable body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { body.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static List<String> texts(SettingsPreview preview) {
        return preview.lookupAll(".label").stream().map(node -> ((Label) node).getText()).toList();
    }

    @Test
    void previewShowsGameKeysAndFollowsKeyChanges() throws Exception {
        onFx(() -> {
            GameSettings settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
            SettingsPreview preview = new SettingsPreview(settings);
            new javafx.scene.Scene(new javafx.scene.layout.StackPane(preview), 400, 700); // 화면에 붙어 있는 동안 변경을 따라간다
            List<String> before = texts(preview);
            assertTrue(before.containsAll(List.of("←", "→", "↑", "↓", "왼쪽 이동", "회전", "바로 내리기", "보관", "일시정지")), before.toString());
            assertFalse(before.contains("항목 이동"), "메뉴 키 안내는 이 패널에 없다");

            var map = new EnumMap<>(settings.getKeyBindings().asMap());
            map.put(GameCommand.LEFT, KeyCode.A);
            map.put(GameCommand.RIGHT, KeyCode.D);
            map.put(GameCommand.ROTATE, KeyCode.W);
            map.put(GameCommand.DOWN, KeyCode.S);
            settings.setKeyBindings(new GameKeyBindings(map));

            List<String> after = texts(preview);
            assertTrue(after.containsAll(List.of("A", "D", "W", "S")), after.toString());
            assertFalse(after.contains("←"), "바뀐 뒤에는 예전 키가 남지 않는다");
        });
    }

    @Test
    void previewStopsFollowingKeyChangesAfterItLeavesTheScreenAndCatchesUpWhenItReturns() throws Exception {
        onFx(() -> {
            GameSettings settings = new GameSettings(new SettingsManager(temp.resolve("settings2.properties")));
            SettingsPreview preview = new SettingsPreview(settings);
            javafx.scene.layout.StackPane host = new javafx.scene.layout.StackPane(preview);
            new javafx.scene.Scene(host, 400, 700);
            host.getChildren().remove(preview);           // 화면을 떠남: 알림을 받지 않는다
            var map = new EnumMap<>(settings.getKeyBindings().asMap());
            map.put(GameCommand.HOLD, KeyCode.R);
            settings.setKeyBindings(new GameKeyBindings(map));
            assertTrue(texts(preview).contains("C"), "떠나 있는 동안에는 갱신하지 않는다");
            host.getChildren().add(preview);              // 다시 붙으면 현재 키로 맞춘다
            assertTrue(texts(preview).contains("R") && !texts(preview).contains("C"), texts(preview).toString());
        });
    }
}
