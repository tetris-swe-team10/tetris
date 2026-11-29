package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.multi.MultiConnector;
import com.team10.tetris.multi.MultiGameLauncher;
import com.team10.tetris.multi.MultiLobbyFlow;
import com.team10.tetris.multi.MultiMatch;
import com.team10.tetris.multi.MultiProtocol.MatchStart;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.multi.MultiProtocol.Standing;
import com.team10.tetris.multi.MultiServer;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.SocketConnectionChannel;

/** localhost 실제 소켓: 방 만들기 → 3명 입장 → 준비 → 시작 → 탈락·순위 → 대기실 복귀 → 재경기, 정원 초과, 방장 퇴장. */
@Timeout(60)
class MultiLocalhostTest {

    private final ExecutorService ui = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "test-ui");
        thread.setDaemon(true);
        return thread;
    });
    private final List<MultiServer> servers = new CopyOnWriteArrayList<>();
    private final List<ConnectionChannel> channels = new CopyOnWriteArrayList<>();

    /** 참가자 한 명: 첫 화면 흐름, 입장 후 대기실, 시작되면 게임. */
    private final class Client implements MultiGameLauncher {
        final MultiConnectFlow connect;
        volatile MultiLobbyFlow lobby;
        volatile MultiMatch match;
        volatile Exit exit;
        final List<String> leaveNotices = new CopyOnWriteArrayList<>();
        int starts;

        Client() {
            connect = new MultiConnectFlow(connector, null);
            connect.setOnJoined((channel, id, server) -> {
                lobby = new MultiLobbyFlow(channel, id, server, this);
                lobby.setOnLeave(leaveNotices::add);
                lobby.start();
            });
        }

        @Override
        public void start(ConnectionChannel channel, int myId, MatchStart start, Exit exit) {
            MultiMatch created = new MultiMatch(channel, myId, start);
            created.install();
            match = created;
            this.exit = exit;
            starts++;
        }

        /** 블록을 계속 떨어뜨려 막히게 한다. */
        void topOut() {
            for (int i = 0; i < 400 && !match.iAmOut(); i++) {
                match.handle(GameCommand.HARD_DROP);
                match.advance(400);
            }
            assertTrue(match.iAmOut(), "막히지 않음");
        }
    }

    private final MultiConnector connector = new MultiConnector() {
        @Override
        public MultiServer openServer() throws IOException {
            MultiServer server = MultiServer.open(0);
            servers.add(server);
            return server;
        }

        @Override
        public ConnectionChannel connect(String host, int port) {
            var channel = SocketConnectionChannel.connect(host, port, 2_000, ui);
            channels.add(channel); return channel;
        }

        @Override
        public int port() {
            return servers.isEmpty() ? 0 : servers.get(servers.size() - 1).port();
        }
    };

    @AfterEach
    void tearDown() throws InterruptedException {
        channels.forEach(ConnectionChannel::close);
        servers.forEach(MultiServer::close);
        ui.shutdown();
        ui.awaitTermination(2, TimeUnit.SECONDS);
    }

    private <T> T onUi(Callable<T> task) throws Exception {
        return ui.submit(task).get(5, TimeUnit.SECONDS);
    }

    private void run(Runnable task) throws Exception {
        onUi(() -> {
            task.run();
            return null;
        });
    }

    private void await(BooleanSupplier condition, String what) throws Exception {
        long deadline = System.currentTimeMillis() + 8_000;
        while (!onUi(condition::getAsBoolean)) {
            if (System.currentTimeMillis() > deadline) fail("시간 안에 확인되지 않음: " + what);
            Thread.sleep(10);
        }
    }

    private Client host() throws Exception {
        Client host = onUi(Client::new);
        run(() -> host.connect.createRoom("방장"));
        await(() -> host.lobby != null && host.lobby.players().size() == 1, "방장 입장");
        return host;
    }

    private Client guest(String name) throws Exception {
        Client guest = onUi(Client::new);
        run(() -> {
            guest.connect.chooseJoin(name);
            guest.connect.setRoomCode(servers.get(servers.size() - 1).roomCode());
            guest.connect.join("127.0.0.1");
        });
        await(() -> guest.lobby != null || !guest.connect.notice().isEmpty() && guest.connect.noticeIsError(),
                name + " 입장 결과");
        return guest;
    }

    @Test
    void guestWithAWrongOrMissingRoomCodeIsRejectedButTheRightCodeEntersTheSameRoom() throws Exception {
        Client host = host();
        String right = servers.get(servers.size() - 1).roomCode();
        assertTrue(right.matches("\\d{6}"), "방 코드는 숫자 6자리");
        assertEquals(right, host.lobby.roomCode(), "방장 대기실에 방 코드가 보인다");
        String wrong = right.equals("000000") ? "000001" : "000000";
        for (String code : new String[] {wrong, "", "abc"}) {
            Client stranger = onUi(Client::new);
            run(() -> {
                stranger.connect.chooseJoin("낯선 사람");
                stranger.connect.setRoomCode(code);
                stranger.connect.join("127.0.0.1");
            });
            await(() -> !stranger.connect.notice().isEmpty() && stranger.connect.noticeIsError(), "거절 안내(코드 " + code + ")");
            assertNull(stranger.lobby, "틀린 코드로는 대기실에 들어가지 못한다");
            assertTrue(stranger.connect.notice().contains("방 코드"), stranger.connect.notice());
        }
        assertEquals(1, onUi(() -> host.lobby.players().size()), "낯선 사람이 자리를 차지하지 못했다");
        Client friend = guest("친구");
        assertNotNull(friend.lobby, "맞는 코드로는 들어간다");
        assertNull(friend.lobby.roomCode(), "손님 대기실에는 방 코드가 없다(방장만 안다)");
        await(() -> host.lobby.players().size() == 2, "친구 입장");
    }

    @Test
    void fourPlayersPlayRankReturnAndRematch() throws Exception {
        Client host = host();
        List<Client> guests = new ArrayList<>();
        for (String name : List.of("가", "나", "다")) guests.add(guest(name));
        await(() -> host.lobby.players().size() == 4, "4명 목록");
        assertTrue(onUi(() -> host.lobby.isHost()));
        assertFalse(onUi(() -> guests.get(0).lobby.isHost()));
        assertFalse(onUi(host.lobby::canStart), "준비 전");

        for (Client guest : guests) run(guest.lobby::toggleReady);
        await(host.lobby::canStart, "모두 준비");
        run(host.lobby::requestStart);
        await(() -> host.match != null && guests.stream().allMatch(g -> g.match != null), "모두 게임 시작");
        assertEquals(3, onUi(() -> host.match.opponents().size()));
        await(() -> host.match.board(guests.get(2).match.myId()).isPresent(), "상대 보드 수신");

        run(guests.get(2)::topOut);
        await(() -> host.match.place(guests.get(2).match.myId()).orElse(0) == 4, "4위 탈락 알림");
        run(guests.get(1)::topOut);
        await(() -> host.match.place(guests.get(1).match.myId()).orElse(0) == 3, "3위 탈락 알림");
        run(guests.get(0)::topOut);
        await(() -> guests.stream().allMatch(g -> g.match.standings().isPresent())
                && host.match.standings().isPresent(), "결과");
        List<Standing> standings = onUi(() -> host.match.standings().orElseThrow());
        assertEquals("방장", standings.get(0).name());
        assertEquals(List.of(1, 2, 3, 4), standings.stream().map(Standing::place).toList());
        assertEquals(List.of("방장", "가", "나", "다"), standings.stream().map(Standing::name).toList());

        run(host.exit::returnToLobby);
        await(() -> !host.lobby.canStart() && host.lobby.players().stream()
                .filter(p -> !p.host()).noneMatch(PlayerInfo::inLobby), "손님은 아직 돌아오는 중");
        for (Client guest : guests) run(guest.exit::returnToLobby);
        for (Client guest : guests) run(guest.lobby::toggleReady);
        await(host.lobby::canStart, "다시 모두 준비");
        run(host.lobby::requestStart);
        await(() -> host.starts == 2 && guests.stream().allMatch(g -> g.starts == 2), "재경기");
    }

    @Test
    void threePlayersKeepChatFromLobbyThroughGameAndResults() throws Exception {
        Client host = host(), first = guest("first"), second = guest("second");
        await(() -> host.lobby.players().size() == 3, "3명 입장");
        run(() -> host.lobby.chat().sendText("lobby"));
        await(() -> first.lobby.chat().entries().size() == 1 && second.lobby.chat().entries().size() == 1, "대기실 채팅");
        run(first.lobby::toggleReady); run(second.lobby::toggleReady);
        await(host.lobby::canStart, "채팅 후 준비"); run(host.lobby::requestStart);
        await(() -> host.match != null && first.match != null && second.match != null, "게임 시작");
        run(() -> first.lobby.chat().sendEmoji("THUMBS_UP"));
        await(() -> host.lobby.chat().entries().size() == 2 && second.lobby.chat().entries().size() == 2, "게임 중 채팅");
        run(second::topOut); run(first::topOut);
        await(() -> host.match.standings().isPresent(), "게임 결과");
        run(host.exit::returnToLobby);
        run(() -> second.lobby.chat().sendText("result"));
        await(() -> host.lobby.chat().entries().size() == 3, "대기실 복귀 후 채팅");
        assertEquals(java.util.Arrays.asList("lobby", null, "result"), onUi(() -> host.lobby.chat().entries().stream().map(e -> e.text()).toList()));
    }

    @Test
    void fifthPlayerSeesFullRoomNotice() throws Exception {
        Client host = host();
        for (String name : List.of("가", "나", "다")) guest(name);
        await(() -> host.lobby.players().size() == 4, "4명");
        Client fifth = guest("라");
        assertNull(fifth.lobby);
        assertTrue(onUi(() -> fifth.connect.notice()).contains("가득"));
        assertEquals(MultiConnectFlow.Step.JOIN_INPUT, onUi(fifth.connect::step));
    }

    @Test
    void hostLeavingSendsGuestsBackWithNotice() throws Exception {
        Client host = host();
        Client guest = guest("가");
        await(() -> host.lobby.players().size() == 2, "2명");
        run(host.lobby::leave);
        await(() -> !guest.leaveNotices.isEmpty(), "손님이 방에서 나감");
        assertTrue(guest.leaveNotices.get(0).contains("방장"));
        assertTrue(servers.get(0).closed());
    }

    @Test
    void joiningWithoutServerFailsWithNotice() throws Exception {
        Client lonely = onUi(Client::new);
        run(() -> {
            lonely.connect.chooseJoin("혼자");
            lonely.connect.join("not an ip");
        });
        assertEquals(P2pConnectFlow.INVALID_ADDRESS, onUi(lonely.connect::notice));
    }
}
