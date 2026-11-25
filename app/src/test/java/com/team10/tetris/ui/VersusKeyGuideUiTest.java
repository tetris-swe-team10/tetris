package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.LocalVersusMatch;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.VersusKeyBindings;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;

@Tag("ui")
class VersusKeyGuideUiTest {
    private static void onFx(Runnable body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> { try { body.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); } });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @Test void defaultKeysAreAllDrawnOnTheKeyboardPicture() {
        VersusKeyBindings keys = VersusKeyBindings.defaults();
        for (var player : com.team10.tetris.game.versus.PlayerSide.values())
            for (var command : com.team10.tetris.game.GameCommand.values())
                assertTrue(KeyboardGuide.isDrawn(keys.keyFor(new VersusKeyBindings.Input(player, command))),
                        player + " " + command + " 키가 그림에 없다");
    }

    @Test void panelListsEveryKeyEvenWhenItIsNotOnThePicture() throws Exception {
        onFx(() -> {
            VersusKeyBindings keys = VersusKeyBindings.defaults().with(
                    new VersusKeyBindings.Input(com.team10.tetris.game.versus.PlayerSide.PLAYER1, com.team10.tetris.game.GameCommand.HOLD), KeyCode.F5);
            var panel = new VersusKeyGuidePanel(keys);
            new Scene(panel); panel.applyCss(); panel.layout();
            assertTrue(panel.lookupAll(".label").stream().map(n -> ((Label) n).getText()).anyMatch(t -> t.contains("F5")));
            assertNotNull(panel.startButton());
        });
    }

    @Test void versusScreenHasNoScrollPaneAndNoClippedGuideText() throws Exception {
        onFx(() -> {
            var match = new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL));
            var root = new LocalVersusView(match, new CanvasBoardRenderer(), () -> {}, () -> {}, VersusKeyBindings.defaults());
            new Scene(root, 960, 640); root.applyCss(); root.layout();
            assertTrue(root.lookupAll(".scroll-pane").isEmpty(), "대전 화면에 스크롤을 두지 않는다");
            assertTrue(root.lookupAll(".label").stream().map(n -> ((Label) n).getText()).noneMatch(t -> t.contains("…")));
        });
    }
}
