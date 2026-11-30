package com.team10.tetris.profile;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

import com.team10.tetris.shop.SkinCatalog;

/**
 * 프로필을 {@code ~/.team10-tetris/profile.properties}(설정 파일과 같은 폴더)에 저장한다.
 * 값이 깨졌으면 키마다 따로 복구한다: 올바른 id는 그대로 두고 틀린 닉네임만 기본 이름으로 바꾸는 식이다.
 * id가 깨졌을 때만 새 id를 만든다(그러면 보유 스킨 등은 서버 복구 전까지 잃을 수 있다).
 */
public final class LocalProfileStore implements ProfileStore {
    private final Path file;
    private GuestProfile cached;
    private IOException loadFailure;

    public LocalProfileStore(Path file) {
        this.file = file;
    }

    @Override
    public GuestProfile load() {
        if (cached != null) return cached;
        Properties properties = new Properties();
        boolean existed = true;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (java.nio.file.NoSuchFileException missing) {
            existed = false;
        } catch (IllegalArgumentException broken) {
            try {
                com.team10.tetris.io.AtomicFile.backupBroken(file);
                properties = new Properties();
            } catch (IOException backupFailure) {
                return unavailable(backupFailure);
            }
        } catch (IOException failure) {
            return unavailable(failure);
        }
        GuestProfile loaded = parse(properties);
        boolean repaired = !existed || !matches(properties, loaded);
        cached = loaded;
        if (repaired) {
            try { save(loaded); }
            catch (IOException failure) { System.err.println("프로필을 저장하지 못했습니다: " + failure.getMessage()); }
        }
        return cached;
    }

    private GuestProfile unavailable(IOException cause) {
        loadFailure = new IOException("프로필 읽기·백업 실패: 이번 실행에서는 저장하지 않습니다.", cause);
        System.err.println(loadFailure.getMessage());
        return cached = GuestProfile.create();
    }

    @Override
    public void save(GuestProfile profile) throws IOException {
        if (loadFailure != null) throw loadFailure;
        Properties properties = new Properties();
        properties.setProperty("id", profile.id());
        properties.setProperty("nickname", profile.nickname());
        properties.setProperty("ownedSkins", String.join(",", profile.ownedSkins().stream().sorted().toList()));
        properties.setProperty("equippedBackground", profile.equippedBackground());
        properties.setProperty("equippedCharacter", profile.equippedCharacter());
        properties.setProperty("points", Integer.toString(profile.points()));
        if (profile.serverToken() != null) properties.setProperty("serverToken", profile.serverToken());
        write(properties);
        cached = profile;
    }

    private static GuestProfile parse(Properties properties) {
        String id = properties.getProperty("id", "").trim();
        try { UUID.fromString(id); } catch (IllegalArgumentException broken) { id = UUID.randomUUID().toString(); }
        String nickname = properties.getProperty("nickname", "");
        if (!Nickname.isValid(nickname)) nickname = Nickname.defaultFor(id);
        Set<String> owned = new HashSet<>(Set.of(GuestProfile.DEFAULT_SKIN));
        Arrays.stream(properties.getProperty("ownedSkins", "").split(",")).map(String::trim)
                .filter(name -> !name.isEmpty()).forEach(owned::add);
        // 이전 저장 파일의 장착 값은 상품 종류에 해당하는 칸으로 옮긴다.
        String legacy = properties.getProperty("equippedSkin", GuestProfile.DEFAULT_SKIN);
        String background = ownedEquipment(owned, properties.getProperty("equippedBackground", legacy), false);
        String character = ownedEquipment(owned, properties.getProperty("equippedCharacter", legacy), true);
        int points = 0;
        try { points = Math.max(0, Integer.parseInt(properties.getProperty("points", "0").trim())); }
        catch (NumberFormatException broken) { /* 깨진 값은 0 */ }
        return new GuestProfile(id, nickname, owned, background, character, properties.getProperty("serverToken"), points);
    }

    private static String ownedEquipment(Set<String> owned, String stored, boolean character) {
        return SkinCatalog.find(stored.trim()).filter(skin -> owned.contains(skin.id()))
                .filter(skin -> (skin.characterImage() != null) == character)
                .orElse(SkinCatalog.DEFAULT).id();
    }

    /** 읽어 온 값이 복구 없이 그대로 쓰였는가(아니면 고친 내용을 파일에도 반영한다). */
    private static boolean matches(Properties properties, GuestProfile profile) {
        return profile.id().equals(properties.getProperty("id", "").trim())
                && profile.nickname().equals(properties.getProperty("nickname", ""))
                && profile.equippedBackground().equals(properties.getProperty("equippedBackground", "").trim())
                && profile.equippedCharacter().equals(properties.getProperty("equippedCharacter", "").trim())
                && String.join(",", profile.ownedSkins().stream().sorted().toList()).equals(properties.getProperty("ownedSkins", ""))
                && java.util.Objects.equals(profile.serverToken(), properties.getProperty("serverToken"));
    }

    private void write(Properties properties) throws IOException {
        com.team10.tetris.io.AtomicFile.store(file, properties, "Tetris guest profile", true);
    }
}
