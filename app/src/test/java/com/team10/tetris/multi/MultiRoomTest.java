package com.team10.tetris.multi;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.multi.MultiProtocol.*;
import com.team10.tetris.net.BoardStateMessage;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.LinkedFakeChannels;
import com.team10.tetris.net.NetMessage;

/** 다인 대전 방: 입장·거절, 대기실 규칙, 공격 대상 자동 선택, 탈락 순위, 시간제한, 끊김. */
class MultiRoomTest {

    private static final long HOST_KEY = 42;

    @Test void idleConnectionClosesAfterFiveSecondsButAcceptedPlayerStays() {
        var idle = connect();
        var accepted = join("손님", false);
        room.advance(MultiRoom.JOIN_TIMEOUT_MS - 1);
        assertNotEquals(ConnectionState.DISCONNECTED, idle.channel.state());
        room.advance(1);
        assertEquals(ConnectionState.DISCONNECTED, idle.channel.state());
        assertNotEquals(ConnectionState.DISCONNECTED, accepted.channel.state());
        assertEquals(1, room.players().size());
    }

    @Test void twentyWrongCodesLockTheSameAddressButNotTheHost() {
        var secured = new MultiRoom(HOST_KEY, "123456");
        for (int i = 0; i < MultiRoom.MAX_WRONG_CODES; i++) {
            var link = new LinkedFakeChannels();
            secured.attach(link.server());
            var player = new Player(link.client());
            player.send(new Join("손님", 0, "000000"));
            assertEquals(1, player.all(Rejected.class).size());
            secured.advance(MultiRoom.REJECT_CLOSE_DELAY_MS);
            assertEquals(ConnectionState.DISCONNECTED, player.channel.state());
        }
        var guestLink = new LinkedFakeChannels();
        secured.attach(guestLink.server());
        var guest = new Player(guestLink.client());
        guest.send(new Join("손님", 0, "123456"));
        assertTrue(guest.all(Welcome.class).isEmpty());
        assertTrue(guest.last(Rejected.class).reason().contains("잠겼"));
        var hostLink = new LinkedFakeChannels();
        secured.attach(hostLink.server());
        var host = new Player(hostLink.client());
        host.send(new Join("방장", HOST_KEY, ""));
        assertEquals(1, host.all(Welcome.class).size());
        secured.advance(MultiRoom.JOIN_TIMEOUT_MS);
        assertNotEquals(ConnectionState.DISCONNECTED, host.channel.state());
        secured.close();
    }

    @Test void codeLockForOneAddressDoesNotBlockAnotherAddress() {
        var secured = new MultiRoom(HOST_KEY, "123456");
        for (int i = 0; i < MultiRoom.MAX_WRONG_CODES; i++) {
            var bad = new com.team10.tetris.net.FakeConnectionChannel();
            bad.setRemoteAddress("192.168.0.10");
            secured.attach(bad);
            bad.receiveFromPeer(new Join("손님", 0, "000000"));
            secured.advance(MultiRoom.REJECT_CLOSE_DELAY_MS);
        }
        var blocked = new com.team10.tetris.net.FakeConnectionChannel();
        blocked.setRemoteAddress("192.168.0.10");
        secured.attach(blocked);
        blocked.receiveFromPeer(new Join("손님", 0, "123456"));
        assertTrue(blocked.sentMessages().stream().anyMatch(Rejected.class::isInstance));
        var allowed = new com.team10.tetris.net.FakeConnectionChannel();
        allowed.setRemoteAddress("192.168.0.11");
        secured.attach(allowed);
        allowed.receiveFromPeer(new Join("다른 손님", 0, "123456"));
        assertTrue(allowed.sentMessages().stream().anyMatch(Welcome.class::isInstance));
        secured.close();
    }

    @Test void correctCodeStillWorksAfterNineteenFailuresAndRetriesOnRejectedChannelDoNotCount() {
        var secured = new MultiRoom(HOST_KEY, "123456");
        for (int i = 0; i < MultiRoom.MAX_WRONG_CODES - 1; i++) {
            var link = new LinkedFakeChannels();
            secured.attach(link.server());
            var player = new Player(link.client());
            player.send(new Join("손님", 0, "000000"));
            player.send(new Join("손님", 0, "000000"));
            assertEquals(1, player.all(Rejected.class).size(), "거절된 연결의 재요청은 무시");
            secured.advance(MultiRoom.REJECT_CLOSE_DELAY_MS);
        }
        var link = new LinkedFakeChannels();
        secured.attach(link.server());
        var guest = new Player(link.client());
        guest.send(new Join("손님", 0, "123456"));
        assertEquals(1, guest.all(Welcome.class).size(), "20회 미만이면 올바른 코드로 입장 가능");
        secured.close();
    }

    @Test void disconnectBeforeJoinAndRoomCloseCleanUpWaitingConnections() {
        var left = connect();
        left.channel.close();
        var waiting = connect();
        room.advance(MultiRoom.JOIN_TIMEOUT_MS);
        assertEquals(ConnectionState.DISCONNECTED, waiting.channel.state());
        var another = connect();
        room.close();
        assertEquals(ConnectionState.DISCONNECTED, another.channel.state());
        assertDoesNotThrow(() -> room.advance(MultiRoom.JOIN_TIMEOUT_MS));
    }

    @Test void onlyHostCanSkipTimedRoomAndDeadlineStillCollectsFinalScores() {
        var players = readyRoom(2);
        players.get(0).send(new SelectConfig(VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.NORMAL)));
        players.get(1).send(new SetReady(true));
        players.get(2).send(new SetReady(true));
        players.get(0).send(new StartRequest());
        players.get(1).send(new com.team10.tetris.net.DemoTimeSkip());
        assertTrue(players.get(0).all(com.team10.tetris.net.DemoTimeSkip.class).isEmpty());
        players.get(0).send(new com.team10.tetris.net.DemoTimeSkip());
        for (var player : players) assertEquals(1, player.all(com.team10.tetris.net.DemoTimeSkip.class).size());
        room.advance(9_999);
        assertTrue(players.get(0).all(CollectFinalScores.class).isEmpty());
        room.advance(1);
        for (var player : players) assertEquals(1, player.all(CollectFinalScores.class).size());
        players.get(0).send(new com.team10.tetris.net.DemoTimeSkip());
        assertEquals(1, players.get(0).all(com.team10.tetris.net.DemoTimeSkip.class).size());
    }

    /** 방에 붙은 참가자 하나(가짜 채널의 참가자 쪽). */
    private static final class Player {
        final ConnectionChannel channel;
        final List<NetMessage> received = new ArrayList<>();
        int id;

        Player(ConnectionChannel channel) {
            this.channel = channel;
            channel.setOnMessage(received::add);
        }

        void send(NetMessage message) {
            channel.send(message);
        }

        <T extends NetMessage> List<T> all(Class<T> type) {
            return received.stream().filter(type::isInstance).map(type::cast).toList();
        }

        <T extends NetMessage> T last(Class<T> type) {
            List<T> list = all(type);
            assertFalse(list.isEmpty(), type.getSimpleName() + " 메시지를 받지 못함");
            return list.get(list.size() - 1);
        }
    }

    private final MultiRoom room = new MultiRoom(HOST_KEY);

    private Player connect() {
        LinkedFakeChannels link = new LinkedFakeChannels();
        room.attach(link.server());
        return new Player(link.client());
    }

    private Player join(String name, boolean host) {
        Player player = connect();
        player.send(new Join(name, host ? HOST_KEY : 0));
        player.id = player.last(Welcome.class).yourId();
        return player;
    }

    /** 방장 + 손님 n명이 입장한 뒤 손님 모두 준비. */
    private List<Player> readyRoom(int guests) {
        List<Player> players = new ArrayList<>();
        players.add(join("방장", true));
        for (int i = 1; i <= guests; i++) {
            Player guest = join("손님" + i, false);
            guest.send(new SetReady(true));
            players.add(guest);
        }
        return players;
    }

    private List<Player> startedRoom(int guests) {
        List<Player> players = readyRoom(guests);
        players.get(0).send(new StartRequest());
        assertTrue(room.inGame());
        return players;
    }

    @Test void chatUsesSeatIdentityBroadcastsOnceAndRejectsFastMessages() {
        Player host = join("ho\nst", true), guest = join("guest", false);
        host.send(new RoomChat.Send("hello", null));
        assertEquals(1, host.all(RoomChat.Event.class).size());
        assertEquals("host", guest.last(RoomChat.Event.class).nickname());
        assertEquals(host.id, guest.last(RoomChat.Event.class).senderId());
        host.send(new RoomChat.Send(null, "FIRE"));
        assertEquals("CHAT_TOO_FAST", host.last(RoomChat.Failure.class).code());
        assertEquals(1, guest.all(RoomChat.Event.class).size());
        guest.send(new RoomChat.Send(null, "BOOM"));
        assertEquals("thumbs_down", host.last(RoomChat.Event.class).emoji());
        assertEquals(guest.id, host.last(RoomChat.Event.class).senderId());
    }

    private static AttackLines lines(int count) {
        List<Boolean> row = new ArrayList<>(Collections.nCopies(Board.WIDTH, true));
        row.set(0, false);
        return new AttackLines(Collections.nCopies(count, row));
    }

    private static BoardStateMessage board(long sequence, int score, int pendingLines) {
        GameEngine engine = new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL));
        if (pendingLines > 0) engine.receiveAttack(lines(pendingLines));
        var snapshot = engine.snapshot();
        return new BoardStateMessage(sequence, new com.team10.tetris.game.GameSnapshot(snapshot.cells(),
                snapshot.currentBlock(), snapshot.nextBlock(), snapshot.config(), snapshot.state(), score,
                snapshot.totalClearedLines(), snapshot.dropIntervalMs(), snapshot.clearingRows(), snapshot.cellTypes(),
                false, false, List.of(), false, snapshot.garbageCells(), snapshot.pendingAttack()));
    }

    // ---- 입장 ----

    @Test
    void joinGivesIdsInOrderAndOnlyHostKeyMakesHost() {
        Player host = join("방장", true);
        Player guest = join("손님", false);
        assertEquals(1, host.id);
        assertEquals(2, guest.id);
        List<PlayerInfo> roster = guest.last(Roster.class).players();
        assertEquals(List.of("방장", "손님"), roster.stream().map(PlayerInfo::name).toList());
        assertTrue(roster.get(0).host());
        assertFalse(roster.get(1).host());
    }

    @Test
    void secondHostKeyDoesNotMakeAnotherHost() {
        join("방장", true);
        Player other = join("또방장", true);
        assertFalse(other.last(Roster.class).players().get(1).host());
    }

    @Test
    void namesAreTrimmedShortenedAndMadeUnique() {
        join("  가나다라마바사아자차카  ", true);
        Player same = join("가나다라마바사아자차", false);
        Player empty = join("   ", false);
        List<String> names = empty.last(Roster.class).players().stream().map(PlayerInfo::name).toList();
        assertEquals(List.of("가나다라마바사아자차", "가나다라마바사아자차2", "플레이어"), names);
        assertNotNull(same);
    }

    @Test
    void fifthPlayerIsRejectedAndDisconnected() {
        readyRoom(3);
        Player fifth = connect();
        fifth.send(new Join("다섯", 0));
        assertTrue(fifth.last(Rejected.class).reason().contains("가득"));
        assertNotEquals(ConnectionState.DISCONNECTED, fifth.channel.state(), "거절 메시지가 도착할 시간을 준다");
        room.advance(MultiRoom.REJECT_CLOSE_DELAY_MS);
        assertEquals(ConnectionState.DISCONNECTED, fifth.channel.state());
        assertEquals(4, room.players().size());
    }

    @Test
    void joiningDuringGameIsRejected() {
        startedRoom(2);
        Player late = connect();
        late.send(new Join("늦게", 0));
        assertTrue(late.last(Rejected.class).reason().contains("진행 중"));
    }

    @Test
    void messagesBeforeJoinAreIgnored() {
        Player stranger = connect();
        stranger.send(new SetReady(true));
        stranger.send(new StartRequest());
        assertTrue(stranger.received.isEmpty());
        assertTrue(room.players().isEmpty());
    }

    // ---- 대기실 ----

    @Test
    void hostCanStartOnlyWhenEveryGuestIsReady() {
        Player host = join("방장", true);
        host.send(new StartRequest());
        assertFalse(room.inGame(), "혼자서는 시작할 수 없다");
        Player guest = join("손님", false);
        guest.send(new SetReady(true));
        host.send(new StartRequest());
        assertFalse(room.inGame(), "2명은 1:1 P2P 대전으로 한다");
        Player third = join("셋째", false);
        host.send(new StartRequest());
        assertFalse(room.inGame(), "셋째가 준비 전");
        third.send(new SetReady(true));
        guest.send(new StartRequest());
        assertFalse(room.inGame(), "손님은 시작할 수 없다");
        host.send(new StartRequest());
        assertTrue(room.inGame());
        assertEquals(3, guest.last(MatchStart.class).players().size());
    }

    @Test
    void onlyHostChangesConfigAndChangeClearsReady() {
        Player host = join("방장", true);
        Player guest = join("손님", false);
        guest.send(new SetReady(true));
        VersusConfig item = VersusConfig.of(VersusRule.ITEM, Difficulty.HARD);
        guest.send(new SelectConfig(item));
        assertEquals(VersusRule.NORMAL, room.config().rule());
        host.send(new SelectConfig(item));
        Roster roster = guest.last(Roster.class);
        assertEquals(item, roster.config());
        assertFalse(roster.players().get(1).ready(), "설정이 바뀌면 준비가 풀린다");
    }

    @Test
    void afterMatchPlayersAreReturningUntilBackToLobby() {
        List<Player> players = startedRoom(2);
        players.get(1).send(new ToppedOut(0));
        players.get(2).send(new ToppedOut(0));
        assertFalse(room.inGame());
        assertFalse(room.canStart(), "결과 화면에 남아 있으면 시작할 수 없다");
        for (Player player : players) player.send(new BackToLobby());
        assertFalse(room.canStart(), "돌아오면 준비가 풀린다");
        players.get(1).send(new SetReady(true));
        players.get(2).send(new SetReady(true));
        assertTrue(room.canStart());
    }

    // ---- 게임: 보드·공격 ----

    @Test
    void boardIsForwardedToEveryoneElseWithSenderId() {
        List<Player> players = startedRoom(2);
        players.get(1).send(board(0, 120, 0));
        PlayerBoard forwarded = players.get(0).last(PlayerBoard.class);
        assertEquals(players.get(1).id, forwarded.playerId());
        assertEquals(120, forwarded.snapshot().score());
        assertEquals(1, players.get(2).all(PlayerBoard.class).size());
        assertTrue(players.get(1).all(PlayerBoard.class).isEmpty(), "자기 보드는 돌려받지 않는다");
    }

    @Test
    void anAttackLargerThanTheTenLineLimitIsIgnored() {
        List<Player> players = startedRoom(2);
        players.get(0).send(new SendAttack(lines(AttackLines.MAX_PENDING_LINES + 1), MultiProtocol.AUTO_TARGET));
        assertTrue(players.get(1).all(IncomingAttack.class).isEmpty());
        assertTrue(players.get(2).all(IncomingAttack.class).isEmpty());
        players.get(0).send(new SendAttack(lines(AttackLines.MAX_PENDING_LINES), MultiProtocol.AUTO_TARGET));
        assertEquals(1, players.get(1).all(IncomingAttack.class).size() + players.get(2).all(IncomingAttack.class).size(),
                "상한 안의 공격은 그대로 전달된다");
    }

    @Test
    void attackGoesToOpponentWithFewestPendingLines() {
        List<Player> players = startedRoom(2);
        players.get(1).send(board(0, 0, 5));
        players.get(2).send(board(0, 0, 1));
        players.get(0).send(new SendAttack(lines(2), MultiProtocol.AUTO_TARGET));
        IncomingAttack incoming = players.get(2).last(IncomingAttack.class);
        assertEquals(players.get(0).id, incoming.fromId());
        assertEquals(2, incoming.lines().size());
        assertTrue(players.get(1).all(IncomingAttack.class).isEmpty());
        AttackRouted routed = players.get(1).last(AttackRouted.class);
        assertEquals(players.get(2).id, routed.toId());
    }

    @Test
    void linesSentSinceLastBoardCountTowardTheLoad() {
        List<Player> players = startedRoom(2);
        players.get(0).send(new SendAttack(lines(3), MultiProtocol.AUTO_TARGET));
        Player first = players.get(1).all(IncomingAttack.class).isEmpty() ? players.get(2) : players.get(1);
        Player second = first == players.get(1) ? players.get(2) : players.get(1);
        players.get(0).send(new SendAttack(lines(2), MultiProtocol.AUTO_TARGET));
        assertEquals(1, second.all(IncomingAttack.class).size(), "방금 3줄을 받은 사람 대신 다른 사람에게 간다");
    }

    @Test
    void tiesRotateBetweenOpponents() {
        List<Player> players = startedRoom(2);
        Player sender = players.get(0);
        for (int i = 0; i < 4; i++) {
            players.get(1).send(board(i, 0, 0));
            players.get(2).send(board(i, 0, 0));
            sender.send(new SendAttack(lines(2), MultiProtocol.AUTO_TARGET));
        }
        assertEquals(2, players.get(1).all(IncomingAttack.class).size());
        assertEquals(2, players.get(2).all(IncomingAttack.class).size());
    }

    @Test
    void requestedTargetIsUsedWhenAliveAndOtherwiseAutomatic() {
        List<Player> players = startedRoom(2);
        players.get(1).send(board(0, 0, 9));
        players.get(0).send(new SendAttack(lines(2), players.get(1).id));
        assertEquals(1, players.get(1).all(IncomingAttack.class).size());
        players.get(0).send(new SendAttack(lines(2), players.get(0).id));
        assertEquals(1, players.get(2).all(IncomingAttack.class).size(), "자기 자신은 대상이 될 수 없다");
    }

    @Test
    void eliminatedPlayersNeitherSendNorReceiveAttacks() {
        List<Player> players = startedRoom(2);
        players.get(2).send(new ToppedOut(10));
        players.get(2).send(new SendAttack(lines(2), MultiProtocol.AUTO_TARGET));
        assertTrue(players.get(0).all(IncomingAttack.class).isEmpty());
        assertTrue(players.get(1).all(IncomingAttack.class).isEmpty());
        players.get(0).send(new SendAttack(lines(2), MultiProtocol.AUTO_TARGET));
        assertEquals(1, players.get(1).all(IncomingAttack.class).size());
        assertTrue(players.get(2).all(IncomingAttack.class).isEmpty());
    }

    // ---- 탈락·순위 ----

    @Test void missingFinalScoreTimesOutWithoutUsingOldBoardScore() {
        List<Player> players = readyRoom(2);
        Player host = players.get(0);
        host.send(new SelectConfig(new VersusConfig(VersusRule.TIME_LIMIT, Difficulty.NORMAL, 1)));
        players.get(1).send(new SetReady(true));
        players.get(2).send(new SetReady(true));
        host.send(new StartRequest());
        players.get(2).send(board(0, 99999, 0));
        room.advance(1000);
        long round = host.last(CollectFinalScores.class).roundId();
        host.send(new FinalScore(round, 10));
        players.get(1).send(new FinalScore(round, 20));
        room.advance(5000);
        assertFalse(room.inGame());
        assertEquals(ConnectionState.DISCONNECTED, players.get(2).channel.state());
        assertEquals(players.get(1).id, host.last(MatchEnd.class).standings().get(0).playerId());
    }

    @Test
    void placesFollowEliminationOrderAndLastSurvivorWins() {
        List<Player> players = startedRoom(3);
        players.get(2).send(new ToppedOut(30));
        assertEquals(4, players.get(0).last(PlayerOut.class).place());
        players.get(0).send(new ToppedOut(50));
        assertEquals(3, players.get(1).last(PlayerOut.class).place());
        assertTrue(room.inGame());
        players.get(3).send(new ToppedOut(70));
        assertFalse(room.inGame());
        List<Standing> standings = players.get(0).last(MatchEnd.class).standings();
        assertEquals(List.of(players.get(1).id, players.get(3).id, players.get(0).id, players.get(2).id),
                standings.stream().map(Standing::playerId).toList());
        assertEquals(List.of(1, 2, 3, 4), standings.stream().map(Standing::place).toList());
        assertEquals("손님1", standings.get(0).name());
    }

    @Test
    void disconnectedPlayerIsEliminatedAndGameContinues() {
        List<Player> players = startedRoom(2);
        players.get(1).channel.close();
        PlayerOut out = players.get(0).last(PlayerOut.class);
        assertTrue(out.disconnected());
        assertEquals(3, out.place());
        assertTrue(room.inGame());
        assertEquals(2, players.get(2).last(Roster.class).players().size());
    }

    @Test
    void hostDisconnectClosesRoomForEveryone() {
        List<Player> players = readyRoom(2);
        boolean[] closed = {false};
        room.setOnClosed(() -> closed[0] = true);
        players.get(0).channel.close();
        assertTrue(closed[0]);
        assertTrue(room.closed());
        assertEquals(ConnectionState.DISCONNECTED, players.get(1).channel.state());
        assertEquals(ConnectionState.DISCONNECTED, players.get(2).channel.state());
    }

    @Test
    void guestLeavingLobbyIsRemovedFromRoster() {
        List<Player> players = readyRoom(2);
        players.get(2).channel.close();
        assertEquals(2, players.get(1).last(Roster.class).players().size());
    }

    // ---- 시간제한 ----

    @Test
    void timeLimitRanksSurvivorsByScoreWithTies() {
        Player host = join("방장", true);
        host.send(new SelectConfig(VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.NORMAL)));
        List<Player> players = new ArrayList<>(List.of(host));
        for (int i = 1; i <= 3; i++) {
            Player guest = join("손님" + i, false);
            guest.send(new SetReady(true));
            players.add(guest);
        }
        host.send(new StartRequest());
        players.get(3).send(new ToppedOut(999));
        host.send(board(0, 300, 0));
        players.get(1).send(board(0, 500, 0));
        players.get(2).send(board(0, 300, 0));
        room.advance(VersusConfig.DEFAULT_TIME_LIMIT_SECONDS * 1000 - 1);
        assertTrue(room.inGame());
        room.advance(MultiRoom.TICK_MS);
          assertTrue(room.inGame(), "최신 보드가 아니라 생존자의 확정 점수를 기다린다");
          long round = host.last(CollectFinalScores.class).roundId();
          host.send(new FinalScore(round, 300));
          host.send(new FinalScore(round, 99_999));
          host.send(board(1, 99_999, 0));
          players.get(1).send(new FinalScore(round + 1, 99_999));
          players.get(1).send(new FinalScore(round, 900));
          assertTrue(room.inGame());
          players.get(2).send(new FinalScore(round, 300));
        assertFalse(room.inGame());
        List<Standing> standings = host.last(MatchEnd.class).standings();
        assertEquals(List.of(1, 2, 2, 4), standings.stream().map(Standing::place).toList());
        assertEquals(players.get(1).id, standings.get(0).playerId());
          assertEquals(900, standings.get(0).score(), "종료 직전 확정 점수 반영");
        assertEquals(players.get(3).id, standings.get(3).playerId(), "먼저 탈락한 사람은 점수가 높아도 꼴찌");
    }

    @Test
    void canStartRuleIsSharedWithClients() {
        PlayerInfo host = new PlayerInfo(1, "a", true, false, true);
        PlayerInfo ready = new PlayerInfo(2, "b", false, true, true);
        assertFalse(MultiRoom.canStart(List.of(host, ready)), "2명은 1:1 P2P");
        assertTrue(MultiRoom.canStart(List.of(host, ready, new PlayerInfo(3, "c", false, true, true))));
        assertFalse(MultiRoom.canStart(List.of(host, ready, new PlayerInfo(3, "c", false, true, false))));
    }
}
