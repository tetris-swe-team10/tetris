package com.team10.tetris.p2p;

import java.util.Objects;
import java.util.Optional;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameController;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusResult;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.AttackMessage;
import com.team10.tetris.net.BoardStateMessage;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.MatchResultMessage;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.TopOutMessage;
import com.team10.tetris.net.ForfeitMessage;
import com.team10.tetris.net.FinalScoreMessage;

/**
 * P2P 대전 한 판. JavaFX에 의존하지 않는다. 화면은 키 입력을 {@link #handle}, 경과 시간을 {@link #advance}로 넘긴다.
 *
 * <ul>
 *   <li>각 PC는 자기 엔진만 진행하고, {@link #BOARD_SEND_INTERVAL_MS}마다 보드 상태를 보낸다. 상대 보드는 받은 최신 상태를 그린다.</li>
 *   <li>2줄 이상 지워 생긴 공격 줄은 {@link AttackMessage}로 보내고, 받으면 엔진의 {@code receiveAttack}으로 넘긴다.
 *       공격 규칙(생성·10줄 제한·삽입 시점)은 같은 PC 대전과 같은 엔진 규칙을 쓴다.</li>
 *   <li>승패는 서버가 판정한다. 클라이언트는 막히면 {@link TopOutMessage}를 보내고 결과를 기다린다.
 *       서버는 한쪽이 막히면 {@link #TOP_OUT_GRACE_MS} 동안 기다렸다가 판정한다(그 안에 양쪽 다 막히면 무승부).
 *       시간제한은 서버 시간이 끝나면 점수를 비교한다(같으면 무승부). 결과는 {@link MatchResultMessage}로 알린다.</li>
 *   <li>P2P 대전 중에는 일시정지가 없다. 화면이 ESC 창을 띄워도 두 엔진은 계속 진행한다. 연결이 끊기면 결과는 "연결 끊김"이다.</li>
 *   <li>{@link #forfeit}로 기권하면 상대 승리로 바로 끝난다. 서버가 기권하면 결과를 보내고,
 *       클라이언트가 기권하면 {@link ForfeitMessage}를 보낸다(기권한 쪽은 결과를 기다리지 않고 바로 결과 화면을 본다).</li>
 * </ul>
 * 결과에서 승자 {@code PLAYER1}은 서버, {@code PLAYER2}는 클라이언트다.
 * 모든 메서드와 채널 콜백은 한 스레드(FX 스레드)에서 호출한다고 가정한다.
 */
public final class P2pMatch {

    /** 보드 상태 전송 주기(초당 20회). LAN 지연 200ms 기준보다 충분히 짧다. */
    public static final int BOARD_SEND_INTERVAL_MS = 50;

    /**
     * 한쪽이 막힌 뒤 서버가 판정하기까지 기다리는 시간. 이 안에 다른 쪽도 막히면 무승부다.
     * 네트워크 지연 기준(200ms) 때문에 거의 동시에 막힌 경우를 공정하게 무승부로 처리하려는 것이다.
     */
    public static final int TOP_OUT_GRACE_MS = 200;

    /** 내 입장에서 본 결과. */
    public enum Outcome { WIN, LOSE, DRAW, DISCONNECTED }

    private final ConnectionChannel channel;
    private final P2pRole role;
    private final VersusConfig config;
    private final GameEngine engine;
    private final GameController controller;
    private GameSnapshot opponent;
    private int sentAttackSeq, sentAttackLines, receivedAttackSeq, receivedAttackLines;
    private long opponentSequence = -1;
    private long sentSequence;
    private int sinceSentMs;
    private long remainingMs;
    private boolean reportedTopOut;
    private boolean peerToppedOut;
    /** 서버만: 막힘 판정까지 남은 시간(ms). 대기 중이 아니면 -1. */
    private long topOutDecisionInMs = -1;
    private boolean disconnected;
    private boolean timeExpired;
    private Integer peerFinalScore;
    private long finalScoreWaitMs;
    private VersusResult result;
    private Runnable onChange = () -> { };

    public P2pMatch(ConnectionChannel channel, P2pRole role, VersusConfig config) {
        this(channel, role, config, engineFor(config));
    }

    public P2pMatch(ConnectionChannel channel, P2pRole role, VersusConfig config, GameEngine engine) {
        this.channel = Objects.requireNonNull(channel);
        this.role = Objects.requireNonNull(role);
        this.config = Objects.requireNonNull(config);
        this.engine = Objects.requireNonNull(engine);
        this.controller = new GameController(engine);
        this.remainingMs = config.rule() == VersusRule.TIME_LIMIT ? config.timeLimitSeconds() * 1000L : -1;
        engine.setAttackListener(this::sendAttack);
    }

    /** 대전 규칙에 맞는 엔진: 아이템 대전이면 아이템 모드, 난이도는 두 사람 동일. */
    public static GameEngine engineFor(VersusConfig config) {
        return new GameEngine(new GameConfig(
                config.rule() == VersusRule.ITEM ? GameMode.ITEM : GameMode.NORMAL, config.difficulty()));
    }

    /**
     * 게임 메시지·상태 핸들러를 설치하고 첫 보드 상태를 보낸다.
     * {@code P2pGameLauncher.start} 안에서 호출해야 시작 직후 상대가 보낸 첫 보드 상태를 놓치지 않는다.
     */
    public void install() {
        channel.setOnMessage(this::onMessage);
        channel.setOnStateChanged(this::onState);
        sendBoard();
        if (channel.state() == ConnectionState.DISCONNECTED) onState(ConnectionState.DISCONNECTED);
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    /** 내 조작. 결과가 나왔으면 무시한다. */
    public void handle(GameCommand command) {
        if (result != null || engine.isGameOver() || timeExpired) return;
        controller.handle(command);
        afterLocalChange();
    }

    public void configureDemo(boolean enabled) { engine.configureDemoItems(enabled, engine.getItemLineInterval()); }

    public boolean requestDemo(int number) {
        if (!engine.isDemoEnabled() || result != null || timeExpired || engine.isGameOver()) return false;
        if (number == 6 || number == 7) {
            if (!engine.requestDemoClear(number == 6 ? 1 : 4)) return false;
            afterLocalChange();
            return true;
        }
        if (number != 8 || role != P2pRole.SERVER || config.rule() != VersusRule.TIME_LIMIT || remainingMs <= 10_000) return false;
        remainingMs = 10_000;
        channel.send(new com.team10.tetris.net.DemoTimeSkip());
        return true;
    }

    /**
     * 기권한다. 상대 승리({@link VersusResult.Reason#FORFEIT})로 바로 끝난다. 이미 결과가 나왔으면 무시한다.
     *
     * @return 이번 호출로 기권 처리됐으면 true
     */
    public boolean forfeit() {
        if (result != null) return false;
        if (role == P2pRole.SERVER) {
            finish(new VersusResult(PlayerSide.PLAYER2, VersusResult.Reason.FORFEIT));
        } else {
            channel.send(new ForfeitMessage());
            result = new VersusResult(PlayerSide.PLAYER1, VersusResult.Reason.FORFEIT);
            onChange.run();
        }
        return true;
    }

    /** 경과 시간만큼 내 엔진·남은 시간을 진행하고, 주기에 맞춰 보드 상태를 보낸다. */
    public void advance(int elapsedMs) {
        if (elapsedMs < 0) throw new IllegalArgumentException("Negative elapsed time");
        if (result != null) return;
        if (timeExpired) {
            finalScoreWaitMs += elapsedMs;
            if (finalScoreWaitMs >= 5000) channel.close();
            return;
        }
        controller.advance(remainingMs >= 0 ? (int) Math.min(elapsedMs, remainingMs) : elapsedMs);
        if (remainingMs > 0) remainingMs = Math.max(0, remainingMs - elapsedMs);
        sinceSentMs += elapsedMs;
        if (sinceSentMs >= BOARD_SEND_INTERVAL_MS) sendBoard();
        afterLocalChange();
        if (result == null && remainingMs == 0 && topOutDecisionInMs < 0 && !engine.isGameOver()) {
            timeExpired = true;
            // 마감 전에 완성한 행은 낙하를 더 진행하지 않고 삭제·보너스만 정산한다.
            engine.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
            sendBoard();
            if (role == P2pRole.CLIENT) channel.send(new FinalScoreMessage(engine.getScore()));
            else if (peerFinalScore != null) decideTimeUp();
        }
        if (result != null || role != P2pRole.SERVER) return;
        if (topOutDecisionInMs >= 0) {
            topOutDecisionInMs = Math.max(0, topOutDecisionInMs - elapsedMs);
            if (topOutDecisionInMs == 0) decideTopOut();
        }
    }

    public P2pRole role() {
        return role;
    }

    public VersusConfig config() {
        return config;
    }

    public GameSnapshot mySnapshot() {
        return engine.snapshot();
    }

    /** 시연용 T-스핀·백투백·콤보 알림(내 보드). 상대 것은 전송하지 않으므로 알 수 없다. */
    public String myClearBanner() { return engine.getClearBanner(); }
    public int myClearBannerSeq() { return engine.getClearBannerSeq(); }
    /** 시연용 연출(착지 흔들림·줄 삭제 빛)이 변화를 알아보는 데 쓰는 내 엔진 값. */
    public int myLandingCount() { return engine.getLandingCount(); }
    public int myTotalClearedLines() { return engine.getTotalClearedLines(); }

    /** 상대의 최신 보드. 아직 받지 못했으면 empty. */
    public Optional<GameSnapshot> opponentSnapshot() {
        return Optional.ofNullable(opponent);
    }

    /** 시간제한 대전의 남은 시간(ms). 다른 모드는 -1. */
    public long remainingTimeMs() {
        return remainingMs;
    }

    /** 결과. 진행 중이면 empty. */
    public Optional<VersusResult> result() {
        return Optional.ofNullable(result);
    }

    /** 내 입장의 결과. 진행 중이면 empty. */
    public Optional<Outcome> outcome() {
        if (result == null) return Optional.empty();
        if (result.reason() == VersusResult.Reason.DISCONNECTED) return Optional.of(Outcome.DISCONNECTED);
        if (result.isDraw()) return Optional.of(Outcome.DRAW);
        return Optional.of(result.winner() == mySide() ? Outcome.WIN : Outcome.LOSE);
    }

    /** 결과 판정을 기다리는 중인지 (내가 막혔거나, 서버가 막힘 유예 시간 중). */
    public boolean waitingForResult() {
        return result == null && (engine.isGameOver() || topOutDecisionInMs >= 0 || timeExpired);
    }

    /** 연결이 끊겼는지. 끊겼으면 대기실이 아니라 P2P 첫 화면으로 가야 한다. */
    public boolean disconnected() {
        return disconnected;
    }

    /** 연결이 느린지 (D-013). */
    public boolean lagging() {
        return channel.state() == ConnectionState.LAGGING;
    }

    /** 마지막 왕복 지연(ms), 측정 전이면 -1. */
    public long latencyMs() {
        return channel.latencyMs();
    }

    /** 엔진이 만든 공격 줄을 상대에게 보낸다. */
    void sendAttack(AttackLines lines) {
        if (result != null || timeExpired) return;
        channel.send(new AttackMessage(lines));
        if (lines.isEmpty()) return;
        sentAttackSeq++;
        sentAttackLines = lines.size();
    }

    /** 내가 공격을 보낸 횟수와 마지막 줄 수. 화면이 횟수가 바뀔 때마다 연출을 한 번 보여 준다. */
    public int sentAttackSeq() { return sentAttackSeq; }
    public int sentAttackLines() { return sentAttackLines; }

    /** 상대 공격을 받아 엔진에 넣은 횟수와 마지막 줄 수. */
    public int receivedAttackSeq() { return receivedAttackSeq; }
    public int receivedAttackLines() { return receivedAttackLines; }

    private PlayerSide mySide() {
        return role == P2pRole.SERVER ? PlayerSide.PLAYER1 : PlayerSide.PLAYER2;
    }

    private void sendBoard() {
        sinceSentMs = 0;
        channel.send(new BoardStateMessage(sentSequence++, engine.snapshot()));
    }

    private void afterLocalChange() {
        if (!engine.isGameOver() || reportedTopOut) return;
        reportedTopOut = true;
        sendBoard();
        if (role == P2pRole.SERVER) {
            onTopOut();
        } else {
            channel.send(new TopOutMessage(engine.getScore()));
            onChange.run();
        }
    }

    /** 서버만: 어느 쪽이든 막히면 유예 시간을 시작하고, 유예 중 양쪽 다 막히면 바로 무승부. */
    private void onTopOut() {
        if (result != null) return;
        if (timeExpired) {
            decideTopOut();
            return;
        }
        if (engine.isGameOver() && peerToppedOut) {
            decideTopOut();
        } else if (topOutDecisionInMs < 0) {
            topOutDecisionInMs = TOP_OUT_GRACE_MS;
            onChange.run();
        }
    }

    private void decideTopOut() {
        boolean serverOut = engine.isGameOver();
        PlayerSide winner = serverOut && peerToppedOut ? null : serverOut ? PlayerSide.PLAYER2 : PlayerSide.PLAYER1;
        finish(new VersusResult(winner, VersusResult.Reason.TOPPED_OUT));
    }

    private void decideTimeUp() {
        int mine = engine.getScore();
        int theirs = peerFinalScore;
        int comparison = Integer.compare(mine, theirs);
        finish(new VersusResult(comparison == 0 ? null : comparison > 0 ? PlayerSide.PLAYER1 : PlayerSide.PLAYER2,
                VersusResult.Reason.TIME_UP));
    }

    private void onMessage(NetMessage message) {
        if (message instanceof com.team10.tetris.net.DemoTimeSkip) {
            if (role == P2pRole.CLIENT && engine.isDemoEnabled() && result == null && !timeExpired && config.rule() == VersusRule.TIME_LIMIT)
                remainingMs = Math.min(remainingMs, 10_000);
        } else if (message instanceof BoardStateMessage board) {
            if (board.sequence() > opponentSequence) {
                opponentSequence = board.sequence();
                opponent = board.snapshot();
            }
        } else if (message instanceof FinalScoreMessage finalScore) {
            if (role == P2pRole.SERVER && config.rule() == VersusRule.TIME_LIMIT && peerFinalScore == null) {
                // 최종 보드를 먼저 보내는 전송 순서에 맞춰, 수신한 보드가 있으면 그 점수를 우선한다.
                peerFinalScore = opponent != null ? opponent.score() : finalScore.score();
                if (result == null && timeExpired && topOutDecisionInMs < 0) decideTimeUp();
            }
        } else if (message instanceof AttackMessage attack) {
            if (result == null && !engine.isGameOver() && !timeExpired) {
                int pendingBefore = engine.getPendingAttack().size();
                engine.receiveAttack(attack.lines());
                // 대기 줄은 10줄이 상한이라 일부만 들어갈 수 있다. 연출의 「+N」은 실제로 들어간 줄 수를 보여 주고, 하나도 못 들어가면 연출하지 않는다.
                int added = engine.getPendingAttack().size() - pendingBefore;
                if (added > 0) {
                    receivedAttackSeq++;
                    receivedAttackLines = added;
                }
            }
            afterLocalChange();
        } else if (message instanceof TopOutMessage) {
            if (role != P2pRole.SERVER) return;
            peerToppedOut = true;
            onTopOut();
        } else if (message instanceof ForfeitMessage) {
            // 클라이언트는 이미 대기실로 갔으므로 결과를 다시 보내지 않는다.
            if (role == P2pRole.SERVER && result == null) {
                result = new VersusResult(PlayerSide.PLAYER1, VersusResult.Reason.FORFEIT);
                onChange.run();
            }
        } else if (message instanceof MatchResultMessage end) {
            if (role == P2pRole.CLIENT && result == null) {
                result = end.result();
                onChange.run();
            }
        }
    }

    private void onState(ConnectionState state) {
        if (state == ConnectionState.DISCONNECTED) {
            disconnected = true;
            if (result == null) result = new VersusResult(null, VersusResult.Reason.DISCONNECTED);
        }
        onChange.run();
    }

    /** 서버만: 결과를 확정하고 클라이언트에 알린다. */
    private void finish(VersusResult decided) {
        result = decided;
        channel.send(new MatchResultMessage(decided));
        onChange.run();
    }
}
