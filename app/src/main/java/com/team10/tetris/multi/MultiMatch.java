package com.team10.tetris.multi;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameController;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.multi.MultiProtocol.AttackRouted;
import com.team10.tetris.multi.MultiProtocol.IncomingAttack;
import com.team10.tetris.multi.MultiProtocol.MatchEnd;
import com.team10.tetris.multi.MultiProtocol.MatchStart;
import com.team10.tetris.multi.MultiProtocol.PlayerBoard;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.multi.MultiProtocol.PlayerOut;
import com.team10.tetris.multi.MultiProtocol.SendAttack;
import com.team10.tetris.multi.MultiProtocol.Standing;
import com.team10.tetris.multi.MultiProtocol.ToppedOut;
import com.team10.tetris.net.BoardStateMessage;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.p2p.P2pMatch;

/**
 * 다인 대전 한 판(참가자 한 명의 입장). JavaFX에 의존하지 않는다. 화면은 키 입력을 {@link #handle}, 경과 시간을 {@link #advance}로 넘긴다.
 *
 * <ul>
 *   <li>1:1 P2P와 같이 내 엔진만 진행하고 {@link P2pMatch#BOARD_SEND_INTERVAL_MS}마다 보드 상태를 서버에 보낸다.
 *       다른 참가자 보드는 서버가 전달한 최신 상태를 그린다.</li>
 *   <li>공격 줄은 대상 없이({@link MultiProtocol#AUTO_TARGET}) 서버에 보내고, 서버가 고른 사람에게 간다.</li>
 *   <li>막히면 서버에 알리고 결과를 기다리며, 그동안 다른 사람의 보드를 계속 본다. 순위는 서버가 정한다.</li>
 * </ul>
 * 모든 메서드와 채널 콜백은 한 스레드(FX 스레드)에서 호출한다고 가정한다.
 */
public final class MultiMatch {

    /** 화면에 공격 표시를 남겨 두는 시간. */
    public static final int ATTACK_SHOWN_MS = 1_500;

    /** 최근 공격 한 건: 누가 누구에게 몇 줄, 받은 뒤 지난 시간. */
    public record AttackEvent(long sequence, int fromId, int toId, int lineCount, int ageMs) {
    }

    private final ConnectionChannel channel;
    private final int myId;
    private long attackSequence;
    private final VersusConfig config;
    private final List<PlayerInfo> players;
    private final GameEngine engine;
    private final GameController controller;
    private final Map<Integer, GameSnapshot> boards = new HashMap<>();
    private final Map<Integer, Long> sequences = new HashMap<>();
    private final Map<Integer, Integer> places = new HashMap<>();
    private final Map<Integer, Boolean> leftGame = new HashMap<>();
    private final Deque<AttackEvent> attacks = new ArrayDeque<>();
    private long sentSequence;
    private int sinceSentMs;
    private long remainingMs;
    private boolean reportedTopOut;
    private boolean disconnected;
    private boolean timeExpired;
    private long answeredRound = -1;
    private List<Standing> standings;
    private Runnable onChange = () -> { };

    public MultiMatch(ConnectionChannel channel, int myId, MatchStart start) {
        this(channel, myId, start, P2pMatch.engineFor(start.config()));
    }

    public MultiMatch(ConnectionChannel channel, int myId, MatchStart start, GameEngine engine) {
        this.channel = Objects.requireNonNull(channel);
        this.myId = myId;
        this.config = start.config();
        this.players = start.players();
        this.engine = Objects.requireNonNull(engine);
        this.controller = new GameController(engine);
        this.remainingMs = config.rule() == VersusRule.TIME_LIMIT ? config.timeLimitSeconds() * 1000L : -1;
        engine.setAttackListener(this::sendAttack);
    }

    /** 게임 메시지·상태 핸들러를 설치하고 첫 보드 상태를 보낸다. 시작 메시지를 처리하는 핸들러 안에서 호출한다. */
    public void install() {
        channel.setOnMessage(this::onMessage);
        channel.setOnStateChanged(this::onState);
        sendBoard();
        if (channel.state() == ConnectionState.DISCONNECTED) onState(ConnectionState.DISCONNECTED);
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    /** 내 조작. 막혔거나 끝났으면 무시한다. */
    public void handle(GameCommand command) {
        if (finished() || iAmOut() || timeExpired) return;
        controller.handle(command);
        afterLocalChange();
    }

    public void configureDemo(boolean enabled) { engine.configureDemoItems(enabled, engine.getItemLineInterval()); }

    public boolean requestDemo(int number) {
        if (!engine.isDemoEnabled() || finished() || iAmOut() || timeExpired) return false;
        if (number == 6 || number == 7) return engine.requestDemoClear(number == 6 ? 1 : 4);
        boolean host = players.stream().anyMatch(player -> player.id() == myId && player.host());
        if (number != 8 || !host || config.rule() != VersusRule.TIME_LIMIT || remainingMs <= 10_000) return false;
        channel.send(new com.team10.tetris.net.DemoTimeSkip());
        return true;
    }

    /** 경과 시간만큼 내 엔진·남은 시간·공격 표시를 진행하고, 주기에 맞춰 보드 상태를 보낸다. */
    public void advance(int elapsedMs) {
        if (elapsedMs < 0) throw new IllegalArgumentException("Negative elapsed time");
        ageAttacks(elapsedMs);
        if (finished()) return;
        if (!iAmOut() && !timeExpired)
            controller.advance(remainingMs >= 0 ? (int) Math.min(elapsedMs, remainingMs) : elapsedMs);
        if (remainingMs > 0) remainingMs = Math.max(0, remainingMs - elapsedMs);
        sinceSentMs += elapsedMs;
        if (sinceSentMs >= P2pMatch.BOARD_SEND_INTERVAL_MS && !iAmOut()) sendBoard();
        afterLocalChange();
        if (remainingMs == 0) settleFinalScore();
    }

    // ---- 조회 ----

    public int myId() {
        return myId;
    }

    public VersusConfig config() {
        return config;
    }

    /** 시작할 때의 참가자(입장 순서). */
    public List<PlayerInfo> players() {
        return players;
    }

    /** 나를 뺀 참가자(입장 순서). */
    public List<PlayerInfo> opponents() {
        return players.stream().filter(player -> player.id() != myId).toList();
    }

    public String nameOf(int id) {
        return players.stream().filter(player -> player.id() == id).map(PlayerInfo::name).findFirst().orElse("?");
    }

    /** 내 블록이 고정된 횟수(착지 효과음 판정용). 다른 참가자의 착지는 알 수 없다. */
    public int myClearBannerSeq() { return engine.getClearBannerSeq(); }

    public String myClearBanner() { return engine.getClearBanner(); }

    public int myLandingCount() {
        return engine.getLandingCount();
    }

    public GameSnapshot mySnapshot() {
        return engine.snapshot();
    }

    /** 참가자의 최신 보드. 아직 받지 못했으면 empty. */
    public Optional<GameSnapshot> board(int id) {
        return Optional.ofNullable(boards.get(id));
    }

    /** 탈락한 참가자의 순위. 아직 살아 있으면 empty. */
    public Optional<Integer> place(int id) {
        return Optional.ofNullable(places.get(id));
    }

    /** 연결이 끊겨 탈락한 참가자인지. */
    public boolean leftGame(int id) {
        return leftGame.getOrDefault(id, false);
    }

    /** 내가 막혔는지(결과 대기 중이면서 관전). */
    public boolean iAmOut() {
        return reportedTopOut || engine.isGameOver() || places.containsKey(myId);
    }

    /** 시간제한 대전의 남은 시간(ms). 다른 모드는 -1. */
    public long remainingTimeMs() {
        return remainingMs;
    }

    /** 최종 순위. 끝나기 전이면 empty. */
    public Optional<List<Standing>> standings() {
        return Optional.ofNullable(standings);
    }

    /** 결과가 나왔거나 연결이 끊겼는지. */
    public boolean finished() {
        return standings != null || disconnected;
    }

    /** 서버와의 연결이 끊겼는지. 끊겼으면 대기실이 아니라 첫 화면으로 간다. */
    public boolean disconnected() {
        return disconnected;
    }

    public boolean lagging() {
        return channel.state() == ConnectionState.LAGGING;
    }

    public long latencyMs() {
        return channel.latencyMs();
    }

    /** 최근 {@link #ATTACK_SHOWN_MS} 안의 공격(오래된 것부터). */
    public List<AttackEvent> recentAttacks() {
        return List.copyOf(attacks);
    }

    // ---- 내부 ----

    private void sendAttack(AttackLines lines) {
        if (!finished() && !iAmOut() && !timeExpired) channel.send(new SendAttack(lines, MultiProtocol.AUTO_TARGET));
    }

    private void settleFinalScore() {
        if (timeExpired) return;
        timeExpired = true;
        engine.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
        sendBoard();
    }

    private void sendBoard() {
        sinceSentMs = 0;
        channel.send(new BoardStateMessage(sentSequence++, engine.snapshot()));
    }

    public void forfeit() {
        if (!finished() && !iAmOut() && !timeExpired) reportTopOut();
    }

    private void afterLocalChange() {
        if (engine.isGameOver() && !reportedTopOut) reportTopOut();
    }

    private void reportTopOut() {
        reportedTopOut = true;
        sendBoard();
        channel.send(new ToppedOut(engine.getScore()));
        onChange.run();
    }

    private void ageAttacks(int elapsedMs) {
        int size = attacks.size();
        for (int i = 0; i < size; i++) {
            AttackEvent event = attacks.poll();
            int age = event.ageMs() + elapsedMs;
            if (age < ATTACK_SHOWN_MS) attacks.add(new AttackEvent(event.sequence(), event.fromId(), event.toId(), event.lineCount(), age));
        }
    }

    private void onMessage(NetMessage message) {
        if (message instanceof com.team10.tetris.net.DemoTimeSkip) {
            if (!finished() && !timeExpired && config.rule() == VersusRule.TIME_LIMIT)
                remainingMs = Math.min(remainingMs, 10_000);
        } else if (message instanceof PlayerBoard board) {
            long last = sequences.getOrDefault(board.playerId(), -1L);
            if (board.sequence() > last) {
                sequences.put(board.playerId(), board.sequence());
                boards.put(board.playerId(), board.snapshot());
            }
        } else if (message instanceof MultiProtocol.CollectFinalScores collect) {
            if (!finished() && config.rule() == VersusRule.TIME_LIMIT && collect.roundId() > answeredRound) {
                answeredRound = collect.roundId();
                settleFinalScore();
                channel.send(new MultiProtocol.FinalScore(collect.roundId(), engine.getScore()));
            }
        } else if (message instanceof IncomingAttack attack) {
            if (!finished() && !iAmOut() && !timeExpired) engine.receiveAttack(attack.lines());
        } else if (message instanceof AttackRouted routed) {
            attacks.add(new AttackEvent(++attackSequence, routed.fromId(), routed.toId(), routed.lineCount(), 0));
        } else if (message instanceof PlayerOut out) {
            places.put(out.playerId(), out.place());
            if (out.disconnected()) leftGame.put(out.playerId(), true);
        } else if (message instanceof MatchEnd end) {
            if (standings == null) standings = end.standings();
        }
        onChange.run();
    }

    private void onState(ConnectionState state) {
        if (state == ConnectionState.DISCONNECTED && standings == null) disconnected = true;
        onChange.run();
    }
}
