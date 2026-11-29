package com.team10.tetris.multi;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.multi.MultiProtocol.BackToLobby;
import com.team10.tetris.multi.MultiProtocol.MatchStart;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.multi.MultiProtocol.Roster;
import com.team10.tetris.multi.MultiProtocol.SelectConfig;
import com.team10.tetris.multi.MultiProtocol.SetReady;
import com.team10.tetris.multi.MultiProtocol.StartRequest;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.NetMessage;

/**
 * 다인 대기실(참가자 한 명의 입장). 서버가 보낸 목록·설정을 보여 주고 준비·설정·시작을 서버에 요청한다.
 * 방장이면 자기 PC의 {@link MultiServer}를 갖고 있다가 나갈 때 닫는다. JavaFX에 의존하지 않는다.
 */
public final class MultiLobbyFlow {

    private final RoomChatSession channel;
    private final int myId;
    private final MultiServer server;
    private final MultiGameLauncher launcher;
    private List<PlayerInfo> players = List.of();
    private VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
    private boolean inGame;
    private boolean left;
    private Runnable onChange = () -> { };
    private Runnable onReturnToLobby = () -> { };
    private Consumer<String> onLeave = notice -> { };

    /**
     * @param server 방장이면 내가 연 서버, 손님이면 null
     */
    public MultiLobbyFlow(ConnectionChannel channel, int myId, MultiServer server, MultiGameLauncher launcher) {
        this.channel = new RoomChatSession(Objects.requireNonNull(channel));
        this.channel.enterRoom("p2p", myId);
        this.myId = myId;
        this.server = server;
        this.launcher = Objects.requireNonNull(launcher);
    }

    /** 대기실 핸들러를 설치한다. 입장 처리 핸들러 안에서 호출하면 바로 뒤 목록도 놓치지 않는다. */
    public void start() {
        install();
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    /** 게임이 끝나 대기실 화면을 다시 보여 줘야 할 때. */
    public void setOnReturnToLobby(Runnable onReturnToLobby) {
        this.onReturnToLobby = onReturnToLobby == null ? () -> { } : onReturnToLobby;
    }

    /** 방을 떠날 때. 끊김 등 알릴 말이 있으면 문구를, 직접 나갔으면 빈 문자열을 넘긴다. */
    public void setOnLeave(Consumer<String> onLeave) {
        this.onLeave = onLeave == null ? notice -> { } : onLeave;
    }

    // ---- 조회 ----

    public List<PlayerInfo> players() {
        return players;
    }

    public VersusConfig config() {
        return config;
    }

    public int myId() {
        return myId;
    }
    public RoomChatSession chat() { return channel; }

    public Optional<PlayerInfo> me() {
        return players.stream().filter(player -> player.id() == myId).findFirst();
    }

    public boolean isHost() {
        return server != null || me().map(PlayerInfo::host).orElse(false);
    }

    /** 방장이 연 서버의 방 코드. 손님이면 null. */
    public String roomCode() {
        return server == null ? null : server.roomCode();
    }

    /** 방장이 연 서버의 포트. 서버를 모르면 기본 포트. */
    public int hostingPort() {
        return server == null ? MultiProtocol.DEFAULT_PORT : server.port();
    }

    public boolean myReady() {
        return me().map(PlayerInfo::ready).orElse(false);
    }

    /** 방장이 지금 시작할 수 있는지(서버와 같은 기준). */
    public boolean canStart() {
        return isHost() && !inGame && MultiRoom.canStart(players);
    }

    public long latencyMs() {
        return channel.latencyMs();
    }

    public boolean lagging() {
        return channel.state() == ConnectionState.LAGGING;
    }

    // ---- 동작 ----

    public void toggleReady() {
        if (!isHost() && !inGame) channel.send(new SetReady(!myReady()));
    }

    public void selectRule(VersusRule rule) {
        if (isHost()) channel.send(new SelectConfig(VersusConfig.of(rule, config.difficulty())));
    }

    public void selectDifficulty(Difficulty difficulty) {
        if (isHost()) channel.send(new SelectConfig(VersusConfig.of(config.rule(), difficulty)));
    }

    public void requestStart() {
        if (canStart()) channel.send(new StartRequest());
    }

    /** 방을 떠난다. 방장이면 서버를 닫아 모두의 연결이 끊긴다. */
    public void leave() {
        leave("");
    }

    // ---- 내부 ----

    private void install() {
        channel.setOnMessage(this::onMessage);
        channel.setOnStateChanged(state -> {
            if (state == ConnectionState.DISCONNECTED) {
                leave(server == null ? "방장이 방을 닫았거나 연결이 끊겼습니다." : "서버 연결이 끊겼습니다.");
            } else {
                onChange.run();
            }
        });
        if (channel.state() == ConnectionState.DISCONNECTED) leave("방과의 연결이 끊겼습니다.");
    }

    private void onMessage(NetMessage message) {
        if (message instanceof Roster roster) {
            players = roster.players();
            config = roster.config();
            inGame = roster.inGame();
            onChange.run();
        } else if (message instanceof MatchStart start) {
            inGame = true;
            launcher.start(channel, myId, start, new MultiGameLauncher.Exit() {
                @Override
                public void returnToLobby() {
                    backToLobby();
                }

                @Override
                public void leave() {
                    MultiLobbyFlow.this.leave(channel.state() == ConnectionState.DISCONNECTED
                            ? "방과의 연결이 끊겼습니다." : "");
                }
            });
        }
    }

    private void backToLobby() {
        if (left) return;
        inGame = false;
        // 게임 중에 온 목록은 게임 화면이 받았으므로, 서버의 새 목록이 오기 전까지 내 자리만 먼저 맞춘다.
        players = players.stream().map(player -> player.id() == myId
                ? new PlayerInfo(player.id(), player.name(), player.host(), false, true)
                : new PlayerInfo(player.id(), player.name(), player.host(), false, false)).toList();
        install();
        if (left) return;
        channel.send(new BackToLobby());
        onReturnToLobby.run();
        onChange.run();
    }

    private void leave(String notice) {
        if (left) return;
        left = true;
        channel.setOnMessage(message -> { });
        channel.setOnStateChanged(state -> { });
        channel.close();
        if (server != null) server.close();
        onLeave.accept(notice);
    }
}
