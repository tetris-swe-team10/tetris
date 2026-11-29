package com.team10.tetris.settings;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("ui")
class NicknameUiTest {
    @TempDir Path temp;

    private interface Body { void run() throws Exception; }

    private static void onFx(Body body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { body.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @Test
    void dialogAppliesOnlyValidNamesAndReturnsTheCleanedName() throws Exception {
        onFx(() -> {
            NicknameDialog dialog = new NicknameDialog(null, "리바이");
            ButtonType apply = dialog.getDialogPane().getButtonTypes().stream()
                    .filter(t -> t.getButtonData() == ButtonBar.ButtonData.OK_DONE).findFirst().orElseThrow();
            Button ok = (Button) dialog.getDialogPane().lookupButton(apply);
            assertFalse(ok.isDisabled(), "처음 이름은 올바르다");
            dialog.field().setText("   ");
            assertTrue(ok.isDisabled(), "공백뿐이면 적용할 수 없다");
            dialog.field().setText("가".repeat(40));
            assertEquals(0, dialog.field().getText().length() > 12 ? 1 : 0, "입력은 12자까지만 받는다");
            dialog.field().setText("  새  이름 ");
            assertFalse(ok.isDisabled());
            assertEquals("새 이름", dialog.getResultConverter().call(apply), "공백을 정리한 이름");
            assertNull(dialog.getResultConverter().call(ButtonType.CANCEL), "취소하면 바뀌지 않는다");
        });
    }

    @Test
    void settingsPanelShowsTheCurrentNickname() throws Exception {
        onFx(() -> {
            GameSettings settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
            settings.setNickname("테트리스왕");
            SettingsPanel panel = new SettingsPanel(settings, mode -> { }, () -> { }, null);
            new Scene(panel, 960, 1400);
            panel.applyCss();
            panel.layout();
            assertNotNull(panel.lookup("#change-nickname"), "변경 버튼");
            assertTrue(panel.lookupAll(".label").stream().map(n -> ((Label) n).getText())
                    .anyMatch(text -> text.contains("테트리스왕")), "현재 닉네임을 보여 준다");
        });
    }
}
