package com.team10.tetris.profile;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 가입 없이 쓰는 게스트 프로필. 설치할 때 임의 UUID를 발급하고 이후 같은 PC에서 계속 쓴다(하드웨어 식별자는 읽지 않는다).
 *
 * <p>보유 스킨에는 항상 기본 스킨이 들어 있고 장착한 배경과 캐릭터는 각각 보유 스킨 중 하나다.
 * serverToken은 과거 저장 파일 호환용 미사용 값이며 인증·전송에는 쓰지 않는다.
 *
 * @param id           설치별 임의 UUID 문자열
 * @param nickname     {@link Nickname} 규칙을 지킨 이름
 * @param ownedSkins   보유한 스킨 이름 모음(기본 스킨 포함)
 * @param equippedBackground 장착한 배경 ID
 * @param equippedCharacter 장착한 캐릭터 ID
 * @param serverToken  과거 파일 호환용 미사용 값(없으면 null). 화면·로그에 표시하지 않는다
 * @param points       상점에서 쓰는 점수(1인 게임 점수를 쌓은 것). 0 이상
 */
public record GuestProfile(String id, String nickname, Set<String> ownedSkins, String equippedBackground, String equippedCharacter, String serverToken,
        int points) {
    public static final String DEFAULT_SKIN = "default";

    public GuestProfile {
        UUID.fromString(Objects.requireNonNull(id)); // 형식이 틀리면 IllegalArgumentException
        if (!Nickname.isValid(nickname)) throw new IllegalArgumentException("Invalid nickname");
        nickname = Nickname.clean(nickname);
        ownedSkins = Set.copyOf(Objects.requireNonNull(ownedSkins));
        if (!ownedSkins.contains(DEFAULT_SKIN)) throw new IllegalArgumentException("Default skin is always owned");
        if (!ownedSkins.contains(Objects.requireNonNull(equippedBackground))
                || !ownedSkins.contains(Objects.requireNonNull(equippedCharacter))) {
            throw new IllegalArgumentException("Equipped skin not owned");
        }
        if (serverToken != null && serverToken.isBlank()) serverToken = null;
        if (points < 0) throw new IllegalArgumentException("Points cannot be negative");
    }

    /** 새 설치용: 새 UUID, 「게스트0000」 이름, 기본 스킨. */
    public static GuestProfile create() {
        String id = UUID.randomUUID().toString();
        return new GuestProfile(id, Nickname.defaultFor(id), Set.of(DEFAULT_SKIN), DEFAULT_SKIN, DEFAULT_SKIN, null, 0);
    }

    public GuestProfile withNickname(String newNickname) {
        return new GuestProfile(id, newNickname, ownedSkins, equippedBackground, equippedCharacter, serverToken, points);
    }

    public GuestProfile withServerToken(String token) {
        return new GuestProfile(id, nickname, ownedSkins, equippedBackground, equippedCharacter, token, points);
    }

    public GuestProfile withPoints(int newPoints) {
        return new GuestProfile(id, nickname, ownedSkins, equippedBackground, equippedCharacter, serverToken, newPoints);
    }

    /** 스킨을 새로 보유하고 점수를 {@code price}만큼 쓴다. 호출하는 쪽이 살 수 있는지 먼저 확인한다. */
    public GuestProfile withPurchase(String skin, int price) {
        java.util.Set<String> owned = new java.util.HashSet<>(ownedSkins);
        owned.add(skin);
        return new GuestProfile(id, nickname, owned, equippedBackground, equippedCharacter, serverToken, points - price);
    }

    public GuestProfile withEquippedBackground(String skin) {
        return new GuestProfile(id, nickname, ownedSkins, skin, equippedCharacter, serverToken, points);
    }

    public GuestProfile withEquippedCharacter(String skin) {
        return new GuestProfile(id, nickname, ownedSkins, equippedBackground, skin, serverToken, points);
    }

    /** 로그나 화면에 실수로 토큰이 찍히지 않도록 토큰은 빼고 보여 준다. */
    @Override
    public String toString() {
        return "GuestProfile[id=" + id + ", nickname=" + nickname + ", ownedSkins=" + ownedSkins
                + ", equippedBackground=" + equippedBackground + ", equippedCharacter=" + equippedCharacter + ", points=" + points + ", serverToken=" + (serverToken == null ? "none" : "***") + "]";
    }
}
