package com.team10.tetris.server;

import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.*;
import com.team10.tetris.multi.*;
import com.team10.tetris.multi.MultiProtocol.*;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.server.OnlineProtocol.*;

/** 기존 MultiRoom의 준비·시작·공격·순위를 재사용하되 모든 게임 엔진을 서버 안에서 진행한다. */
final class ServerRoom {
    final String code, title;
    final Mode mode;
    final VersusConfig config;
    private final AccountRepository accounts;
    private final MultiRoom room = new MultiRoom(1, 2, true);
    private final Map<UUID, Player> players = new LinkedHashMap<>();
    private final Set<Integer> rematchVotes = new HashSet<>();
    private Map<Integer, UUID> roundUsers = Map.of();
    private UUID roundId;
    private List<Standing> results = List.of();
    private boolean recorded;

    ServerRoom(String code, String title, Mode mode, VersusConfig config, AccountRepository accounts) {
        this.code = code; this.title = title; this.mode = Objects.requireNonNull(mode);
        this.config = Objects.requireNonNull(config); this.accounts = accounts;
        if (config.timeLimitSeconds() > 3600) throw new IllegalArgumentException("Time limit exceeds one hour");
        if (mode == Mode.RANKED && (config.rule() != VersusRule.NORMAL || config.difficulty() != com.team10.tetris.game.Difficulty.NORMAL))
            throw new IllegalArgumentException("Ranked: normal mode and normal difficulty");
    }

    RoomInfo info() { return new RoomInfo(code, title, mode, players.size(), mode == Mode.RANKED ? 2 : 4, room.inGame()); }
    boolean empty() { return players.isEmpty() && (results.isEmpty() || recorded); }

    void join(UUID id, Consumer<NetMessage> send) {
        if (!results.isEmpty() && !recorded) throw new RequestFailure("STORE_FAILED", "이전 경기 결과를 저장 중입니다.");
        if (room.inGame()) throw new RequestFailure("ROOM_IN_PROGRESS", "게임이 진행 중인 방입니다.");
        if (players.size() >= info().capacity()) throw new RequestFailure("ROOM_FULL", "방의 정원이 찼습니다.");
        if (players.containsKey(id)) throw new IllegalStateException("Already in room");
        boolean host = players.isEmpty();
        RoomChannel[] channels = RoomChannel.pair();
        Player player = new Player(id, send, channels[1]);
        players.put(id, player);
        channels[1].setOnMessage(player::lobbyMessage);
        room.attach(channels[0]);
        player.channel.send(new Join(accounts.get(id).profile().nickname(), host ? 1 : 0));
        if (host) player.channel.send(new SelectConfig(config));
        publish();
    }

    void leave(UUID id) {
        Player player = players.remove(id);
        if (player == null) return;
        rematchVotes.remove(player.id);
        player.channel.close();
        publish();
    }

    void ready(UUID id, boolean value) {
        Player p = require(id);
        if (room.inGame()) throw new IllegalStateException("Game is in progress");
        p.channel.send(new SetReady(value)); publish();
    }

    void start(UUID id) {
        if (!results.isEmpty() && !recorded) throw new RequestFailure("STORE_FAILED", "이전 경기 결과를 저장 중입니다.");
        Player p = require(id);
        if (!isHost(p.id)) throw new RequestFailure("NOT_OWNER", "방장만 시작할 수 있습니다.");
        if (!room.canStart()) throw new RequestFailure("NOT_READY", "두 명 이상 입장하고 모두 준비해야 합니다.");
        p.channel.send(new StartRequest()); publish();
    }

    void play(UUID id, GameCommand command) {
        Player p = require(id);
        if (p.match == null || p.match.finished()) throw new IllegalStateException("No active game");
        p.match.handle(Objects.requireNonNull(command));
    }
    void chat(UUID id, RoomChat.Send message) { require(id).channel.send(message); }

    void rematch(UUID id, boolean agree) {
        if (results.isEmpty() || room.inGame()) throw new IllegalStateException("No completed match");
        if (!recorded) throw new IllegalStateException("Result save is pending");
        Player p = require(id);
        if (agree) rematchVotes.add(p.id); else rematchVotes.remove(p.id);
        if (players.size() >= 2 && players.values().stream().allMatch(player -> rematchVotes.contains(player.id))) {
            for (Player player : players.values()) {
                player.channel.setOnMessage(player::lobbyMessage);
                player.channel.send(new BackToLobby());
                player.channel.send(new SetReady(true));
            }
            Player host = players.values().stream().filter(player -> isHost(player.id)).findFirst().orElseThrow();
            host.channel.send(new StartRequest());
        }
        publish();
    }

    void advance(int elapsedMs) {
        for (Player p : List.copyOf(players.values())) if (p.match != null) p.match.advance(elapsedMs);
        room.advance(elapsedMs);
        if (!results.isEmpty() && !recorded) recordResult();
        publish();
    }

    private boolean isHost(int id) { return room.players().stream().anyMatch(p -> p.id() == id && p.host()); }
    private Player require(UUID id) { return Objects.requireNonNull(players.get(id), "Player not in room"); }

    private void beginRound() {
        results = List.of(); recorded = false; roundId = UUID.randomUUID(); rematchVotes.clear();
        Map<Integer, UUID> users = new LinkedHashMap<>();
        for (Player p : players.values()) users.put(p.id, p.userId);
        roundUsers = Map.copyOf(users);
    }

    private void observeResult(Player from) {
        if (from.match == null || from.match.standings().isEmpty()) return;
        results = from.match.standings().orElseThrow();
        recordResult();
    }

    private void recordResult() {
        if (!recorded) {
            Map<UUID, Integer> places = new LinkedHashMap<>();
            for (Standing result : results) places.put(roundUsers.get(result.playerId()), result.place());
            try {
                accounts.finish(roundId, places, mode == Mode.RANKED);
                recorded = true;
                for (Player p : players.values()) p.send.accept(new Profile(accounts.get(p.userId)));
            } catch (IOException failure) {
                for (Player p : players.values()) p.send.accept(new OnlineProtocol.Error("STORE_FAILED", "Result save failed; retrying"));
            }
        }
    }

    void publish() {
        Map<Integer, GameSnapshot> boards = new LinkedHashMap<>();
        for (Player p : players.values()) if (p.match != null) boards.put(p.id, p.match.mySnapshot());
        for (Player p : players.values()) p.send.accept(new RoomState(info(), config, p.id, room.players(), boards, results, rematchVotes,
                p.match == null ? -1 : p.match.remainingTimeMs(), p.match == null ? List.of() : p.match.recentAttacks(),
                p.match == null ? 0 : p.match.myLandingCount()));
    }

    private final class Player {
        final UUID userId;
        final Consumer<NetMessage> send;
        final RoomChannel channel;
        int id;
        MultiMatch match;
        Player(UUID userId, Consumer<NetMessage> send, RoomChannel channel) {
            this.userId = userId; this.send = send; this.channel = channel;
        }
        void lobbyMessage(NetMessage message) {
            if (message instanceof RoomChat.Event || message instanceof RoomChat.Failure) send.accept(message);
            else if (message instanceof Welcome welcome) id = welcome.yourId();
            else if (message instanceof MatchStart start) {
                if (roundId == null || !results.isEmpty()) beginRound();
                match = new MultiMatch(channel, id, start);
                match.setOnChange(() -> observeResult(this));
                match.setOnChat(send);
                match.install();
            }
        }
    }
}
