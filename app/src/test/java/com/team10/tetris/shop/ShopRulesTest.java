package com.team10.tetris.shop;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import com.team10.tetris.profile.GuestProfile;
import com.team10.tetris.profile.LocalProfileStore;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.settings.SettingsManager;
import com.team10.tetris.shop.ShopRules.Result;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 상점 규칙: 점수 지급, 구매, 장착, 저장. */
class ShopRulesTest {
    @TempDir Path temp;

    private static GuestProfile rich(int points) {
        return GuestProfile.create().withPoints(points);
    }

    @Test
    void catalogHasADefaultSkinThatCostsNothingAndUniqueIds() {
        assertEquals(0, SkinCatalog.DEFAULT.price());
        assertFalse(SkinCatalog.DEFAULT.hasTint(), "기본 스킨은 배경을 덮지 않는다");
        Set<String> ids = new HashSet<>();
        for (Skin skin : SkinCatalog.all()) assertTrue(ids.add(skin.id()), "id 중복: " + skin.id());
        assertEquals(GuestProfile.DEFAULT_SKIN, SkinCatalog.all().get(0).id(), "기본 스킨이 맨 앞");
        assertTrue(SkinCatalog.all().stream().skip(1).allMatch(skin -> skin.price() > 0 && skin.hasTint()));
        assertEquals(SkinCatalog.DEFAULT, SkinCatalog.of(rich(0).withEquipped("default")));
    }

    @Test
    void earningAddsCoinsButNeverNegativeOrAboveTheCap() {
        GuestProfile profile = rich(5);
        assertEquals(15, ShopRules.earn(profile, 10).points());
        assertEquals(5, ShopRules.earn(profile, 0).points());
        assertEquals(5, ShopRules.earn(profile, -50).points(), "음수로 잔액이 줄지 않는다");
        assertEquals(5 + ShopRules.MAX_REWARD, ShopRules.earn(profile, 1_000_000).points(), "한 번에 받는 양은 상한까지");
        assertEquals(Integer.MAX_VALUE, ShopRules.earn(rich(Integer.MAX_VALUE - 1), 500).points(), "잔액이 넘치지 않는다");
        assertEquals(0, ShopRules.pointsForScore(0));
        assertEquals(2345, ShopRules.pointsForScore(2345), "그 판의 점수 그대로");
        assertEquals(0, ShopRules.pointsForScore(-3));
        assertEquals(ShopRules.MAX_REWARD, ShopRules.pointsForScore(Integer.MAX_VALUE));
    }

    @Test
    void versusPointsAreTheWinnersScoreOrTheHigherOneOnADraw() {
        var p1 = new com.team10.tetris.game.versus.VersusResult(com.team10.tetris.game.versus.PlayerSide.PLAYER1,
                com.team10.tetris.game.versus.VersusResult.Reason.TOPPED_OUT);
        var p2 = new com.team10.tetris.game.versus.VersusResult(com.team10.tetris.game.versus.PlayerSide.PLAYER2,
                com.team10.tetris.game.versus.VersusResult.Reason.TIME_UP);
        var draw = new com.team10.tetris.game.versus.VersusResult(null, com.team10.tetris.game.versus.VersusResult.Reason.TIME_UP);
        assertEquals(1200, ShopRules.pointsForVersus(p1, 1200, 3400), "1P가 이기면 1P 점수(상대가 더 높아도)");
        assertEquals(3400, ShopRules.pointsForVersus(p2, 1200, 3400), "2P가 이기면 2P 점수");
        assertEquals(3400, ShopRules.pointsForVersus(draw, 1200, 3400), "무승부는 높은 쪽");
        assertEquals(ShopRules.MAX_REWARD, ShopRules.pointsForVersus(p1, Integer.MAX_VALUE, 0), "상한");
    }

    @Test
    void buyingSpendsExactlyThePriceOnceAndDoesNotEquip() {
        Skin skin = SkinCatalog.find("crimson-dusk").orElseThrow();
        var outcome = ShopRules.buy(rich(skin.price() + 7), skin.id());
        assertEquals(Result.BOUGHT, outcome.result());
        assertEquals(7, outcome.profile().points());
        assertTrue(outcome.profile().ownedSkins().contains(skin.id()));
        assertEquals("default", outcome.profile().equippedSkin(), "사기만 하고 끼우지는 않는다");

        var again = ShopRules.buy(outcome.profile(), skin.id());
        assertEquals(Result.ALREADY_OWNED, again.result());
        assertEquals(7, again.profile().points(), "이미 가진 것은 점수을 쓰지 않는다");
    }

    @Test
    void buyingFailsWithoutEnoughCoinsOrForUnknownSkins() {
        Skin skin = SkinCatalog.find("golden-hour").orElseThrow();
        GuestProfile poor = rich(skin.price() - 1);
        var short1 = ShopRules.buy(poor, skin.id());
        assertEquals(Result.NOT_ENOUGH_POINTS, short1.result());
        assertSame(poor, short1.profile(), "실패하면 프로필이 그대로");
        assertFalse(short1.changed());
        assertEquals(Result.UNKNOWN_SKIN, ShopRules.buy(rich(9999), "no-such-skin").result());
        assertEquals(Result.BOUGHT, ShopRules.buy(rich(skin.price()), skin.id()).result(), "딱 맞는 점수으로도 살 수 있다");
    }

    @Test
    void equippingNeedsAnOwnedSkin() {
        GuestProfile owner = ShopRules.buy(rich(5000), "midnight").profile();
        assertEquals(Result.NOT_OWNED, ShopRules.equip(owner, "forest").result());
        var equipped = ShopRules.equip(owner, "midnight");
        assertEquals(Result.EQUIPPED, equipped.result());
        assertEquals("midnight", equipped.profile().equippedSkin());
        assertEquals(Result.ALREADY_EQUIPPED, ShopRules.equip(equipped.profile(), "midnight").result());
        assertEquals(Result.EQUIPPED, ShopRules.equip(equipped.profile(), "default").result(), "기본 스킨으로 되돌릴 수 있다");
        assertEquals(Result.UNKNOWN_SKIN, ShopRules.equip(owner, "ghost").result());
    }

    @Test
    void pointsAndSkinsSurviveARestart() throws Exception {
        Path settingsFile = temp.resolve("settings.properties");
        GameSettings settings = new GameSettings(new SettingsManager(settingsFile));
        settings.updateProfile(p -> ShopRules.earn(p, 3000));
        var bought = ShopRules.buy(settings.getProfile(), "forest");
        settings.updateProfile(p -> bought.profile());
        settings.updateProfile(p -> ShopRules.equip(p, "forest").profile());

        GameSettings next = new GameSettings(new SettingsManager(settingsFile));
        assertEquals(500, next.getProfile().points());
        assertEquals("forest", next.getProfile().equippedSkin());
        assertTrue(next.getProfile().ownedSkins().contains("forest"));
        next.resetDefaults();
        assertEquals(500, new GameSettings(new SettingsManager(settingsFile)).getProfile().points(), "설정 초기화는 점수을 지우지 않는다");
    }

    @Test
    void brokenOrNegativeCoinsInTheFileBecomeZeroAndNegativeProfilesAreRejected() throws Exception {
        String id = GuestProfile.create().id();
        Path file = temp.resolve("profile.properties");
        Files.writeString(file, "id=" + id + "\npoints=-5\n", StandardCharsets.UTF_8);
        assertEquals(0, new LocalProfileStore(file).load().points());
        Files.writeString(file, "id=" + id + "\npoints=abc\n", StandardCharsets.UTF_8);
        assertEquals(0, new LocalProfileStore(file).load().points());
        assertThrows(IllegalArgumentException.class, () -> rich(-1));
    }
}
