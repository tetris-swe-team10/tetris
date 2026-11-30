package com.team10.tetris.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.net.BoardStateMessage;
import com.team10.tetris.net.LinkedFakeChannels;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.ui.CanvasBoardRenderer;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.effect.Glow;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 상대 보드 연출: 4줄 삭제를 실제로 본 뒤에만 빛나고, 「화면 흔들림」 설정을 따른다. */
@Tag("ui")
class P2pOpponentEffectsUiTest {
    private interface Body { void run(P2pGameView view, LinkedFakeChannels link, Canvas theirs, GameSnapshot base) throws Exception; }

    private static GameSnapshot with(GameSnapshot s, int totalCleared, List<Integer> clearing) {
        return new GameSnapshot(s.cells(), s.currentBlock(), s.nextBlock(), s.config(), s.state(), s.score(), totalCleared,
                s.dropIntervalMs(), clearing, s.cellTypes(), false, false, s.effectCells(), false, s.garbageCells(),
                s.pendingAttack(), s.holdBlock(), false);
    }

    private static void run(boolean shakeOn, Body body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
                server.install();
                P2pGameView view = new P2pGameView(server, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
                view.setScreenShake(() -> shakeOn);
                new Scene(view, 960, 640);
                view.applyCss();
                view.layout();
                Canvas theirs = view.lookupAll("*").stream()
                        // 상대 보드는 배치에서 칸 16.8 크기로 맞춰진다(가로 화면 168×336).
                        .filter(n -> n instanceof Canvas c && Math.abs(c.getWidth() - 168) < 0.5 && Math.abs(c.getHeight() - 336) < 0.5).map(n -> (Canvas) n).findFirst().orElseThrow();
                GameSnapshot base = P2pMatch.engineFor(config).snapshot();
                body.run(view, link, theirs, base);
            } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @Test
    void glowNeedsTheFourLineClearToHaveBeenSeenSoTwoDoublesInOneIntervalDoNotGlow() throws Exception {
        run(true, (view, link, theirs, base) -> {
            link.client().send(new BoardStateMessage(0, with(base, 0, List.of())));
            view.redraw();
            // 전송 간격 사이에 2줄 삭제가 두 번 일어나 합계가 4 늘었지만 4줄 삭제 화면은 받은 적이 없다.
            link.client().send(new BoardStateMessage(1, with(base, 4, List.of())));
            view.redraw();
            assertNull(theirs.getEffect(), "4줄 삭제를 본 적 없으면 빛나지 않는다");
        });
        run(true, (view, link, theirs, base) -> {
            link.client().send(new BoardStateMessage(0, with(base, 0, List.of())));
            view.redraw();
            link.client().send(new BoardStateMessage(1, with(base, 0, List.of(16, 17, 18, 19)))); // 4줄 삭제 시작
            view.redraw();
            link.client().send(new BoardStateMessage(2, with(base, 4, List.of())));
            view.redraw();
            assertInstanceOf(Glow.class, theirs.getEffect(), "4줄 삭제를 본 뒤 줄 수가 4 늘면 빛난다");
        });
    }

    @Test
    void screenShakeOffStopsTheOpponentBoardFromMovingButTheGlowStays() throws Exception {
        run(false, (view, link, theirs, base) -> {
            link.client().send(new BoardStateMessage(0, with(base, 0, List.of())));
            view.redraw();
            link.client().send(new BoardStateMessage(1, with(base, 0, List.of(16, 17, 18, 19))));
            view.redraw();
            link.client().send(new BoardStateMessage(2, with(base, 4, List.of())));
            for (int i = 0; i < 6; i++) view.redraw();
            assertEquals(0, theirs.getTranslateY(), "흔들림 설정이 꺼져 있으면 움직이지 않는다");
            assertInstanceOf(Glow.class, theirs.getEffect());
        });
    }
}
