package com.team10.tetris.profile;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 가입 없이 쓰는 게스트 프로필. 설치할 때 임의 UUID를 발급하고 이후 같은 PC에서 계속 쓴다(하드웨어 식별자는 읽지 않는다).
 *
 * <p>id는 공개해도 되는 이름표일 뿐이다. 구매·랭킹처럼 권한이 필요한 일은 서버가 발급한 비밀 {@code serverToken}으로 확인해야 하며,
 * 토큰이 없으면(서버를 쓴 적 없으면) null이다. 보유 스킨에는 항상 기본 스킨이 들어 있고 장착 스킨은 보유 스킨 중 하나다.
 *
 * @param id           설치별 임의 UUID 문자열
 * @param nickname     {@link Nickname} 규칙을 지킨 이름
 * @param ownedSkins   보유한 스킨 이름 모음(기본 스킨 포함)
 * @param equippedSkin 지금 장착한 스킨 이름
 * @param serverToken  서버가 발급한 비밀 토큰(없으면 null). 화면에 보이거나 다른 사람에게 보내지 않는다
 * @param points       상점에서 쓰는 점수(1인 게임 점수를 쌓은 것). 0 이상
 */
public record GuestProfile(String id, String nickname, Set<String> ownedSkins, String equippedSkin, String serverToken,
        int points) {
    public static final String DEFAULT_SKIN = "default";

    /** 점수 없이(0) 만드는 호출용. */
    public GuestProfile(String id, String nickname, Set<String> ownedSkins, String equippedSkin, String serverToken) {
        this(id, nickname, ownedSkins, equippedSkin, serverToken, 0);
    }

    public GuestProfile {
        UUID.fromString(Objects.requireNonNull(id)); // 형식이 틀리면 IllegalArgumentException
        if (!Nickname.isValid(nickname)) throw new IllegalArgumentException("Invalid nickname");
        nickname = Nickname.clean(nickname);
        ownedSkins = Set.copyOf(Objects.requireNonNull(ownedSkins));
        if (!ownedSkins.contains(DEFAULT_SKIN)) throw new IllegalArgumentException("Default skin is always owned");
        if (!ownedSkins.contains(Objects.requireNonNull(equippedSkin))) throw new IllegalArgumentException("Equipped skin not owned");
        if (serverToken != null && serverToken.isBlank()) serverToken = null;
        if (points < 0) throw new IllegalArgumentException("Points cannot be negative");
    }

    /** 새 설치용: 새 UUID, 「게스트0000」 이름, 기본 스킨. */
    public static GuestProfile create() {
        String id = UUID.randomUUID().toString();
        return new GuestProfile(id, Nickname.defaultFor(id), Set.of(DEFAULT_SKIN), DEFAULT_SKIN, null);
    }

    public GuestProfile withNickname(String newNickname) {
        return new GuestProfile(id, newNickname, ownedSkins, equippedSkin, serverToken, points);
    }

    public GuestProfile withServerToken(String token) {
        return new GuestProfile(id, nickname, ownedSkins, equippedSkin, token, points);
    }

    public GuestProfile withPoints(int newPoints) {
        return new GuestProfile(id, nickname, ownedSkins, equippedSkin, serverToken, newPoints);
    }

    /** 스킨을 새로 보유하고 점수를 {@code price}만큼 쓴다. 호출하는 쪽이 살 수 있는지 먼저 확인한다. */
    public GuestProfile withPurchase(String skin, int price) {
        java.util.Set<String> owned = new java.util.HashSet<>(ownedSkins);
        owned.add(skin);
        return new GuestProfile(id, nickname, owned, equippedSkin, serverToken, points - price);
    }

    public GuestProfile withEquipped(String skin) {
        return new GuestProfile(id, nickname, ownedSkins, skin, serverToken, points);
    }

    /** 로그나 화면에 실수로 토큰이 찍히지 않도록 토큰은 빼고 보여 준다. */
    @Override
    public String toString() {
        return "GuestProfile[id=" + id + ", nickname=" + nickname + ", ownedSkins=" + ownedSkins
                + ", equippedSkin=" + equippedSkin + ", points=" + points + ", serverToken=" + (serverToken == null ? "none" : "***") + "]";
    }
}
