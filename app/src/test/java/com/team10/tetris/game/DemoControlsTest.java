package com.team10.tetris.game;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import com.team10.tetris.game.versus.*;
import com.team10.tetris.input.GameKeyInput;
import com.team10.tetris.net.*;
import com.team10.tetris.p2p.P2pMatch;
import com.team10.tetris.multi.MultiMatch;
import com.team10.tetris.multi.MultiProtocol.*;
import javafx.scene.input.KeyCode;

class DemoControlsTest {
    private static final VersusConfig TIMED = VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.NORMAL);

    private GameEngine engine(boolean demo) {
        var engine = new GameEngine(GameConfig.DEFAULT);
        engine.configureDemoItems(demo, 10);
        engine.setBaseDropIntervalMs(1_000_000);
        return engine;
    }

    @Test void clearUsesRealAnimationScoreAndPreservesOtherRows() {
        for (int lines : new int[]{1, 4}) {
            var engine = engine(true);
            engine.getBoard().setCell(0, 0, 1);
            assertTrue(engine.requestDemoClear(lines));
            assertEquals(GameState.CLEARING, engine.getState());
            assertEquals(lines, engine.snapshot().clearingRows().size());
            assertEquals(0, engine.getTotalClearedLines());
            assertFalse(engine.requestDemoClear(lines));
            engine.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS - 1);
            assertEquals(0, engine.getTotalClearedLines());
            engine.advanceClear(1);
            assertEquals(lines, engine.getTotalClearedLines());
            assertEquals(lines == 1 ? 100 : 800, engine.getScore());
            assertEquals(1, engine.getBoard().getCell(lines, 0));
        }
    }

    @Test void demoOffPausedAndInvalidRequestsDoNotModifyBoard() {
        var engine = engine(false);
        assertFalse(engine.requestDemoClear(4));
        assertTrue(engine.getBoard().isBlank());
        engine.configureDemoItems(true, 10);
        assertFalse(engine.requestDemoClear(2));
        engine.pause();
        assertFalse(engine.requestDemoClear(1));
        assertTrue(engine.getBoard().isBlank());
    }

    @Test void itemClearStillAwardsItemsAndFourLineBanner() {
        var engine = new GameEngine(new GameConfig(GameMode.ITEM, Difficulty.NORMAL));
        engine.configureDemoItems(true, 1);
        engine.requestDemoClear(4);
        engine.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
        assertEquals(4, engine.getTotalClearedLines());
        assertNotNull(engine.getNextBlock().getItem());
        assertTrue(engine.getClearBanner().contains("TETRIS"));
    }

    @Test void localTimerJumpsWithoutSimulating110SecondsOrRewinding() {
        var first = engine(true);
        var match = new LocalVersusMatch(TIMED, first, engine(true));
        match.pause();
        assertFalse(match.requestDemo(8));
        match.resume();
        assertTrue(match.requestDemo(8));
        assertEquals(10_000, match.remainingTimeMs());
        assertEquals(0, first.getScore());
        match.advance(1);
        assertFalse(match.requestDemo(8));
        assertEquals(9_999, match.remainingTimeMs());
        match.advance(9_999);
        assertEquals(VersusResult.Reason.TIME_UP, match.result().orElseThrow().reason());
        assertFalse(match.requestDemo(7));
        var normal = new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), engine(true), engine(true));
        assertFalse(normal.requestDemo(8));
    }

    @Test void p2pOnlyDemoHostCanJumpAndBothStillExchangeFinalScores() {
        var link = new LinkedFakeChannels();
        var server = new P2pMatch(link.server(), P2pRole.SERVER, TIMED, engine(false));
        var client = new P2pMatch(link.client(), P2pRole.CLIENT, TIMED, engine(true));
        server.install(); client.install();
        assertFalse(server.requestDemo(8));
        assertFalse(client.requestDemo(8));
        link.client().send(new DemoTimeSkip());
        assertEquals(120_000, server.remainingTimeMs());
        server.configureDemo(true);
        assertTrue(server.requestDemo(8));
        assertEquals(10_000, server.remainingTimeMs());
        assertEquals(10_000, client.remainingTimeMs());
        server.advance(10_000);
        assertTrue(server.result().isEmpty());
        client.advance(10_000);
        assertEquals(P2pMatch.Outcome.DRAW, server.outcome().orElseThrow());
        assertEquals(P2pMatch.Outcome.DRAW, client.outcome().orElseThrow());
    }

    @Test void multiHostRequestsSkipAndServerNotificationChangesTimer() {
        var channel = new FakeConnectionChannel();
        var players = List.of(new PlayerInfo(1, "host", true, false, false), new PlayerInfo(2, "guest", false, false, false));
        var host = new MultiMatch(channel, 1, new MatchStart(TIMED, players), engine(true));
        host.install();
        assertTrue(host.requestDemo(8));
        assertEquals(120_000, host.remainingTimeMs(), "서버 통지를 기다린다");
        channel.receiveFromPeer(new DemoTimeSkip());
        assertEquals(10_000, host.remainingTimeMs());
        assertFalse(host.requestDemo(8));
        var guest = new MultiMatch(new FakeConnectionChannel(), 2, new MatchStart(TIMED, players), engine(true));
        assertFalse(guest.requestDemo(8));
        assertTrue(guest.requestDemo(7));
        assertEquals(GameState.CLEARING, guest.mySnapshot().state());
    }

    @Test void shortcutsSupportNumberPadAndIgnoreModifiers() {
        assertEquals(6, GameKeyInput.demoShortcut(KeyCode.DIGIT6, false));
        assertEquals(7, GameKeyInput.demoShortcut(KeyCode.NUMPAD7, false));
        assertEquals(8, GameKeyInput.demoShortcut(KeyCode.NUMPAD8, false));
        assertEquals(0, GameKeyInput.demoShortcut(KeyCode.DIGIT7, true));
        assertEquals(0, GameKeyInput.demoShortcut(KeyCode.DIGIT1, false));
    }
}
