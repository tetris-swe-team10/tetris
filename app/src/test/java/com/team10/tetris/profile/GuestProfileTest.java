package com.team10.tetris.profile;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.settings.SettingsManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 게스트 프로필: 닉네임 규칙, 파일 저장·복구, 설정과의 연결. */
class GuestProfileTest {
    @TempDir Path temp;

    private Path file() { return temp.resolve("profile.properties"); }

    // ---- 닉네임 ----

    @Test
    void nicknameRulesCleanLengthAndDefault() {
        assertEquals("a b", Nickname.clean("  a \t  b\n"), "공백 정리");
        assertEquals("ab", Nickname.clean("a\u0007b"), "제어 문자 제거");
        assertFalse(Nickname.isValid("   "));
        assertFalse(Nickname.isValid("\n"));
        assertFalse(Nickname.isValid(null));
        assertTrue(Nickname.isValid("가".repeat(Nickname.MAX_LENGTH)));
        assertFalse(Nickname.isValid("가".repeat(Nickname.MAX_LENGTH + 1)));
        assertEquals(Nickname.defaultFor("x"), Nickname.defaultFor("x"), "같은 ID는 같은 기본 이름");
        assertTrue(Nickname.defaultFor("some-id").matches("게스트\\d{4}"));
    }

    // ---- 프로필 값 ----

    @Test
    void newProfileHasRandomIdDefaultNameAndOnlyTheDefaultSkin() {
        GuestProfile a = GuestProfile.create(), b = GuestProfile.create();
        assertNotEquals(a.id(), b.id(), "설치마다 다른 임의 ID");
        assertEquals(Nickname.defaultFor(a.id()), a.nickname());
        assertEquals(Set.of(GuestProfile.DEFAULT_SKIN), a.ownedSkins());
        assertEquals(GuestProfile.DEFAULT_SKIN, a.equippedBackground());
        assertNull(a.serverToken());
    }

    @Test
    void invalidProfilesAreRejected() {
        String id = GuestProfile.create().id();
        Set<String> owned = Set.of("default", "levi");
        assertThrows(IllegalArgumentException.class, () -> new GuestProfile("not-a-uuid", "이름", owned, "default", "default", null, 0));
        assertThrows(IllegalArgumentException.class, () -> new GuestProfile(id, "  ", owned, "default", "default", null, 0));
        assertThrows(IllegalArgumentException.class, () -> new GuestProfile(id, "이름", Set.of("levi"), "default", "levi", null, 0), "기본 스킨은 항상 보유");
        assertThrows(IllegalArgumentException.class, () -> new GuestProfile(id, "이름", Set.of("default"), "default", "levi", null, 0), "장착은 보유 중에서");
        assertNull(new GuestProfile(id, "이름", owned, "default", "levi", "  ", 0).serverToken(), "빈 토큰은 없는 것");
    }

    @Test
    void toStringNeverShowsTheServerToken() {
        GuestProfile profile = GuestProfile.create().withServerToken("SECRET-TOKEN-123");
        assertFalse(profile.toString().contains("SECRET-TOKEN-123"));
        assertTrue(profile.toString().contains("***"));
    }

    // ---- 파일 ----

    @Test
    void firstLoadCreatesAndSavesAndLaterLoadsKeepTheSameId() {
        assertFalse(Files.exists(file()));
        GuestProfile first = new LocalProfileStore(file()).load();
        assertTrue(Files.exists(file()), "처음 읽을 때 만들어 저장한다");
        GuestProfile again = new LocalProfileStore(file()).load();
        assertEquals(first, again, "다음 실행에도 같은 프로필");
    }

    @Test
    void saveAndLoadRoundTripsEveryField() throws Exception {
        LocalProfileStore store = new LocalProfileStore(file());
        GuestProfile profile = new GuestProfile(GuestProfile.create().id(), "리바이", Set.of("default", "forest", "levi", "armin"), "forest", "levi", "tok-1", 17);
        store.save(profile);
        assertEquals(profile, new LocalProfileStore(file()).load());
    }

    @Test
    void migratesLegacyEquipmentIntoTheMatchingCategory() throws Exception {
        String id = GuestProfile.create().id();
        for (String oldEquipment : Set.of("forest", "levi")) {
            Files.writeString(file(), "id=" + id + "\nnickname=이름\nownedSkins=default,forest,levi\n"
                    + "equippedSkin=" + oldEquipment + "\npoints=42\n", StandardCharsets.UTF_8);
            GuestProfile loaded = new LocalProfileStore(file()).load();
            assertEquals("forest".equals(oldEquipment) ? "forest" : "default", loaded.equippedBackground());
            assertEquals("levi".equals(oldEquipment) ? "levi" : "default", loaded.equippedCharacter());
            assertEquals(42, loaded.points());
            assertEquals(loaded, new LocalProfileStore(file()).load());
        }
    }

    @Test
    void brokenValuesAreRepairedPerKeyAndTheValidIdIsKept() throws Exception {
        String id = GuestProfile.create().id();
        Files.writeString(file(), "id=" + id + "\nnickname=\nownedSkins=levi, ,armin\nequippedSkin=ghost\n", StandardCharsets.UTF_8);
        GuestProfile loaded = new LocalProfileStore(file()).load();
        assertEquals(id, loaded.id(), "올바른 ID는 유지");
        assertEquals(Nickname.defaultFor(id), loaded.nickname(), "틀린 닉네임만 기본 이름으로");
        assertEquals(Set.of("default", "levi", "armin"), loaded.ownedSkins());
        assertEquals("default", loaded.equippedCharacter(), "보유하지 않은 장착 스킨은 기본으로");
        assertEquals(loaded, new LocalProfileStore(file()).load(), "고친 내용을 파일에도 반영");
    }

    @Test
    void repairedSkinListAndBlankTokenAreWrittenBackEvenWhenTheOtherKeysWereFine() throws Exception {
        String id = GuestProfile.create().id();
        Files.writeString(file(), "id=" + id + "\nnickname=이름\nownedSkins=levi, ,armin\nequippedSkin=default\nserverToken=   \n",
                StandardCharsets.UTF_8);
        GuestProfile loaded = new LocalProfileStore(file()).load();
        assertEquals(Set.of("default", "levi", "armin"), loaded.ownedSkins());
        assertNull(loaded.serverToken(), "빈 토큰은 없는 것");
        String text = Files.readString(file(), StandardCharsets.UTF_8);
        assertTrue(text.contains("ownedSkins=armin,default,levi"), "고친 보유 스킨 목록을 파일에도 반영: " + text);
        assertFalse(text.contains("serverToken"), "빈 토큰은 파일에서도 지운다");
    }

    @Test
    void aBrokenIdGetsANewOneInsteadOfCrashing() throws Exception {
        Files.writeString(file(), "id=oops\nnickname=이름\n", StandardCharsets.UTF_8);
        GuestProfile loaded = new LocalProfileStore(file()).load();
        assertDoesNotThrow(() -> java.util.UUID.fromString(loaded.id()));
        assertEquals("이름", loaded.nickname());
    }

    // ---- 설정과의 연결 ----

    @Test
    void settingsExposeTheNicknameSaveItAndKeepTheProfileWhenSettingsReset() throws Exception {
        Path settingsFile = temp.resolve("settings.properties");
        GameSettings settings = new GameSettings(new SettingsManager(settingsFile));
        String id = settings.getProfile().id();
        assertTrue(Nickname.isValid(settings.getNickname()));

        settings.setNickname("  테트리스  왕 ");
        assertEquals("테트리스 왕", settings.getNickname());
        assertThrows(IllegalArgumentException.class, () -> settings.setNickname("   "));
        assertThrows(IllegalArgumentException.class, () -> settings.setNickname("가".repeat(13)));
        assertEquals("테트리스 왕", settings.getNickname(), "거부하면 그대로");

        settings.resetDefaults();
        GameSettings next = new GameSettings(new SettingsManager(settingsFile));
        assertEquals(id, next.getProfile().id(), "설정 초기화로 ID가 바뀌지 않는다");
        assertEquals("테트리스 왕", next.getNickname(), "다음 실행에도 닉네임 유지");

        GameSettings other = new GameSettings(new SettingsManager(temp.resolve("sub").resolve("settings.properties")));
        assertNotEquals(id, other.getProfile().id(), "다른 폴더는 다른 프로필");
    }
}
