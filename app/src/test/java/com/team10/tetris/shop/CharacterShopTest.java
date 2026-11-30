package com.team10.tetris.shop;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.team10.tetris.profile.*;

class CharacterShopTest {
    @TempDir Path dir;
    @Test void gamePointsCanFundPurchaseWithoutNegativeRewardsOrOverflow() {
        var profile = GuestProfile.create();
        profile = ShopRules.earn(profile, ShopRules.pointsForScore(5000));
        assertEquals(ShopRules.Result.BOUGHT, ShopRules.buy(profile, "levi").result());
        assertEquals(5000, ShopRules.earn(profile, -5).points());
        assertEquals(Integer.MAX_VALUE, ShopRules.earn(profile.withPoints(Integer.MAX_VALUE - 1), 50).points());
    }
    @Test void eachNamedCharacterCanBeBoughtEquippedAndRestored() throws Exception {
        Map<String, String> names = Map.of("levi", "리바이", "annie", "엘빈", "mikasa", "미카사", "hange", "한지", "eren", "에렌");
        assertNull(SkinCatalog.DEFAULT.characterImage());
        assertFalse(GuestProfile.create().ownedSkins().contains("levi"));
        for (var entry : names.entrySet()) {
            Skin skin = SkinCatalog.find(entry.getKey()).orElseThrow();
            assertEquals(entry.getValue(), skin.name());
            assertEquals(5000, skin.price());
            assertNotNull(getClass().getResource(skin.characterImage()));
            GuestProfile fresh = GuestProfile.create().withPoints(5000);
            assertEquals(ShopRules.Result.NOT_OWNED, ShopRules.equip(fresh, skin.id()).result());
            assertEquals(ShopRules.Result.NOT_ENOUGH_POINTS, ShopRules.buy(fresh.withPoints(4999), skin.id()).result());
            var bought = ShopRules.buy(fresh, skin.id());
            assertEquals(ShopRules.Result.BOUGHT, bought.result());
            assertEquals(0, bought.profile().points());
            assertEquals("default", bought.profile().equippedCharacter(), "Buying does not equip automatically");
            assertEquals(ShopRules.Result.ALREADY_OWNED, ShopRules.buy(bought.profile(), skin.id()).result());
            var equipped = ShopRules.equip(bought.profile(), skin.id()).profile();
            var file = dir.resolve(skin.id() + ".properties");
            new LocalProfileStore(file).save(equipped);
            assertEquals(equipped, new LocalProfileStore(file).load());
        }
    }

    @Test void existingAnniePurchaseAndEquipmentBecomeErwinWithoutChargingAgain() throws Exception {
        var profile = GuestProfile.create().withPoints(10000).withPurchase("annie", 5000).withEquippedCharacter("annie");
        var store = new LocalProfileStore(dir.resolve("legacy-character.properties"));
        store.save(profile);
        var restored = store.load();
        assertEquals("엘빈", SkinCatalog.characterOf(restored).name());
        assertEquals(5000, restored.points());
        assertEquals(ShopRules.Result.ALREADY_OWNED, ShopRules.buy(restored, "annie").result());
        assertEquals(ShopRules.Result.ALREADY_EQUIPPED, ShopRules.equip(restored, "annie").result());
        assertEquals(profile, restored);
    }
}
