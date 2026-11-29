package com.team10.tetris.multi;

import java.io.Serializable;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.net.NetMessage;

/**
 * 다인 대전(도전 과제) 메시지. 모든 메시지는 서버({@link MultiRoom})를 거친다.
 * 참가자끼리 직접 연결하지 않고, 방장 PC 안의 서버에 모두(방장 포함) 접속하는 별 모양 구조다.
 *
 * <p>게임 중 보드 상태는 1:1 P2P의 {@link com.team10.tetris.net.BoardStateMessage}를 그대로 서버에 보내고,
 * 서버가 보낸 사람 번호를 붙여 {@link PlayerBoard}로 나머지 모두에게 나눠 준다.
 */
public final class MultiProtocol {

    /** 다인 대전 서버 포트. 1:1 P2P(52010)와 겹치지 않게 다른 포트를 쓴다. */
    public static final int DEFAULT_PORT = 52011;
    /** 2명은 1:1 P2P 대전으로 하고, 다인 대전은 3명부터 시작한다. */
    public static final int MIN_PLAYERS = 3;
    public static final int MAX_PLAYERS = 4;
    public static final int MAX_NAME_LENGTH = 10;
    /** {@link SendAttack#targetId()}가 이 값이면 서버가 대상을 고른다. */
    public static final int AUTO_TARGET = 0;

    private MultiProtocol() {
    }

    /**
     * 참가자 한 명의 대기실 정보.
     *
     * @param inLobby 대기실에 있는지. 결과 화면에 남아 있으면 false("돌아오는 중")
     */
    public record PlayerInfo(int id, String name, boolean host, boolean ready, boolean inLobby)
            implements Serializable {
        public PlayerInfo {
            Objects.requireNonNull(name);
        }
    }

    /** 한 판의 최종 순위 한 줄. 같은 순위가 있을 수 있다(시간제한 동점). */
    public record Standing(int playerId, String name, int place, int score) implements Serializable {
        public Standing {
            Objects.requireNonNull(name);
        }
    }

    // ---- 참가자 → 서버 ----

    /** 접속 직후 보내는 입장 요청. 방장은 서버가 만든 열쇠를, 나머지는 0을 보낸다. */
    public record Join(String name, long hostKey, String roomCode) implements NetMessage {
        public Join {
            Objects.requireNonNull(name);
            Objects.requireNonNull(roomCode);
        }

        /** 방 코드 없이(방장은 열쇠로 증명하므로 필요 없다). */
        public Join(String name, long hostKey) {
            this(name, hostKey, "");
        }
    }

    /** 대기실 준비 / 준비 취소. */
    public record SetReady(boolean ready) implements NetMessage {
    }

    /** 방장만: 대전 방식·난이도 변경. */
    public record SelectConfig(VersusConfig config) implements NetMessage {
        public SelectConfig {
            Objects.requireNonNull(config);
        }
    }

    /** 방장만: 게임 시작 요청. 서버가 조건(최소 인원 이상, 모두 대기실·준비)을 확인한다. */
    public record StartRequest() implements NetMessage {
    }

    /** 공격 줄. 대상은 지금은 항상 {@link #AUTO_TARGET}이고 서버가 고른다. */
    public record SendAttack(AttackLines lines, int targetId) implements NetMessage {
        public SendAttack {
            Objects.requireNonNull(lines);
        }
    }

    /** 더 이상 블록을 쌓을 수 없게 됨. */
    public record ToppedOut(int score) implements NetMessage {
    }

    /** 결과 화면에서 대기실로 돌아옴. */
    public record BackToLobby() implements NetMessage {
    }

    /** 서버 마감 요청의 라운드 번호를 그대로 돌려주는 확정 점수. */
    public record FinalScore(long roundId, int score) implements NetMessage {
        public FinalScore { if (score < 0) throw new IllegalArgumentException("Negative score"); }
    }

    public record CollectFinalScores(long roundId) implements NetMessage { }

    // ---- 서버 → 참가자 ----

    /** 입장 허락과 내 번호. */
    public record Welcome(int yourId) implements NetMessage {
    }

    /** 입장 거절(정원 초과·게임 중). 서버는 보낸 뒤 연결을 닫는다. */
    public record Rejected(String reason) implements NetMessage {
        public Rejected {
            Objects.requireNonNull(reason);
        }
    }

    /** 대기실 상태: 참가자 목록(입장 순서), 방장이 고른 설정, 게임 진행 여부. */
    public record Roster(List<PlayerInfo> players, VersusConfig config, boolean inGame) implements NetMessage {
        public Roster {
            players = List.copyOf(players);
            Objects.requireNonNull(config);
        }
    }

    /** 게임 시작. 받은 쪽은 이 메시지를 처리하는 핸들러 안에서 게임 핸들러를 설치한다. */
    public record MatchStart(VersusConfig config, List<PlayerInfo> players) implements NetMessage {
        public MatchStart {
            Objects.requireNonNull(config);
            players = List.copyOf(players);
        }
    }

    /** 다른 참가자의 최신 보드. */
    public record PlayerBoard(int playerId, long sequence, GameSnapshot snapshot) implements NetMessage {
        public PlayerBoard {
            Objects.requireNonNull(snapshot).requireWellFormed();
        }
    }

    /** 나에게 온 공격 줄. */
    public record IncomingAttack(int fromId, AttackLines lines) implements NetMessage {
        public IncomingAttack {
            Objects.requireNonNull(lines);
        }
    }

    /** 누가 누구에게 몇 줄을 보냈는지(화면 표시용, 모두에게). */
    public record AttackRouted(int fromId, int toId, int lineCount) implements NetMessage {
    }

    /** 참가자 탈락과 그 순위. 연결이 끊긴 참가자도 탈락으로 알린다. */
    public record PlayerOut(int playerId, int place, boolean disconnected) implements NetMessage {
    }

    /** 한 판의 결과. 순위 순서대로. */
    public record MatchEnd(List<Standing> standings) implements NetMessage {
        public MatchEnd {
            standings = List.copyOf(standings);
        }
    }
}
