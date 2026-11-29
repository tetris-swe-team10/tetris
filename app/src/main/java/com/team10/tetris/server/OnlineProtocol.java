package com.team10.tetris.server;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.multi.MultiProtocol.Standing;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.profile.Nickname;

/** 전용 서버 메시지. 기존 P2P 메시지를 바꾸거나 클라이언트 점수를 결과로 받지 않는다. */
public final class OnlineProtocol {
    private OnlineProtocol() { }
    public enum Mode { FRIENDLY, RANKED }
    public record Register(UUID installationId, String nickname) implements NetMessage { }
    public record Login(UUID id, String token) implements NetMessage {
        @Override public String toString() { return "Login[id=" + id + ", token=REDACTED]"; }
    }
    public record GetProfile() implements NetMessage { }
    public record Rename(String nickname) implements NetMessage { }
    public record BuySkin(String skinId) implements NetMessage { }
    public record EquipSkin(String skinId) implements NetMessage { }
    public record ListRooms() implements NetMessage { }
    public record CreateRoom(String title, Mode mode, VersusConfig config) implements NetMessage { }
    public record JoinRoom(String code) implements NetMessage { }
    public record LeaveRoom() implements NetMessage { }
    public record Ready(boolean value) implements NetMessage { }
    public record Start() implements NetMessage { }
    public record Play(GameCommand command) implements NetMessage { }
    public record Rematch(boolean agree) implements NetMessage { }
    public record Leaderboard(int limit) implements NetMessage { }

    /** 토큰을 가진 로컬 GuestProfile을 일반 응답/저장 형식으로 사용하지 않는다. */
    public record PublicProfile(UUID id, String nickname, Set<String> ownedSkins, String equippedSkin) implements Serializable {
        public PublicProfile {
            java.util.Objects.requireNonNull(id);
            if (!Nickname.isValid(nickname)) throw new IllegalArgumentException("Nickname: 1..12 characters");
            nickname = Nickname.clean(nickname);
            ownedSkins = Set.copyOf(ownedSkins);
            if (!ownedSkins.contains("default") || !ownedSkins.contains(equippedSkin))
                throw new IllegalArgumentException("Default and equipped skin must be owned");
        }
    }
    public record Account(PublicProfile profile, int coins, int rating, int rankedGames,
            int wins, int losses, int draws) implements Serializable { }
    /** token은 저장용 자격 증명이며 로그·화면에 출력하지 않는다. */
    public record Registered(UUID id, String token, Account account) implements NetMessage {
        @Override public String toString() { return "Registered[id=" + id + ", token=REDACTED, account=" + account + "]"; }
    }
    public record Profile(Account account) implements NetMessage { }
    public record Error(String code, String message) implements NetMessage { }
    public record Skin(String id, String name, int price) implements Serializable { }
    public record Catalog(List<Skin> skins) implements NetMessage {
        public Catalog { skins = List.copyOf(skins); }
    }
    public record RoomInfo(String code, String title, Mode mode, int players, int capacity, boolean inGame)
            implements Serializable { }
    public record Rooms(List<RoomInfo> rooms) implements NetMessage {
        public Rooms { rooms = List.copyOf(rooms); }
    }
    public record RoomState(RoomInfo room, VersusConfig config, int myId, List<PlayerInfo> players,
            Map<Integer, GameSnapshot> boards, List<Standing> results, Set<Integer> rematchVotes,
            long remainingMs, List<com.team10.tetris.multi.MultiMatch.AttackEvent> attacks, int myLandingCount) implements NetMessage {
        public RoomState {
            players = List.copyOf(players); boards = Map.copyOf(boards);
            results = List.copyOf(results); rematchVotes = Set.copyOf(rematchVotes);
            attacks = List.copyOf(attacks);
        }
    }
    public record LeftRoom() implements NetMessage { }
    public record Rank(int position, UUID id, String nickname, int rating, int games, int wins, int losses, int draws)
            implements Serializable { }
    public record Ranking(List<Rank> rows) implements NetMessage {
        public Ranking { rows = List.copyOf(rows); }
    }
}
