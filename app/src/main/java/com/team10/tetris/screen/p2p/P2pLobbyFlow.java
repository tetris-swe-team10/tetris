package com.team10.tetris.screen.p2p;

import java.util.Objects;
import java.util.function.BiConsumer;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.LobbyState;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.net.P2pGameLauncher;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.ReadyChanged;
import com.team10.tetris.net.StartGame;

/**
 * P2P 대기실 상태 흐름. (역할 B) 화면({@link P2pLobbyScreen})과 분리해 JavaFX 없이 테스트한다.
 *
 * <p>규칙
 * <ul>
 *   <li>서버가 대기실 상태(대전 방식·양쪽 준비·클라이언트 복귀 여부)의 기준이다. 바뀔 때마다 {@link LobbyState}를 보낸다.</li>
 *   <li>모드·난이도는 서버만 바꾼다(P-4). 바꾸면 양쪽 준비를 푼다. 난이도는 두 사람 동일(D-009).</li>
 *   <li>클라이언트의 준비는 {@link ReadyChanged}로 요청하고, 화면에는 서버가 보낸 상태를 그대로 보여 준다.</li>
 *   <li>둘 다 대기실에 있고 둘 다 준비되면 서버가 {@link StartGame}을 보내고 바로 시작한다. 클라이언트는 받는 순간 시작한다.</li>
 *   <li>게임 시작은 메시지 처리 중에 {@link P2pGameLauncher#start}를 동기 호출한다(첫 보드 상태 유실 방지 계약).</li>
 *   <li>게임이 끝나면 각자 {@code returnToLobby}로 돌아온다(D-012). 상대가 아직 게임 화면에 있으면 준비할 수 없고,
 *       상대가 돌아오면 자동으로 다시 맞춰진다. 누가 먼저 돌아와도 같은 상태가 된다.</li>
 * </ul>
 * 모든 메서드와 채널 콜백은 한 스레드(FX 스레드)에서 호출한다고 가정한다.
 */
public final class P2pLobbyFlow {

    static final String CONNECTION_LOST = P2pConnectFlow.CONNECTION_LOST;
    static final String LEFT_BY_ME = "대기실에서 나와 연결을 끊었습니다.";

    private final ConnectionChannel channel;
    private final P2pRole role;
    private final P2pGameLauncher launcher;
    private VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
    private boolean serverReady;
    private boolean clientReady;
    /** 상대가 대기실에 있는지. 서버: 클라이언트 복귀 여부(기준값), 클라이언트: 서버 상태를 받았는지. */
    private boolean peerInLobby;
    private boolean inGame;
    private boolean closed;
    private Runnable onChange = () -> { };
    private Runnable onReturnToLobby = () -> { };
    private BiConsumer<String, Boolean> onLeave = (message, error) -> { };

    public P2pLobbyFlow(ConnectionChannel channel, P2pRole role, P2pGameLauncher launcher) {
        this.channel = Objects.requireNonNull(channel);
        this.role = Objects.requireNonNull(role);
        this.launcher = Objects.requireNonNull(launcher);
        // 처음 연결된 직후에는 클라이언트도 바로 대기실로 들어온다.
        this.peerInLobby = role == P2pRole.SERVER;
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    /** 게임이 끝나 대기실로 돌아왔을 때. 화면을 대기실로 다시 바꾼다. */
    public void setOnReturnToLobby(Runnable onReturnToLobby) {
        this.onReturnToLobby = onReturnToLobby == null ? () -> { } : onReturnToLobby;
    }

    /** 대기실을 떠날 때(끊김·나가기). 안내 문구와 오류 여부를 받아 P2P 첫 화면으로 간다. */
    public void setOnLeave(BiConsumer<String, Boolean> onLeave) {
        this.onLeave = onLeave == null ? (message, error) -> { } : onLeave;
    }

    /** 대기실 핸들러를 설치하고 시작한다. 서버는 현재 상태를 보낸다. */
    public void start() {
        installLobbyHandlers();
        if (role == P2pRole.SERVER) broadcast();
        if (channel.state() == ConnectionState.DISCONNECTED) onState(ConnectionState.DISCONNECTED);
    }

    /** 서버만: 대전 모드 변경. 바뀌면 양쪽 준비를 푼다. */
    public void selectRule(VersusRule rule) {
        if (!canChangeSettings() || rule == config.rule()) return;
        config = VersusConfig.of(rule, config.difficulty());
        resetReadyAndBroadcast();
    }

    /** 서버만: 난이도 변경(두 사람 동일). 바뀌면 양쪽 준비를 푼다. */
    public void selectDifficulty(Difficulty difficulty) {
        if (!canChangeSettings() || difficulty == config.difficulty()) return;
        config = VersusConfig.of(config.rule(), difficulty);
        resetReadyAndBroadcast();
    }

    /** 내 준비/준비 취소. 상대가 아직 대기실에 없으면 무시한다. */
    public void toggleReady() {
        if (!canToggleReady()) return;
        if (role == P2pRole.SERVER) {
            serverReady = !serverReady;
            broadcast();
            startIfBothReady();
        } else {
            channel.send(new ReadyChanged(!clientReady));
        }
    }

    /** 대기실을 나가며 연결을 끊는다. */
    public void leave() {
        if (closed) return;
        closed = true;
        channel.close();
        onLeave.accept(LEFT_BY_ME, false);
    }

    public P2pRole role() {
        return role;
    }

    public VersusConfig config() {
        return config;
    }

    public boolean myReady() {
        return role == P2pRole.SERVER ? serverReady : clientReady;
    }

    public boolean peerReady() {
        return role == P2pRole.SERVER ? clientReady : serverReady;
    }

    /** 상대가 대기실에 있는지. false면 상대가 아직 게임 화면에 있다. */
    public boolean peerInLobby() {
        return peerInLobby;
    }

    /** 게임 화면이 떠 있는지. */
    public boolean inGame() {
        return inGame;
    }

    public boolean canChangeSettings() {
        return role == P2pRole.SERVER && !inGame && !closed;
    }

    public boolean canToggleReady() {
        return !inGame && !closed && peerInLobby;
    }

    private void installLobbyHandlers() {
        channel.setOnStateChanged(this::onState);
        channel.setOnMessage(this::onMessage);
    }

    private void onMessage(NetMessage message) {
        if (closed || inGame) return;
        if (role == P2pRole.SERVER && message instanceof ReadyChanged ready) {
            peerInLobby = true;
            clientReady = ready.ready();
            broadcast();
            startIfBothReady();
        } else if (role == P2pRole.CLIENT && message instanceof LobbyState state) {
            peerInLobby = true;
            config = state.config();
            serverReady = state.serverReady();
            clientReady = state.clientReady();
            onChange.run();
            // 서버가 게임 화면에 있는 동안 보낸 복귀 알림이 버려졌으면 다시 알린다.
            if (!state.clientInLobby()) channel.send(new ReadyChanged(false));
        } else if (role == P2pRole.CLIENT && message instanceof StartGame start) {
            config = start.config();
            launchGame();
        }
    }

    /** 상대와의 연결이 느린지 (왕복 200ms 초과, D-013). */
    public boolean lagging() {
        return channel.state() == ConnectionState.LAGGING;
    }

    /** 연결된 상대의 IP 주소. 모르면 빈 문자열. 엉뚱한 PC가 먼저 접속했는지 알아보게 대기실에 보여 준다. */
    public String peerAddress() {
        return channel.remoteAddress();
    }

    /** 마지막으로 잰 왕복 지연(ms). 측정 전이면 -1. */
    public long latencyMs() {
        return channel.latencyMs();
    }

    private void onState(ConnectionState state) {
        if (closed) return;
        if (state != ConnectionState.DISCONNECTED) {
            if (!inGame) onChange.run();
            return;
        }
        closed = true;
        channel.close();
        onLeave.accept(CONNECTION_LOST, true);
    }

    private void startIfBothReady() {
        if (role == P2pRole.SERVER && peerInLobby && serverReady && clientReady && !inGame) {
            channel.send(new StartGame(config));
            launchGame();
        }
    }

    /** 메시지 처리 중(또는 서버의 준비 처리 중)에 동기적으로 게임 화면을 시작한다. */
    private void launchGame() {
        inGame = true;
        peerInLobby = false;
        serverReady = false;
        clientReady = false;
        launcher.start(channel, role, config, new P2pGameLauncher.Exit() {
            @Override
            public void returnToLobby() {
                backToLobby();
            }

            @Override
            public void returnToP2pStart() {
                if (closed) return;
                closed = true;
                channel.close();
                onLeave.accept(CONNECTION_LOST, true);
            }
        });
    }

    private void backToLobby() {
        if (closed || !inGame) return;
        inGame = false;
        serverReady = false;
        clientReady = false;
        installLobbyHandlers();
        if (role == P2pRole.SERVER) {
            broadcast();
        } else {
            channel.send(new ReadyChanged(false));
        }
        onReturnToLobby.run();
        onChange.run();
        if (channel.state() == ConnectionState.DISCONNECTED) onState(ConnectionState.DISCONNECTED);
    }

    private void resetReadyAndBroadcast() {
        serverReady = false;
        clientReady = false;
        broadcast();
    }

    private void broadcast() {
        channel.send(new LobbyState(config, serverReady, clientReady, peerInLobby));
        onChange.run();
    }
}
