package com.team10.tetris.shop;

import com.team10.tetris.profile.GuestProfile;

/**
 * 점수를 쌓고 스킨을 사고 끼우는 규칙. 화면과 저장에서 떨어진 순수 계산이라 따로 테스트한다.
 * 스킨은 1인 게임에서 쌓은 점수로 산다(현금 결제 없음). 값은 첫 버전 제안이다(팀 합의 전).
 * 서버가 생기면 잔액·보유 확인은 서버가 기준이 된다(docs/profile-contract.md).
 */
public final class ShopRules {
    /** 한 번에 쌓는 점수의 상한(비정상 입력으로 잔액이 넘치지 않도록). */
    public static final int MAX_REWARD = 1_000_000;

    /** 결과 종류. */
    public enum Result { BOUGHT, EQUIPPED, ALREADY_OWNED, ALREADY_EQUIPPED, NOT_ENOUGH_POINTS, NOT_OWNED, UNKNOWN_SKIN }

    /** 결과와 그에 따라 바뀐(또는 그대로인) 프로필. */
    public record Outcome(Result result, GuestProfile profile) {
        public boolean changed() {
            return result == Result.BOUGHT || result == Result.EQUIPPED;
        }
    }

    private ShopRules() { }

    /** 1인 게임이 끝났을 때 쌓는 점수: 그 판의 점수 그대로(상한까지). */
    public static int pointsForScore(int score) {
        return Math.max(0, Math.min(MAX_REWARD, score));
    }

    /**
     * 같은 PC 대전이 끝났을 때 쌓는 점수. 이 PC의 프로필 하나에 쌓으므로 <b>이긴 플레이어의 점수</b>를 쓴다.
     * 무승부면 두 점수 중 높은 쪽. 어느 쪽이든 {@link #pointsForScore}로 상한을 건다. (첫 버전 제안, 팀 합의 전)
     */
    public static int pointsForVersus(com.team10.tetris.game.versus.VersusResult result, int player1Score, int player2Score) {
        int score = result.isDraw() ? Math.max(player1Score, player2Score)
                : result.winner() == com.team10.tetris.game.versus.PlayerSide.PLAYER1 ? player1Score : player2Score;
        return pointsForScore(score);
    }

    /** 점수를 더한다. 음수나 상한을 넘는 값은 걸러서 잔액이 줄거나 넘치지 않는다. */
    public static GuestProfile earn(GuestProfile profile, int points) {
        int reward = Math.max(0, Math.min(MAX_REWARD, points));
        return reward == 0 ? profile : profile.withPoints((int) Math.min(Integer.MAX_VALUE, (long) profile.points() + reward));
    }

    /** 스킨을 산다. 이미 가졌으면 점수를 쓰지 않는다. 사기만 하고 끼우지는 않는다. */
    public static Outcome buy(GuestProfile profile, String skinId) {
        Skin skin = SkinCatalog.find(skinId).orElse(null);
        if (skin == null) return new Outcome(Result.UNKNOWN_SKIN, profile);
        if (profile.ownedSkins().contains(skin.id())) return new Outcome(Result.ALREADY_OWNED, profile);
        if (profile.points() < skin.price()) return new Outcome(Result.NOT_ENOUGH_POINTS, profile);
        return new Outcome(Result.BOUGHT, profile.withPurchase(skin.id(), skin.price()));
    }

    /** 가진 스킨을 끼운다. */
    public static Outcome equip(GuestProfile profile, String skinId) {
        Skin skin = SkinCatalog.find(skinId).orElse(null);
        if (skin == null) return new Outcome(Result.UNKNOWN_SKIN, profile);
        if (!profile.ownedSkins().contains(skin.id())) return new Outcome(Result.NOT_OWNED, profile);
        if (profile.equippedSkin().equals(skin.id())) return new Outcome(Result.ALREADY_EQUIPPED, profile);
        return new Outcome(Result.EQUIPPED, profile.withEquipped(skin.id()));
    }
}
