package com.team10.tetris.shop;

import com.team10.tetris.profile.GuestProfile;

/**
 * 코인을 얻고 스킨을 사고 끼우는 규칙. 화면과 저장에서 떨어진 순수 계산이라 따로 테스트한다.
 * 코인은 플레이 보상이며 현금 결제는 없다. 값은 첫 버전 제안이다(팀 합의 전).
 * 서버가 생기면 잔액·보유 확인은 서버가 기준이 된다(docs/profile-contract.md).
 */
public final class ShopRules {
    /** 1인 게임에서 지운 줄 하나당 코인. */
    public static final int COINS_PER_LINE = 1;
    /** 같은 PC 대전·P2P 대전에서 이기면 받는 코인. */
    public static final int LOCAL_VERSUS_WIN = 10;
    public static final int P2P_WIN = 20;
    /** 한 번에 받는 코인의 상한(비정상 입력으로 잔액이 넘치지 않도록). */
    public static final int MAX_REWARD = 1_000;

    /** 결과 종류. */
    public enum Result { BOUGHT, EQUIPPED, ALREADY_OWNED, ALREADY_EQUIPPED, NOT_ENOUGH_COINS, NOT_OWNED, UNKNOWN_SKIN }

    /** 결과와 그에 따라 바뀐(또는 그대로인) 프로필. */
    public record Outcome(Result result, GuestProfile profile) {
        public boolean changed() {
            return result == Result.BOUGHT || result == Result.EQUIPPED;
        }
    }

    private ShopRules() { }

    /** 1인 게임에서 얻는 코인: 지운 줄 수. */
    public static int coinsForLines(int clearedLines) {
        return Math.max(0, Math.min(MAX_REWARD, clearedLines * COINS_PER_LINE));
    }

    /** 코인을 더한다. 음수나 상한을 넘는 값은 걸러서 잔액이 줄거나 넘치지 않는다. */
    public static GuestProfile earn(GuestProfile profile, int coins) {
        int reward = Math.max(0, Math.min(MAX_REWARD, coins));
        return reward == 0 ? profile : profile.withCoins((int) Math.min(Integer.MAX_VALUE, (long) profile.coins() + reward));
    }

    /** 스킨을 산다. 이미 가졌으면 코인을 쓰지 않는다. 사기만 하고 끼우지는 않는다. */
    public static Outcome buy(GuestProfile profile, String skinId) {
        Skin skin = SkinCatalog.find(skinId).orElse(null);
        if (skin == null) return new Outcome(Result.UNKNOWN_SKIN, profile);
        if (profile.ownedSkins().contains(skin.id())) return new Outcome(Result.ALREADY_OWNED, profile);
        if (profile.coins() < skin.price()) return new Outcome(Result.NOT_ENOUGH_COINS, profile);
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
