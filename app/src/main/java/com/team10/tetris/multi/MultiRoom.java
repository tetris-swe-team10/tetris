package com.team10.tetris.multi;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.multi.MultiProtocol.AttackRouted;
import com.team10.tetris.multi.MultiProtocol.BackToLobby;
import com.team10.tetris.multi.MultiProtocol.IncomingAttack;
import com.team10.tetris.multi.MultiProtocol.Join;
import com.team10.tetris.multi.MultiProtocol.MatchEnd;
import com.team10.tetris.multi.MultiProtocol.MatchStart;
import com.team10.tetris.multi.MultiProtocol.PlayerBoard;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.multi.MultiProtocol.PlayerOut;
import com.team10.tetris.multi.MultiProtocol.Rejected;
import com.team10.tetris.multi.MultiProtocol.Roster;
import com.team10.tetris.multi.MultiProtocol.SelectConfig;
import com.team10.tetris.multi.MultiProtocol.SendAttack;
import com.team10.tetris.multi.MultiProtocol.SetReady;
import com.team10.tetris.multi.MultiProtocol.Standing;
import com.team10.tetris.multi.MultiProtocol.StartRequest;
import com.team10.tetris.multi.MultiProtocol.ToppedOut;
import com.team10.tetris.multi.MultiProtocol.Welcome;
import com.team10.tetris.net.BoardStateMessage;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.NetMessage;

/**
 * 다인 대전 서버의 방 상태와 판정. 소켓을 모르고 {@link ConnectionChannel}만 다루므로 가짜 채널로 테스트한다.
 *
 * <ul>
 *   <li>입장: 최대 {@link MultiProtocol#MAX_PLAYERS}명. 게임 중이거나 가득 차면 거절한다. 방장 열쇠로 들어온 사람이 방장이다.</li>
 *   <li>대기실: 방장만 방식·난이도를 바꾼다(바꾸면 다른 사람의 준비가 풀린다). {@link MultiProtocol#MIN_PLAYERS}명 이상이 모두 대기실에 있고
 *       방장을 뺀 모두가 준비되면 방장이 시작할 수 있다.</li>
 *   <li>게임: 보드 상태는 보낸 사람 번호를 붙여 나머지 모두에게 전달한다. 공격 줄은 서버가 받을 사람을 고른다
 *       ({@link #chooseTarget}). 막힌 순서대로 탈락하고 마지막 생존자가 1위다. 시간제한은 끝날 때 살아 있는 사람을 점수로 줄 세운다.</li>
 *   <li>끊김: 게임 중 끊긴 참가자는 탈락으로 처리하고 나머지는 계속한다. 방장이 끊기면 방을 닫는다.</li>
 * </ul>
 * 모든 메서드와 채널 콜백은 한 스레드에서 호출한다고 가정한다(서버 전용 스레드).
 */
public final class MultiRoom {

    /** 서버가 시간제한을 확인하는 단위. {@link #advance}로 넘긴다. */
    public static final int TICK_MS = 100;
    /** 거절 메시지가 도착할 시간을 준 뒤 연결을 닫는다(바로 닫으면 보내기 전에 끊긴다). */
    static final int REJECT_CLOSE_DELAY_MS = 1_000;

    private final long hostKey;
    private final String roomCode;
    private long chatSequence;
    private final int minimumPlayers;
    private final boolean transferHost;
    private final Set<ConnectionChannel> waitingJoin = new LinkedHashSet<>();
    private final Map<ConnectionChannel, Integer> closingRejected = new LinkedHashMap<>();
    private final Map<ConnectionChannel, Seat> seatsByChannel = new HashMap<>();
    private final Map<Integer, Seat> seats = new LinkedHashMap<>();
    private int nextId = 1;
    private VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
    private Match match;
    private long nextRoundId;
    private boolean closed;
    private Runnable onClosed = () -> { };

    /** @param roomCode 방장이 아닌 사람이 입장할 때 맞아야 하는 코드. null이면 확인하지 않는다(테스트·옛 호출용) */
    public MultiRoom(long hostKey, String roomCode) {
        this(hostKey, roomCode, MultiProtocol.MIN_PLAYERS, false);
    }

    public MultiRoom(long hostKey) {
        this(hostKey, null);
    }

    /** 전용 서버는 2인 방과 방장 이전을 지원한다. 기존 P2P 기본값은 유지한다. */
    public MultiRoom(long hostKey, int minimumPlayers, boolean transferHost) {
        this(hostKey, null, minimumPlayers, transferHost);
    }

    private MultiRoom(long hostKey, String roomCode, int minimumPlayers, boolean transferHost) {
        if (minimumPlayers < 2 || minimumPlayers > MultiProtocol.MAX_PLAYERS) throw new IllegalArgumentException("Players: 2..4");
        this.hostKey = hostKey;
        this.roomCode = roomCode;
        this.minimumPlayers = minimumPlayers;
        this.transferHost = transferHost;
    }

    /** 방장이 끊겨 방이 닫혔을 때 호출한다. */
    public void setOnClosed(Runnable onClosed) {
        this.onClosed = onClosed == null ? () -> { } : onClosed;
    }

    /** 새 접속. 입장 요청({@link Join})을 기다린다. */
    public void attach(ConnectionChannel channel) {
        Objects.requireNonNull(channel);
        if (closed) {
            channel.close();
            return;
        }
        waitingJoin.add(channel);
        channel.setOnMessage(message -> onMessage(channel, message));
        channel.setOnStateChanged(state -> {
            if (state == ConnectionState.DISCONNECTED) onDisconnected(channel);
        });
        if (channel.state() == ConnectionState.DISCONNECTED) onDisconnected(channel);
    }

    /** 경과 시간. 시간제한 게임의 남은 시간을 줄인다. */
    public void advance(int elapsedMs) {
        if (elapsedMs < 0) throw new IllegalArgumentException("Negative elapsed time");
        closingRejected.replaceAll((channel, left) -> left - elapsedMs);
        List<ConnectionChannel> due = closingRejected.entrySet().stream()
                .filter(entry -> entry.getValue() <= 0).map(Map.Entry::getKey).toList();
        due.forEach(channel -> {
            closingRejected.remove(channel);
            channel.close();
        });
        if (match == null || match.remainingMs < 0) return;
        if (match.finalizing) {
            match.finalWaitMs += elapsedMs;
            if (match.finalWaitMs >= 5000) {
                for (int id : List.copyOf(match.awaitingFinal)) {
                    Seat seat = seats.get(id);
                    if (seat != null) seat.channel.close();
                    if (match == null) break;
                }
            }
            return;
        }
        match.remainingMs = Math.max(0, match.remainingMs - elapsedMs);
        if (match.remainingMs == 0) {
            match.finalizing = true;
            match.awaitingFinal.addAll(match.alive);
            long round = match.roundId;
            for (int id : List.copyOf(match.alive)) {
                Seat seat = seats.get(id);
                if (seat != null) seat.channel.send(new MultiProtocol.CollectFinalScores(round));
                if (match == null) break;
            }
        }
    }

    /** 방을 닫고 모든 연결을 끊는다. */
    public void close() {
        if (closed) return;
        closed = true;
        List<ConnectionChannel> channels = new ArrayList<>(waitingJoin);
        channels.addAll(seatsByChannel.keySet());
        channels.addAll(closingRejected.keySet());
        waitingJoin.clear();
        closingRejected.clear();
        seatsByChannel.clear();
        seats.clear();
        match = null;
        for (ConnectionChannel channel : channels) channel.close();
        onClosed.run();
    }

    public boolean closed() {
        return closed;
    }

    /** 현재 참가자 목록(입장 순서). */
    public List<PlayerInfo> players() {
        return seats.values().stream().map(Seat::info).toList();
    }

    public VersusConfig config() {
        return config;
    }

    public boolean inGame() {
        return match != null;
    }

    /** 방장이 지금 시작할 수 있는지: 최소 인원 이상, 모두 대기실, 방장을 뺀 모두 준비. */
    public boolean canStart() {
        return canStart(players(), minimumPlayers);
    }

    /** 대기실 목록만으로 시작 가능 여부를 판단한다(참가자 화면도 같은 기준을 쓴다). */
    public static boolean canStart(List<PlayerInfo> players) {
        return canStart(players, MultiProtocol.MIN_PLAYERS);
    }

    /** 전용 서버는 2인, 기존 P2P는 3인이라는 최소 인원만 다르고 준비 판정은 공유한다. */
    public static boolean canStart(List<PlayerInfo> players, int minimumPlayers) {
        if (minimumPlayers < 2 || minimumPlayers > MultiProtocol.MAX_PLAYERS) throw new IllegalArgumentException("Players: 2..4");
        if (players.size() < minimumPlayers) return false;
        return players.stream().allMatch(player -> player.inLobby() && (player.host() || player.ready()));
    }

    // ---- 메시지 ----

    private void onMessage(ConnectionChannel channel, NetMessage message) {
        if (closed) return;
        Seat seat = seatsByChannel.get(channel);
        if (seat == null) {
            if (message instanceof Join join && waitingJoin.contains(channel)) join(channel, join);
            return;
        }
        if (message instanceof RoomChat.Send chat) {
            try {
                var accepted = seat.chat.accept(chat, System.nanoTime());
                var event = new RoomChat.Event(++chatSequence, seat.id, seat.name, accepted.text(), accepted.emoji());
                for (Seat target : List.copyOf(seats.values())) target.channel.send(event);
            } catch (RoomChat.Rejected rejected) {
                channel.send(new RoomChat.Failure(rejected.code, rejected.getMessage()));
            }
        } else if (message instanceof SetReady ready) {
            if (match == null && seat.inLobby && !seat.host) {
                seat.ready = ready.ready();
                broadcastRoster();
            }
        } else if (message instanceof SelectConfig select) {
            if (match == null && seat.host) {
                config = select.config();
                for (Seat other : seats.values()) other.ready = false;
                broadcastRoster();
            }
        } else if (message instanceof StartRequest) {
            if (match == null && seat.host && canStart()) startMatch();
        } else if (message instanceof BoardStateMessage board) {
            onBoard(seat, board);
        } else if (message instanceof SendAttack attack) {
            onAttack(seat, attack);
        } else if (message instanceof MultiProtocol.FinalScore score) {
            if (match != null && match.finalizing && match.roundId == score.roundId()
                    && match.awaitingFinal.remove(seat.id)) {
                match.scores.put(seat.id, score.score());
                if (match.awaitingFinal.isEmpty()) finishByScore();
            }
        } else if (message instanceof ToppedOut toppedOut) {
            if (match != null && !match.finalizing && match.alive.contains(seat.id)) {
                match.scores.put(seat.id, toppedOut.score());
                eliminate(seat.id, false);
            }
        } else if (message instanceof BackToLobby) {
            if (match == null || !match.participants.containsKey(seat.id)) {
                seat.inLobby = true;
                seat.ready = false;
                broadcastRoster();
            }
        }
    }

    private void join(ConnectionChannel channel, Join join) {
        waitingJoin.remove(channel);
        if (match != null) {
            reject(channel, "게임이 진행 중입니다. 끝난 뒤 다시 접속하세요.");
            return;
        }
        if (seats.size() >= MultiProtocol.MAX_PLAYERS) {
            reject(channel, "방이 가득 찼습니다(최대 " + MultiProtocol.MAX_PLAYERS + "명).");
            return;
        }
        boolean host = join.hostKey() == hostKey && seats.values().stream().noneMatch(seat -> seat.host);
        if (!host && roomCode != null && !MessageDigest.isEqual(roomCode.getBytes(StandardCharsets.UTF_8),
                join.roomCode().strip().getBytes(StandardCharsets.UTF_8))) {
            reject(channel, "방 코드가 맞지 않습니다. 방장 화면의 방 코드를 확인하세요.");
            return;
        }
        Seat seat = new Seat(nextId++, channel, uniqueName(cleanName(join.name())), host);
        seats.put(seat.id, seat);
        seatsByChannel.put(channel, seat);
        channel.send(new Welcome(seat.id));
        broadcastRoster();
    }

    /** 거절을 알리고 잠시 뒤 닫는다. 참가자는 거절을 받으면 스스로 닫는다. */
    private void reject(ConnectionChannel channel, String reason) {
        channel.send(new Rejected(reason));
        closingRejected.put(channel, REJECT_CLOSE_DELAY_MS);
    }

    /** 앞뒤 공백을 지우고 최대 길이로 자른다. 비었으면 "플레이어". */
    static String cleanName(String name) {
        String trimmed = name == null ? "" : com.team10.tetris.profile.Nickname.clean(name);
        if (trimmed.isEmpty()) return "플레이어";
        return trimmed.length() > MultiProtocol.MAX_NAME_LENGTH
                ? trimmed.substring(0, MultiProtocol.MAX_NAME_LENGTH) : trimmed;
    }

    /** 같은 이름이 있으면 뒤에 2, 3…을 붙인다. */
    private String uniqueName(String name) {
        String candidate = name;
        for (int n = 2; nameTaken(candidate); n++) candidate = name + n;
        return candidate;
    }

    private boolean nameTaken(String name) {
        return seats.values().stream().anyMatch(seat -> seat.name.equals(name));
    }

    private void onDisconnected(ConnectionChannel channel) {
        if (closed) return;
        waitingJoin.remove(channel);
        closingRejected.remove(channel);
        Seat seat = seatsByChannel.remove(channel);
        if (seat == null) return;
        seats.remove(seat.id);
        if (seat.host && (!transferHost || seats.isEmpty())) {
            close();
            return;
        }
        if (seat.host) seats.values().iterator().next().host = true;
        if (match != null && match.alive.contains(seat.id)) eliminate(seat.id, true);
        if (match != null && match.finalizing) {
            match.awaitingFinal.remove(seat.id);
            if (match.awaitingFinal.isEmpty()) finishByScore();
        }
        if (!closed) broadcastRoster();
    }

    // ---- 게임 ----

    private void startMatch() {
        List<PlayerInfo> roster = players();
        match = new Match(roster, config);
        match.roundId = ++nextRoundId;
        for (Seat seat : seats.values()) {
            seat.ready = false;
            seat.inLobby = false;
        }
        broadcast(new MatchStart(config, roster));
    }

    private void onBoard(Seat from, BoardStateMessage board) {
        if (match == null || !match.participants.containsKey(from.id)) return;
        if (!match.finalizing) match.scores.put(from.id, board.snapshot().score());
        match.pending.put(from.id, board.snapshot().pendingAttack().size());
        match.routedSinceBoard.put(from.id, 0);
        PlayerBoard forwarded = new PlayerBoard(from.id, board.sequence(), board.snapshot());
        for (Seat seat : seats.values()) {
            if (seat != from) seat.channel.send(forwarded);
        }
    }

    private void onAttack(Seat from, SendAttack attack) {
        if (match == null || match.finalizing || !match.alive.contains(from.id) || attack.lines().isEmpty()) return;
        // 한 번에 보낼 수 있는 공격은 대기 줄 상한(10줄)을 넘지 않는다. 클라이언트가 보낸 값이라 그대로 믿지 않는다.
        if (attack.lines().size() > com.team10.tetris.game.versus.AttackLines.MAX_PENDING_LINES) return;
        Integer target = chooseTarget(from.id, attack.targetId());
        if (target == null) return;
        match.routedSinceBoard.merge(target, attack.lines().size(), Integer::sum);
        match.lastTarget.put(from.id, target);
        Seat seat = seats.get(target);
        if (seat != null) seat.channel.send(new IncomingAttack(from.id, attack.lines()));
        broadcast(new AttackRouted(from.id, target, attack.lines().size()));
    }

    /**
     * 공격 받을 사람. 요청한 대상이 살아 있는 다른 사람이면 그 사람, 아니면 자동으로 고른다:
     * 살아 있는 상대 중 대기 공격 줄(마지막 보드의 대기 줄 + 그 뒤에 보낸 줄)이 가장 적은 사람.
     * 같으면 보낸 사람이 지난번에 공격한 사람의 다음 사람부터 차례로 본다. 상대가 없으면 null.
     */
    Integer chooseTarget(int fromId, int requested) {
        if (match == null) return null;
        List<Integer> candidates = match.alive.stream().filter(id -> id != fromId).toList();
        if (candidates.isEmpty()) return null;
        if (requested != MultiProtocol.AUTO_TARGET && candidates.contains(requested)) return requested;
        Integer last = match.lastTarget.get(fromId);
        int start = 0;
        while (last != null && start < candidates.size() && candidates.get(start) <= last) start++;
        if (start == candidates.size()) start = 0;
        Integer best = null;
        int bestLoad = Integer.MAX_VALUE;
        for (int i = 0; i < candidates.size(); i++) {
            int id = candidates.get((start + i) % candidates.size());
            int load = match.pending.getOrDefault(id, 0) + match.routedSinceBoard.getOrDefault(id, 0);
            if (load < bestLoad) {
                best = id;
                bestLoad = load;
            }
        }
        return best;
    }

    /** 탈락: 순위는 탈락 직전 생존자 수. 한 명만 남으면 그 사람이 1위로 끝난다. */
    private void eliminate(int id, boolean disconnected) {
        int place = match.alive.size();
        match.alive.remove(id);
        match.places.put(id, place);
        broadcast(new PlayerOut(id, place, disconnected));
        if (match.alive.size() <= 1) {
            for (int survivor : match.alive) match.places.put(survivor, 1);
            finish();
        }
    }

    /** 시간 종료: 살아 있는 사람을 점수 높은 순으로 줄 세운다(같은 점수는 같은 순위). */
    private void finishByScore() {
        List<Integer> alive = List.copyOf(match.alive);
        for (int id : alive) {
            int score = match.scores.getOrDefault(id, 0);
            long higher = alive.stream().filter(other -> match.scores.getOrDefault(other, 0) > score).count();
            match.places.put(id, (int) higher + 1);
        }
        finish();
    }

    private void finish() {
        Match ended = match;
        match = null;
        List<Standing> standings = ended.participants.values().stream()
                .map(player -> new Standing(player.id(), player.name(),
                        ended.places.getOrDefault(player.id(), 1), ended.scores.getOrDefault(player.id(), 0)))
                .sorted(Comparator.comparingInt(Standing::place).thenComparingInt(Standing::playerId))
                .toList();
        broadcast(new MatchEnd(standings));
        broadcastRoster();
    }

    // ---- 보내기 ----

    private void broadcastRoster() {
        broadcast(new Roster(players(), config, match != null));
    }

    private void broadcast(NetMessage message) {
        for (Seat seat : seats.values()) seat.channel.send(message);
    }

    private static final class Seat {
        final int id;
        final ConnectionChannel channel;
        final String name;
        final RoomChat.Limiter chat = new RoomChat.Limiter();
        boolean host;
        boolean ready;
        boolean inLobby = true;

        Seat(int id, ConnectionChannel channel, String name, boolean host) {
            this.id = id;
            this.channel = channel;
            this.name = name;
            this.host = host;
        }

        PlayerInfo info() {
            return new PlayerInfo(id, name, host, ready, inLobby);
        }
    }

    /** 진행 중인 한 판. */
    private static final class Match {
        final Map<Integer, PlayerInfo> participants = new LinkedHashMap<>();
        final Set<Integer> alive = new LinkedHashSet<>();
        final Map<Integer, Integer> places = new HashMap<>();
        final Map<Integer, Integer> scores = new HashMap<>();
        final Map<Integer, Integer> pending = new HashMap<>();
        final Map<Integer, Integer> routedSinceBoard = new HashMap<>();
        final Map<Integer, Integer> lastTarget = new HashMap<>();
        long remainingMs;
        long roundId, finalWaitMs;
        boolean finalizing;
        final Set<Integer> awaitingFinal = new LinkedHashSet<>();

        Match(List<PlayerInfo> roster, VersusConfig config) {
            for (PlayerInfo player : roster) {
                participants.put(player.id(), player);
                alive.add(player.id());
            }
            remainingMs = config.rule() == VersusRule.TIME_LIMIT ? config.timeLimitSeconds() * 1000L : -1;
        }
    }
}
