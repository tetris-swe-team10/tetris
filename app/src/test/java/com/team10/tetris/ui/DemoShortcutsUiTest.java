package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.*;
import javafx.scene.layout.Pane;
import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.*;
import com.team10.tetris.input.*;
import com.team10.tetris.net.*;
import com.team10.tetris.p2p.*;
import com.team10.tetris.multi.*;
import com.team10.tetris.multi.MultiProtocol.*;
import com.team10.tetris.settings.*;

@Tag("ui")
class DemoShortcutsUiTest {
    @TempDir Path temp;

    private static KeyEvent key(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    @Test void realKeysReachSoloLocalP2pAndMultiOnlyWhenDemoIsEnabled() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        var done = new CountDownLatch(1);
        var failure = new AtomicReference<Throwable>();
        Platform.runLater(() -> {
            Scene scene = null;
            try {
                var engine = new GameEngine(GameConfig.DEFAULT);
                var solo = new GameView(engine);
                scene = new Scene(solo, 960, 640);
                solo.fireEvent(key(KeyCode.DIGIT7));
                assertEquals(GameState.PLAYING, engine.getState());
                engine.configureDemoItems(true, 10);
                solo.fireEvent(key(KeyCode.NUMPAD7));
                assertEquals(4, engine.snapshot().clearingRows().size());
                engine.advanceClear(300);
                solo.redraw();
                assertTrue(solo.lookup("#four-line-character").isVisible());
                scene.setRoot(new Pane());

                var timed = VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.NORMAL);
                var first = new GameEngine(GameConfig.DEFAULT);
                first.configureDemoItems(true, 10);
                var local = new LocalVersusMatch(timed, first, new GameEngine(GameConfig.DEFAULT));
                var localView = new LocalVersusView(local, new CanvasBoardRenderer(), () -> {}, () -> {}, VersusKeyBindings.defaults());
                localView.setFinishClip(null);
                scene.setRoot(localView);
                localView.fireEvent(key(KeyCode.DIGIT8));
                assertEquals(10_000, local.remainingTimeMs());
                localView.fireEvent(key(KeyCode.DIGIT6));
                assertEquals(1, first.snapshot().clearingRows().size());
                scene.setRoot(new Pane());

                var settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
                settings.setDemoMode(true);
                var p2p = new P2pMatch(new FakeConnectionChannel(), P2pRole.SERVER, timed);
                var p2pView = new P2pGameView(p2p, new CanvasBoardRenderer(), settings, mode -> {}, () -> {}, () -> {});
                p2pView.setFinishClip(null);
                scene.setRoot(p2pView);
                p2pView.fireEvent(key(KeyCode.NUMPAD8));
                assertEquals(10_000, p2p.remainingTimeMs());
                p2pView.fireEvent(key(KeyCode.DIGIT7));
                assertEquals(4, p2p.mySnapshot().clearingRows().size());
                scene.setRoot(new Pane());

                var multi = new MultiMatch(new FakeConnectionChannel(), 1, new MatchStart(timed,
                        List.of(new PlayerInfo(1, "host", true, false, false))));
                var multiView = new MultiGameView(multi, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> {}, () -> {});
                multiView.setDemoMode(settings::isDemoMode);
                scene.setRoot(multiView);
                multiView.fireEvent(key(KeyCode.DIGIT6));
                assertEquals(1, multi.mySnapshot().clearingRows().size());
            } catch (Throwable t) { failure.set(t); }
            finally { if (scene != null) scene.setRoot(new Pane()); done.countDown(); }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
