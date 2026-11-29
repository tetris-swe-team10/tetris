package com.team10.tetris.server;

import java.util.*;
import java.util.function.Consumer;
import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.multi.*;
import com.team10.tetris.multi.MultiProtocol.*;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.server.OnlineProtocol.*;

/** 플레이어 PC에서는 엔진을 진행하지 않고 서버 상태를 그리며 입력 명령만 보낸다. */
public final class OnlineGameModel implements MultiGameModel {
    private final OnlineClient client;
    private final List<PlayerInfo> originalPlayers;
    private RoomState state;
    private Runnable changed = () -> { };
    public OnlineGameModel(OnlineClient client, RoomState initial, Consumer<Account> profileChanged) {
        this.client = client; state = initial; originalPlayers = initial.players();
        client.onMessage(message -> {
            if (message instanceof RoomState update) { state = update; changed.run(); }
            else if (message instanceof Profile profile) profileChanged.accept(profile.account());
        });
        client.onStateChanged(connection -> changed.run());
    }
    public RoomState state() { return state; }
    public int myId() { return state.myId(); }
    public VersusConfig config() { return state.config(); }
    public List<PlayerInfo> players() { return originalPlayers; }
    public List<PlayerInfo> opponents() { return originalPlayers.stream().filter(p -> p.id() != myId()).toList(); }
    public String nameOf(int id) { return originalPlayers.stream().filter(p -> p.id() == id).map(PlayerInfo::name).findFirst().orElse("?"); }
    public GameSnapshot mySnapshot() { return state.boards().get(myId()); }
    public int myLandingCount() { return state.myLandingCount(); }
    public Optional<GameSnapshot> board(int id) { return Optional.ofNullable(state.boards().get(id)); }
    public Optional<Integer> place(int id) { return state.results().stream().filter(s -> s.playerId() == id).map(Standing::place).findFirst(); }
    public boolean leftGame(int id) { return state.players().stream().noneMatch(p -> p.id() == id); }
    public boolean iAmOut() { return mySnapshot().state() == GameState.GAME_OVER || leftGame(myId()); }
    public long remainingTimeMs() { return state.remainingMs(); }
    public Optional<List<Standing>> standings() { return state.results().isEmpty() ? Optional.empty() : Optional.of(state.results()); }
    public boolean finished() { return disconnected() || !state.results().isEmpty(); }
    public boolean disconnected() { return client.state() == ConnectionState.DISCONNECTED; }
    public boolean lagging() { return client.state() == ConnectionState.LAGGING; }
    public long latencyMs() { return client.latencyMs(); }
    public List<MultiMatch.AttackEvent> recentAttacks() { return state.attacks(); }
    public void handle(GameCommand command) { if (!finished()) client.send(new Play(command)); }
    public void advance(int ms) { }
    public void setOnChange(Runnable callback) { changed = callback; }
}
