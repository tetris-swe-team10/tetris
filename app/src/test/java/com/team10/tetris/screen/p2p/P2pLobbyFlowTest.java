package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusResult;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.BoardStateMessage;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.FakeConnectionChannel;
import com.team10.tetris.net.LobbyState;
import com.team10.tetris.net.MatchResultMessage;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.net.P2pGameLauncher;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.ReadyChanged;
import com.team10.tetris.net.StartGame;

/** 대기실 상태 흐름과 게임 전환 계약. 가짜 채널로 한쪽씩 확인한다. */
class P2pLobbyFlowTest {

    /** start가 불리면 게임 핸들러를 설치하고 받은 메시지를 모은다 (C 구현 흉내). */
    private static final class RecordingLauncher implements P2pGameLauncher {
        final List<VersusConfig> started = new ArrayList<>();
        final List<NetMessage> gameMessages = new ArrayList<>();
        Exit exit;

        @Override
        public void start(ConnectionChannel channel, P2pRole role, VersusConfig config, Exit exit) {
            started.add(config);
            this.exit = exit;
            channel.setOnMessage(gameMessages::add);
        }
    }

    private final FakeConnectionChannel channel = new FakeConnectionChannel();
    private final RecordingLauncher launcher = new RecordingLauncher();
    private final List<String> left = new ArrayList<>();
    private final List<Boolean> leftWithError = new ArrayList<>();

    private P2pLobbyFlow lobby(P2pRole role) {
        P2pLobbyFlow flow = new P2pLobbyFlow(channel, role, launcher);
        flow.setOnLeave((message, error) -> {
            left.add(message);
            leftWithError.add(error);
        });
        flow.start();
        return flow;
    }

    private NetMessage lastSent() {
        List<NetMessage> sent = channel.sentMessages();
        return sent.get(sent.size() - 1);
    }

    private static BoardStateMessage board(long sequence) {
        return new BoardStateMessage(sequence, new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL)).snapshot());
    }

    @Test
    void serverAnnouncesDefaultSettingsOnStart() {
        P2pLobbyFlow server = lobby(P2pRole.SERVER);
        VersusConfig normal = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
        assertEquals(new LobbyState(normal, false, false, true), lastSent());
        assertEquals(normal, server.config());
        assertTrue(server.canChangeSettings());
    }

    @Test
    void serverSettingChangeIsSentAndClearsBothReady() {
        P2pLobbyFlow server = lobby(P2pRole.SERVER);
        server.toggleReady();
        channel.receiveFromPeer(new ReadyChanged(false));
        server.toggleReady();
        server.toggleReady();
        assertTrue(server.myReady());

        server.selectRule(VersusRule.TIME_LIMIT);
        VersusConfig timed = VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.NORMAL);
        assertEquals(new LobbyState(timed, false, false, true), lastSent());
        assertFalse(server.myReady());

        server.selectDifficulty(Difficulty.HARD);
        assertEquals(new LobbyState(VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.HARD), false, false, true), lastSent());
        assertTrue(launcher.started.isEmpty());
    }

    @Test
    void sameSettingDoesNotResend() {
        P2pLobbyFlow server = lobby(P2pRole.SERVER);
        int before = channel.sentMessages().size();
        server.selectRule(VersusRule.NORMAL);
        server.selectDifficulty(Difficulty.NORMAL);
        assertEquals(before, channel.sentMessages().size());
    }

    @Test
    void gameStartsOnlyWhenBothAreReady() {
        P2pLobbyFlow server = lobby(P2pRole.SERVER);
        server.toggleReady();
        assertTrue(launcher.started.isEmpty());
        assertEquals(new LobbyState(server.config(), true, false, true), lastSent());

        channel.receiveFromPeer(new ReadyChanged(true));
        assertEquals(List.of(server.config()), launcher.started);
        assertTrue(channel.sentMessages().contains(new StartGame(server.config())));
        assertTrue(server.inGame());
        assertFalse(server.canChangeSettings());
    }

    @Test
    void clientReadyFirstThenServerReadyStartsGame() {
        P2pLobbyFlow server = lobby(P2pRole.SERVER);
        channel.receiveFromPeer(new ReadyChanged(true));
        assertTrue(server.peerReady());
        assertTrue(launcher.started.isEmpty());
        server.toggleReady();
        assertEquals(1, launcher.started.size());
    }

    @Test
    void clientShowsServerStateAndRequestsReady() {
        P2pLobbyFlow client = lobby(P2pRole.CLIENT);
        VersusConfig item = VersusConfig.of(VersusRule.ITEM, Difficulty.EASY);
        channel.receiveFromPeer(new LobbyState(item, true, false, true));
        assertEquals(item, client.config());
        assertTrue(client.peerReady());
        assertFalse(client.myReady());
        assertFalse(client.canChangeSettings());

        client.toggleReady();
        assertEquals(new ReadyChanged(true), lastSent());
        assertFalse(client.myReady(), "서버가 상태를 보내기 전까지 그대로");

        channel.receiveFromPeer(new LobbyState(item, true, true, true));
        assertTrue(client.myReady());
        client.toggleReady();
        assertEquals(new ReadyChanged(false), lastSent());
    }

    @Test
    void clientCannotChangeSettings() {
        P2pLobbyFlow client = lobby(P2pRole.CLIENT);
        client.selectRule(VersusRule.ITEM);
        client.selectDifficulty(Difficulty.HARD);
        assertTrue(channel.sentMessages().isEmpty());
        assertEquals(VersusRule.NORMAL, client.config().rule());
    }

    @Test
    void firstBoardStateAfterStartReachesGameHandler() {
        P2pLobbyFlow client = lobby(P2pRole.CLIENT);
        VersusConfig config = VersusConfig.of(VersusRule.ITEM, Difficulty.HARD);
        channel.receiveFromPeer(new StartGame(config));
        channel.receiveFromPeer(board(1));

        assertEquals(List.of(config), launcher.started);
        assertEquals(config, client.config());
        assertEquals(1, launcher.gameMessages.size());
        assertInstanceOf(BoardStateMessage.class, launcher.gameMessages.get(0));
    }

    @Test
    void returnToLobbyReinstallsLobbyAndAllowsRematch() {
        P2pLobbyFlow server = lobby(P2pRole.SERVER);
        List<String> returned = new ArrayList<>();
        server.setOnReturnToLobby(() -> returned.add("lobby"));
        server.toggleReady();
        channel.receiveFromPeer(new ReadyChanged(true));

        launcher.exit.returnToLobby();
        assertEquals(List.of("lobby"), returned);
        assertFalse(server.inGame());
        assertFalse(server.myReady());
        assertFalse(server.peerReady());
        assertEquals(new LobbyState(server.config(), false, false, false), lastSent());

        channel.receiveFromPeer(new ReadyChanged(true));
        assertTrue(server.peerReady(), "대기실 핸들러가 다시 메시지를 받음");
        server.toggleReady();
        assertEquals(2, launcher.started.size());
    }

    @Test
    void clientReturningToLobbyAnnouncesNotReady() {
        lobby(P2pRole.CLIENT);
        channel.receiveFromPeer(new StartGame(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL)));
        launcher.exit.returnToLobby();
        assertEquals(new ReadyChanged(false), lastSent());

        launcher.exit.returnToLobby();
        assertEquals(1, channel.sentMessages().size(), "두 번 불려도 한 번만 처리");
    }

    /**
     * 클라이언트가 기권하고 바로 대기실로 온 직후, 서버가 같은 순간 확정한 결과(막힘·시간 만료)나
     * 마지막 보드 상태가 늦게 도착해도 대기실은 무시한다(게임 재시작·상태 변화·전송 없음). PR #201 리뷰.
     */
    @Test
    void lateGameMessagesAfterForfeitReturnAreIgnoredInLobby() {
        P2pLobbyFlow client = lobby(P2pRole.CLIENT);
        List<String> changes = new ArrayList<>();
        client.setOnChange(() -> changes.add("change"));
        channel.receiveFromPeer(new StartGame(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL)));
        launcher.exit.returnToLobby(); // 기권하고 바로 대기실로
        int sentBefore = channel.sentMessages().size();
        changes.clear();

        channel.receiveFromPeer(new MatchResultMessage(new VersusResult(PlayerSide.PLAYER2, VersusResult.Reason.TOPPED_OUT)));
        channel.receiveFromPeer(board(99));

        assertEquals(1, launcher.started.size(), "게임을 다시 시작하지 않음");
        assertFalse(client.inGame());
        assertFalse(client.myReady());
        assertTrue(changes.isEmpty(), "대기실 화면 상태가 바뀌지 않음");
        assertEquals(sentBefore, channel.sentMessages().size(), "아무것도 보내지 않음");
        assertTrue(left.isEmpty(), "대기실을 떠나지 않음");

        // 이후 서버가 대기실로 돌아오면 평소처럼 처리한다.
        channel.receiveFromPeer(new LobbyState(client.config(), false, false, true));
        assertEquals(List.of("change"), changes);
    }

    @Test
    void clientCannotReadyBeforeServerStateArrives() {
        P2pLobbyFlow client = lobby(P2pRole.CLIENT);
        assertFalse(client.peerInLobby());
        assertFalse(client.canToggleReady());
        client.toggleReady();
        assertTrue(channel.sentMessages().isEmpty());

        channel.receiveFromPeer(new LobbyState(client.config(), false, false, true));
        assertTrue(client.canToggleReady());
    }

    @Test
    void clientReturningFirstWaitsUntilServerIsBack() {
        P2pLobbyFlow client = lobby(P2pRole.CLIENT);
        VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
        channel.receiveFromPeer(new LobbyState(config, false, false, true));
        channel.receiveFromPeer(new StartGame(config));

        launcher.exit.returnToLobby();
        assertEquals(new ReadyChanged(false), lastSent(), "돌아왔음을 알림 (서버가 게임 화면이면 버려질 수 있음)");
        assertFalse(client.peerInLobby());
        int sent = channel.sentMessages().size();
        client.toggleReady();
        assertEquals(sent, channel.sentMessages().size(), "서버가 돌아오기 전에는 준비 불가");

        // 서버가 돌아와 "클라이언트는 아직 없음" 상태를 보내면, 클라이언트가 다시 알린다.
        channel.receiveFromPeer(new LobbyState(config, false, false, false));
        assertTrue(client.peerInLobby());
        assertEquals(new ReadyChanged(false), lastSent());
        assertEquals(sent + 1, channel.sentMessages().size());

        channel.receiveFromPeer(new LobbyState(config, false, false, true));
        assertEquals(sent + 1, channel.sentMessages().size(), "이미 반영됐으면 다시 보내지 않음");
        client.toggleReady();
        assertEquals(new ReadyChanged(true), lastSent());
    }

    @Test
    void serverReturningFirstWaitsUntilClientIsBack() {
        P2pLobbyFlow server = lobby(P2pRole.SERVER);
        server.toggleReady();
        channel.receiveFromPeer(new ReadyChanged(true));

        launcher.exit.returnToLobby();
        assertFalse(server.peerInLobby());
        assertFalse(server.canToggleReady());
        assertTrue(server.canChangeSettings(), "설정은 미리 바꿀 수 있음");
        server.toggleReady();
        assertFalse(server.myReady());

        channel.receiveFromPeer(new ReadyChanged(false));
        assertTrue(server.peerInLobby());
        assertEquals(new LobbyState(server.config(), false, false, true), lastSent());
        server.toggleReady();
        assertTrue(server.myReady());
        assertEquals(1, launcher.started.size(), "클라이언트가 준비하기 전에는 시작하지 않음");
    }

    @Test
    void disconnectInLobbyLeavesWithError() {
        lobby(P2pRole.SERVER);
        channel.changeState(ConnectionState.DISCONNECTED);
        assertEquals(List.of(P2pLobbyFlow.CONNECTION_LOST), left);
        assertEquals(List.of(true), leftWithError);
    }

    @Test
    void returnToP2pStartClosesChannelAndLeavesWithError() {
        P2pLobbyFlow server = lobby(P2pRole.SERVER);
        server.toggleReady();
        channel.receiveFromPeer(new ReadyChanged(true));

        launcher.exit.returnToP2pStart();
        assertEquals(ConnectionState.DISCONNECTED, channel.state());
        assertEquals(List.of(P2pLobbyFlow.CONNECTION_LOST), left);
        launcher.exit.returnToLobby();
        assertEquals(1, left.size());
    }

    @Test
    void leavingClosesChannelWithoutError() {
        P2pLobbyFlow client = lobby(P2pRole.CLIENT);
        client.leave();
        client.leave();
        assertEquals(ConnectionState.DISCONNECTED, channel.state());
        assertEquals(List.of(P2pLobbyFlow.LEFT_BY_ME), left);
        assertEquals(List.of(false), leftWithError);
        client.toggleReady();
        assertTrue(channel.sentMessages().isEmpty());
    }

    @Test
    void lagStateIsShownAndClearedInLobby() {
        P2pLobbyFlow server = lobby(P2pRole.SERVER);
        List<String> changes = new ArrayList<>();
        server.setOnChange(() -> changes.add(server.lagging() ? "lag" : "ok"));
        assertEquals(0, server.latencyMs());

        channel.changeState(ConnectionState.LAGGING);
        assertTrue(server.lagging());
        channel.changeState(ConnectionState.CONNECTED);
        assertFalse(server.lagging());
        assertEquals(List.of("lag", "ok"), changes);
        assertTrue(left.isEmpty(), "랙은 끊김이 아님");
    }

    @Test
    void describesConfigInOneLine() {
        assertEquals("일반 · Normal", P2pLobbyScreen.describe(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL)));
        assertEquals("시간제한 120초 · Hard", P2pLobbyScreen.describe(VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.HARD)));
    }

    @Test
    void lobbyMessagesPassTheReceiveFilter() {
        VersusConfig config = VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.EASY);
        FakeConnectionChannel peer = new FakeConnectionChannel();
        List<NetMessage> got = new ArrayList<>();
        peer.setOnMessage(got::add);
        peer.receiveFromPeer(new LobbyState(config, true, false, true));
        peer.receiveFromPeer(new ReadyChanged(true));
        peer.receiveFromPeer(new StartGame(config));
        assertEquals(List.of(new LobbyState(config, true, false, true), new ReadyChanged(true), new StartGame(config)), got);
    }
}
