package com.team10.tetris.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusResult;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.AttackMessage;
import com.team10.tetris.net.BoardStateMessage;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.DemoTimeSkip;
import com.team10.tetris.net.FakeConnectionChannel;
import com.team10.tetris.net.LinkedFakeChannels;
import com.team10.tetris.net.MatchResultMessage;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.net.P2pGameLauncher;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.TopOutMessage;

/** P2P 대전 진행: 보드 동기화, 공격, 서버 판정, 시간제한, 끊김. 연결된 가짜 채널로 양쪽을 함께 돌린다. */
class P2pMatchTest {
    @Test void onlyDemoHostCanAdvanceTimedMatchToTenSeconds() {
        var timed = new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 60);
        var hostChannel = new FakeConnectionChannel();
        var clientChannel = new FakeConnectionChannel();
        var host = new P2pMatch(hostChannel, P2pRole.SERVER, timed);
        var client = new P2pMatch(clientChannel, P2pRole.CLIENT, timed);
        host.install();
        client.install();
        assertFalse(host.requestDemo(8));
        host.configureDemo(true);
        assertFalse(client.requestDemo(8));
        assertTrue(host.requestDemo(8));
        var skip = hostChannel.sentMessages().stream()
                .filter(DemoTimeSkip.class::isInstance).findFirst().orElseThrow();
        clientChannel.receiveFromPeer(skip);
        assertEquals(60_000, client.remainingTimeMs());
        client.configureDemo(true);
        clientChannel.receiveFromPeer(skip);
        assertEquals(10_000, host.remainingTimeMs());
        assertEquals(10_000, client.remainingTimeMs());
        assertFalse(host.requestDemo(8));
    }

    @Test void pendingLineAndAllClearPointsAreSettledBeforeBothFinalScores() {
        for (P2pRole role : P2pRole.values()) for (boolean allClear : new boolean[]{false, true}) {
            var timed = new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 1);
            Board board = new Board();
            for (int r = 18; r < 20; r++) for (int c = 0; c < 10; c++)
                if (c != 3 && c != 4) board.setCell(r, c, 1);
            if (!allClear) board.setCell(0, 0, 1);
            var engine = new com.team10.tetris.game.GameEngine(board,
                    new com.team10.tetris.game.Tetromino(com.team10.tetris.game.TetrominoType.O, 18, 3),
                    com.team10.tetris.game.GameConfig.DEFAULT,
                    () -> new com.team10.tetris.game.Tetromino(com.team10.tetris.game.TetrominoType.O, 0, 3),
                    new com.team10.tetris.game.StandardScoringPolicy());
            engine.setBaseDropIntervalMs(1_000_000);
            var channel = new FakeConnectionChannel();
            var match = new P2pMatch(channel, role, timed, engine);
            match.install();
            match.advance(900);
            match.handle(GameCommand.HARD_DROP);
            assertEquals(com.team10.tetris.game.GameState.CLEARING, engine.getState());
            assertEquals(0, engine.getScore());
            match.advance(100);
            int expected = allClear ? 1500 : 300;
            assertEquals(expected, engine.getScore(), role + " " + allClear);
            assertEquals(2, engine.getTotalClearedLines());
            assertTrue(channel.sentMessages().stream().noneMatch(AttackMessage.class::isInstance),
                    "Score settlement must not send an attack after the deadline");
            if (role == P2pRole.CLIENT) {
                var finalScore = channel.sentMessages().stream()
                        .filter(com.team10.tetris.net.FinalScoreMessage.class::isInstance)
                        .map(com.team10.tetris.net.FinalScoreMessage.class::cast).findFirst().orElseThrow();
                assertEquals(expected, finalScore.score());
            } else {
                channel.receiveFromPeer(new com.team10.tetris.net.FinalScoreMessage(expected - 1));
                assertEquals(P2pMatch.Outcome.WIN, match.outcome().orElseThrow());
            }
            match.handle(GameCommand.HARD_DROP);
            match.advance(100);
            assertEquals(expected, engine.getScore());
        }
    }

    private static com.team10.tetris.game.GameEngine slowEngine(VersusConfig config) {
        var engine = P2pMatch.engineFor(config);
        engine.setBaseDropIntervalMs(1_000_000);
        return engine;
    }

    @Test void finalScoreOverridesStaleBoardAndFreezesInput() {
        var timed = new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 1);
        var channel = new FakeConnectionChannel();
        var match = new P2pMatch(channel, P2pRole.SERVER, timed, slowEngine(timed));
        match.install();
        match.advance(1000);
        assertTrue(match.result().isEmpty());
        int score = match.mySnapshot().score();
        match.handle(GameCommand.HARD_DROP);
        match.advance(100);
        assertEquals(score, match.mySnapshot().score());
        channel.receiveFromPeer(new com.team10.tetris.net.FinalScoreMessage(score + 1));
        assertEquals(P2pMatch.Outcome.LOSE, match.outcome().orElseThrow());
    }

    @Test void inflatedFinalScoreIsIgnoredWhenTheLastBoardIsKnown() {
        var timed = new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 1);
        var channel = new FakeConnectionChannel();
        var match = new P2pMatch(channel, P2pRole.SERVER, timed, slowEngine(timed));
        match.install();
        // 상대가 마지막으로 보낸 보드의 점수는 0인데, 최종 점수 메시지는 부풀려 보낸다.
        channel.receiveFromPeer(new com.team10.tetris.net.BoardStateMessage(1, P2pMatch.engineFor(timed).snapshot()));
        channel.receiveFromPeer(new com.team10.tetris.net.FinalScoreMessage(1_000_000));
        match.advance(1000);
        assertEquals(P2pMatch.Outcome.DRAW, match.outcome().orElseThrow(), "보드 점수 0 대 0이므로 무승부여야 한다");
    }

    @Test void missingFinalScoreDisconnectsInsteadOfGuessingWinner() {
        var timed = new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 1);
        var channel = new FakeConnectionChannel();
        var match = new P2pMatch(channel, P2pRole.SERVER, timed, slowEngine(timed));
        match.install();
        match.advance(1000);
        match.advance(5000);
        assertEquals(P2pMatch.Outcome.DISCONNECTED, match.outcome().orElseThrow());
    }

    @Test void earlyFinalScoreWaitsForServerDeadlineAndCannotBeOverwritten() {
        var timed = new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 1);
        var channel = new FakeConnectionChannel();
        var match = new P2pMatch(channel, P2pRole.SERVER, timed, slowEngine(timed));
        match.install();
        channel.receiveFromPeer(new com.team10.tetris.net.FinalScoreMessage(1));
        channel.receiveFromPeer(new com.team10.tetris.net.FinalScoreMessage(0));
        assertTrue(match.result().isEmpty());
        match.advance(1000);
        assertEquals(P2pMatch.Outcome.LOSE, match.outcome().orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> new com.team10.tetris.net.FinalScoreMessage(-1));
    }

    private static final VersusConfig NORMAL = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);

    private final LinkedFakeChannels link = new LinkedFakeChannels();

    private P2pMatch[] pair(VersusConfig config) {
        P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
        P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config);
        server.install();
        client.install();
        return new P2pMatch[] {server, client};
    }

    /** 하드드롭을 반복해 막히게 한다. */
    private static void topOut(P2pMatch match) {
        for (int i = 0; i < 200 && match.mySnapshot().state() != com.team10.tetris.game.GameState.GAME_OVER; i++) {
            match.handle(GameCommand.HARD_DROP);
        }
        assertEquals(com.team10.tetris.game.GameState.GAME_OVER, match.mySnapshot().state());
    }

    private static AttackLines oneLine() {
        List<Boolean> row = new ArrayList<>(Collections.nCopies(Board.WIDTH, true));
        row.set(0, false);
        return new AttackLines(List.of(row));
    }

    @Test
    void eachSideSeesOpponentBoardAfterInstall() {
        P2pMatch[] m = pair(NORMAL);
        assertTrue(m[0].opponentSnapshot().isPresent());
        assertTrue(m[1].opponentSnapshot().isPresent());
        assertEquals(m[1].mySnapshot().currentBlock(), m[0].opponentSnapshot().orElseThrow().currentBlock());
    }

    @Test
    void boardIsSentEveryIntervalAndOpponentFollows() {
        P2pMatch[] m = pair(NORMAL);
        m[1].handle(GameCommand.HARD_DROP);
        assertNotEquals(m[1].mySnapshot().cells(), m[0].opponentSnapshot().orElseThrow().cells(), "주기 전에는 아직 이전 보드");
        m[1].advance(P2pMatch.BOARD_SEND_INTERVAL_MS);
        assertEquals(m[1].mySnapshot().cells(), m[0].opponentSnapshot().orElseThrow().cells());
        assertEquals(m[1].mySnapshot().score(), m[0].opponentSnapshot().orElseThrow().score());
    }

    @Test
    void olderBoardStateIsIgnored() {
        FakeConnectionChannel channel = new FakeConnectionChannel();
        P2pMatch match = new P2pMatch(channel, P2pRole.CLIENT, NORMAL);
        match.install();
        var newer = P2pMatch.engineFor(NORMAL).snapshot();
        var older = P2pMatch.engineFor(NORMAL).snapshot();
        channel.receiveFromPeer(new BoardStateMessage(5, newer));
        channel.receiveFromPeer(new BoardStateMessage(3, older));
        assertEquals(newer, match.opponentSnapshot().orElseThrow());
    }

    @Test
    void clearingTwoLinesSendsRealAttackToOpponent() {
        // 아래 두 줄을 3·4열만 비우고 채운 뒤 O 블록을 떨어뜨리면 2줄이 지워진다 (V-3).
        com.team10.tetris.game.Board board = new com.team10.tetris.game.Board();
        for (int r = 18; r < 20; r++) for (int c = 0; c < Board.WIDTH; c++) if (c != 3 && c != 4) board.setCell(r, c, 1);
        var engine = new com.team10.tetris.game.GameEngine(board,
                new com.team10.tetris.game.Tetromino(com.team10.tetris.game.TetrominoType.O, 0, 3),
                com.team10.tetris.game.GameConfig.DEFAULT,
                () -> new com.team10.tetris.game.Tetromino(com.team10.tetris.game.TetrominoType.O, 0, 3),
                new com.team10.tetris.game.StandardScoringPolicy());
        P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, NORMAL, engine);
        P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, NORMAL);
        server.install();
        client.install();

        server.handle(GameCommand.HARD_DROP);
        assertTrue(client.mySnapshot().pendingAttack().isEmpty(), "줄 삭제 연출이 끝나야 공격이 나감");
        server.advance(500);
        assertEquals(2, client.mySnapshot().pendingAttack().size(), "2줄 삭제 → 상대에게 2줄 공격");
        assertFalse(client.mySnapshot().pendingAttack().rows().get(0).get(3), "막은 블록 자리(3열)는 빈칸");

        client.handle(GameCommand.HARD_DROP);
        client.advance(P2pMatch.BOARD_SEND_INTERVAL_MS);
        assertTrue(server.opponentSnapshot().orElseThrow().isGarbage(19, 0), "다음 블록이 놓이면 회색 줄이 올라오고, 상대 화면에도 보임");
    }

    @Test
    void attackLinesTravelToOpponentEngine() {
        P2pMatch[] m = pair(NORMAL);
        m[0].sendAttack(oneLine());
        assertEquals(1, m[1].mySnapshot().pendingAttack().size(), "상대 엔진의 대기 공격으로 들어감");
        assertTrue(m[0].mySnapshot().pendingAttack().isEmpty());
    }

    @Test
    void clientTopOutIsJudgedByServerAfterGrace() {
        P2pMatch[] m = pair(NORMAL);
        topOut(m[1]);
        assertTrue(m[0].result().isEmpty(), "유예 시간 동안은 판정하지 않음");
        assertTrue(m[1].waitingForResult());

        m[0].advance(P2pMatch.TOP_OUT_GRACE_MS);
        assertEquals(P2pMatch.Outcome.WIN, m[0].outcome().orElseThrow());
        assertEquals(P2pMatch.Outcome.LOSE, m[1].outcome().orElseThrow());
        assertEquals(VersusResult.Reason.TOPPED_OUT, m[1].result().orElseThrow().reason());
    }

    @Test
    void serverTopOutMakesClientWinnerAfterGrace() {
        P2pMatch[] m = pair(NORMAL);
        topOut(m[0]);
        m[0].advance(P2pMatch.TOP_OUT_GRACE_MS - 1);
        assertTrue(m[0].result().isEmpty());
        m[0].advance(1);
        assertEquals(P2pMatch.Outcome.LOSE, m[0].outcome().orElseThrow());
        assertEquals(P2pMatch.Outcome.WIN, m[1].outcome().orElseThrow());
    }

    @Test
    void bothToppedOutWithinGraceIsDraw() {
        P2pMatch[] m = pair(NORMAL);
        topOut(m[0]);
        m[0].advance(P2pMatch.TOP_OUT_GRACE_MS / 2);
        topOut(m[1]);
        assertEquals(P2pMatch.Outcome.DRAW, m[0].outcome().orElseThrow(), "유예 안에 양쪽 다 막히면 바로 무승부");
        assertEquals(P2pMatch.Outcome.DRAW, m[1].outcome().orElseThrow());
    }

    @Test
    void topOutAfterGraceDoesNotChangeResult() {
        P2pMatch[] m = pair(NORMAL);
        topOut(m[1]);
        m[0].advance(P2pMatch.TOP_OUT_GRACE_MS);
        for (int i = 0; i < 50; i++) m[0].handle(GameCommand.HARD_DROP);
        assertEquals(P2pMatch.Outcome.WIN, m[0].outcome().orElseThrow(), "판정 뒤에는 조작이 무시됨");
    }

    @Test
    void clientWaitsForServerResultAfterTopOut() {
        FakeConnectionChannel channel = new FakeConnectionChannel();
        P2pMatch client = new P2pMatch(channel, P2pRole.CLIENT, NORMAL);
        client.install();
        topOut(client);
        assertTrue(client.waitingForResult());
        assertTrue(client.result().isEmpty());
        assertTrue(channel.sentMessages().stream().anyMatch(TopOutMessage.class::isInstance));

        channel.receiveFromPeer(new MatchResultMessage(new VersusResult(null, VersusResult.Reason.TOPPED_OUT)));
        assertEquals(P2pMatch.Outcome.DRAW, client.outcome().orElseThrow());
        assertFalse(client.waitingForResult());
    }

    @Test
    void timeLimitIsDecidedByServerWithScores() {
        VersusConfig timed = new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 1);
        var serverEngine = P2pMatch.engineFor(timed);
        serverEngine.setBaseDropIntervalMs(1_000_000);
        P2pMatch[] m = {new P2pMatch(link.server(), P2pRole.SERVER, timed, serverEngine),
                new P2pMatch(link.client(), P2pRole.CLIENT, timed, slowEngine(timed))};
        m[0].install();
        m[1].install();
        m[1].handle(GameCommand.HARD_DROP);
        m[1].advance(P2pMatch.BOARD_SEND_INTERVAL_MS);
        assertTrue(m[1].mySnapshot().score() > 0);

        m[0].advance(1_000);
        assertTrue(m[0].result().isEmpty(), "Wait for the final score, not the last board" );
        m[1].advance(1_000);
        assertEquals(VersusResult.Reason.TIME_UP, m[0].result().orElseThrow().reason());
        assertEquals(P2pMatch.Outcome.WIN, m[1].outcome().orElseThrow(), "점수가 높은 클라이언트 승");
        assertEquals(P2pMatch.Outcome.LOSE, m[0].outcome().orElseThrow());
    }

    @Test
    void timeLimitDrawWhenScoresAreEqual() {
        VersusConfig timed = new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 1);
        // 블록이 저절로 떨어지지 않게 해 두 사람 점수를 0으로 맞춘다.
        var serverEngine = P2pMatch.engineFor(timed);
        serverEngine.setBaseDropIntervalMs(1_000_000);
        P2pMatch[] m = {new P2pMatch(link.server(), P2pRole.SERVER, timed, serverEngine),
                new P2pMatch(link.client(), P2pRole.CLIENT, timed, slowEngine(timed))};
        m[0].install();
        m[1].install();
        assertEquals(1_000, m[0].remainingTimeMs());
        m[0].advance(1_000);
        assertTrue(m[0].result().isEmpty(), "Wait for the final score, not the last board" );
        m[1].advance(1_000);
        assertEquals(P2pMatch.Outcome.DRAW, m[0].outcome().orElseThrow());
        assertEquals(P2pMatch.Outcome.DRAW, m[1].outcome().orElseThrow());
    }

    @Test
    void nothingChangesAfterResult() {
        P2pMatch[] m = pair(NORMAL);
        topOut(m[1]);
        m[0].advance(P2pMatch.TOP_OUT_GRACE_MS);
        var before = m[0].mySnapshot();
        m[0].handle(GameCommand.HARD_DROP);
        m[0].advance(5_000);
        assertEquals(before, m[0].mySnapshot());
    }

    @Test
    void disconnectEndsMatchForBothSides() {
        P2pMatch[] m = pair(NORMAL);
        link.client().close();
        assertEquals(P2pMatch.Outcome.DISCONNECTED, m[0].outcome().orElseThrow());
        assertEquals(P2pMatch.Outcome.DISCONNECTED, m[1].outcome().orElseThrow());
        assertTrue(m[0].disconnected());
    }

    @Test
    void disconnectAfterResultKeepsResultButMarksDisconnected() {
        P2pMatch[] m = pair(NORMAL);
        topOut(m[1]);
        m[0].advance(P2pMatch.TOP_OUT_GRACE_MS);
        link.server().close();
        assertEquals(P2pMatch.Outcome.WIN, m[0].outcome().orElseThrow());
        assertTrue(m[0].disconnected(), "대기실 대신 첫 화면으로 가야 함");
    }

    @Test
    void firstBoardStateRightAfterStartReachesGameHandler() {
        FakeConnectionChannel channel = new FakeConnectionChannel();
        List<P2pMatch> started = new ArrayList<>();
        P2pGameLauncher launcher = (ch, role, config, exit) -> {
            P2pMatch match = new P2pMatch(ch, role, config);
            match.install();
            started.add(match);
        };
        List<NetMessage> lobby = new ArrayList<>();
        channel.setOnMessage(message -> {
            lobby.add(message);
            launcher.start(channel, P2pRole.CLIENT, NORMAL, null);
        });
        channel.receiveFromPeer(new AttackMessage(oneLine()));
        channel.receiveFromPeer(new BoardStateMessage(0, P2pMatch.engineFor(NORMAL).snapshot()));

        assertEquals(1, lobby.size(), "시작 신호 하나만 대기실 핸들러가 받음");
        assertTrue(started.get(0).opponentSnapshot().isPresent(), "직후 보드 상태는 게임 핸들러가 받음");
    }

    @Test
    void itemRuleUsesItemModeEngine() {
        VersusConfig item = VersusConfig.of(VersusRule.ITEM, Difficulty.HARD);
        assertEquals(com.team10.tetris.game.GameMode.ITEM, P2pMatch.engineFor(item).snapshot().config().mode());
        assertEquals(Difficulty.HARD, P2pMatch.engineFor(item).snapshot().config().difficulty());
    }

    @Test
    void gameMessagesRoundTrip() {
        ConnectionChannel peer = link.client();
        List<NetMessage> got = new ArrayList<>();
        peer.setOnMessage(got::add);
        VersusResult result = new VersusResult(PlayerSide.PLAYER2, VersusResult.Reason.TIME_UP);
        link.server().send(new TopOutMessage(42));
        link.server().send(new MatchResultMessage(result));
        assertEquals(List.of(new TopOutMessage(42), new MatchResultMessage(result)), got);
    }

    // ---- 기권 ----

    private static P2pMatch[] linkedMatch() {
        LinkedFakeChannels link = new LinkedFakeChannels();
        VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
        P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config, slowEngine(config));
        P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config, slowEngine(config));
        server.install();
        client.install();
        return new P2pMatch[] {server, client};
    }

    @Test void serverForfeitEndsAtOnceAndClientWins() {
        P2pMatch[] both = linkedMatch();
        assertTrue(both[0].forfeit());
        assertEquals(new VersusResult(PlayerSide.PLAYER2, VersusResult.Reason.FORFEIT), both[0].result().orElseThrow());
        assertEquals(P2pMatch.Outcome.LOSE, both[0].outcome().orElseThrow());
        assertEquals(P2pMatch.Outcome.WIN, both[1].outcome().orElseThrow(), "서버가 보낸 결과로 클라이언트 승리");
        assertEquals(VersusResult.Reason.FORFEIT, both[1].result().orElseThrow().reason());
    }

    @Test void clientForfeitEndsAtOnceAndServerWinsWithoutReplying() {
        FakeConnectionChannel channel = new FakeConnectionChannel();
        VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
        P2pMatch client = new P2pMatch(channel, P2pRole.CLIENT, config, slowEngine(config));
        client.install();
        assertTrue(client.forfeit());
        assertEquals(P2pMatch.Outcome.LOSE, client.outcome().orElseThrow(), "결과를 기다리지 않고 바로 패배");
        assertTrue(channel.sentMessages().stream().anyMatch(com.team10.tetris.net.ForfeitMessage.class::isInstance));

        FakeConnectionChannel serverChannel = new FakeConnectionChannel();
        P2pMatch server = new P2pMatch(serverChannel, P2pRole.SERVER, config, slowEngine(config));
        server.install();
        serverChannel.receiveFromPeer(new com.team10.tetris.net.ForfeitMessage());
        assertEquals(new VersusResult(PlayerSide.PLAYER1, VersusResult.Reason.FORFEIT), server.result().orElseThrow());
        assertEquals(P2pMatch.Outcome.WIN, server.outcome().orElseThrow());
        assertTrue(serverChannel.sentMessages().stream().noneMatch(MatchResultMessage.class::isInstance),
                "기권한 클라이언트는 이미 대기실이라 결과를 다시 보내지 않음");
    }

    @Test void gameKeepsRunningUntilForfeitAndForfeitAfterResultIsIgnored() {
        P2pMatch[] both = linkedMatch();
        both[1].handle(GameCommand.HARD_DROP);
        both[1].advance(P2pMatch.BOARD_SEND_INTERVAL_MS);
        assertTrue(both[0].opponentSnapshot().isPresent(), "기권 전에는 보드 동기화가 계속됨");
        assertTrue(both[1].forfeit());
        assertFalse(both[1].forfeit(), "두 번째 기권은 무시");
        assertFalse(both[0].forfeit(), "이미 상대가 기권해 끝난 판");
        assertEquals(P2pMatch.Outcome.WIN, both[0].outcome().orElseThrow());

        P2pMatch[] ended = linkedMatch();
        ended[0].forfeit();
        assertFalse(ended[1].forfeit(), "결과를 받은 뒤 기권은 무시");
        assertEquals(P2pMatch.Outcome.WIN, ended[1].outcome().orElseThrow());
    }
}
