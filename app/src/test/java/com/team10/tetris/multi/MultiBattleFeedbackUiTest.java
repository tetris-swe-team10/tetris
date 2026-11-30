package com.team10.tetris.multi;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.multi.MultiProtocol.MatchStart;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.net.FakeConnectionChannel;
import com.team10.tetris.ui.CanvasBoardRenderer;
import javafx.application.Platform;
import javafx.scene.canvas.Canvas;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("ui")
class MultiBattleFeedbackUiTest {
    @Test void screenShakeSwitchChangesTheBoardWithoutDisablingClearGlow() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); }
        catch (IllegalStateException ready) { }
        var task = new FutureTask<Void>(() -> {
            var channel = new FakeConnectionChannel();
            var match = new MultiMatch(channel, 1, new MatchStart(
                    VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL),
                    List.of(new PlayerInfo(1, "나", true, false, false),
                            new PlayerInfo(2, "상대", false, false, false))));
            match.install();
            var view = new MultiGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> {}, () -> {});
            view.setEffectVolume(() -> 0);
            var enabled = new java.util.concurrent.atomic.AtomicBoolean(true);
            view.setScreenShake(enabled::get);
            Canvas board = (Canvas) view.lookup("#multi-my-board");
            match.configureDemo(true);
            assertTrue(match.requestDemo(7));
            match.handle(GameCommand.HARD_DROP);
            view.redraw();
            view.advanceFrame(16);
            assertNotEquals(0, board.getTranslateY());
            enabled.set(false);
            view.advanceFrame(16);
            assertEquals(0, board.getTranslateY());
            view.advanceFrame(300);
            assertNotNull(board.getEffect());
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }
}
