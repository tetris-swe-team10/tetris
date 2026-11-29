package com.team10.tetris.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.net.LinkedFakeChannels;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.ui.CanvasBoardRenderer;
import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** P2P 결과가 정해질 때 내 최종 점수가 한 번만 전달되는지(상점 점수 적립의 입력). */
@Tag("ui")
class P2pFinalScoreUiTest {
    @Test
    void myFinalScoreIsReportedOnceWhenTheResultIsDecided() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                GameEngine engine = P2pMatch.engineFor(config);
                P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config, engine);
                server.install();
                new P2pMatch(link.client(), P2pRole.CLIENT, config).install();
                P2pGameView view = new P2pGameView(server, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
                view.setFinishClip(null);
                List<Integer> scores = new ArrayList<>();
                List<P2pMatch.Outcome> outcomes = new ArrayList<>();
                view.setOnFinalScore(scores::add);
                view.setOnOutcome(outcomes::add);
                new Scene(view, 960, 640);
                view.redraw();
                assertTrue(scores.isEmpty(), "끝나기 전에는 전달하지 않는다");

                engine.hardDrop(); // 점수가 0보다 크게 만든다
                int expected = server.mySnapshot().score();
                assertTrue(expected > 0);
                link.client().close();
                view.redraw();
                view.redraw();
                view.redraw();
                assertEquals(List.of(expected), scores, "결과가 정해질 때 한 번, 내 점수 그대로");
                assertEquals(1, outcomes.size());
            } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
