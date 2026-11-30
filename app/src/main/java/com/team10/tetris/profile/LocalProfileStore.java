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
        } catch (IOException | IllegalArgumentException broken) {
            // 일시적인 잠금·손상 때 임시 프로필로 원본 자산을 덮어쓰지 않는다.
            loadFailure = new IOException("프로필 읽기 실패: 이번 실행에서는 저장하지 않습니다.", broken);
            System.err.println(loadFailure.getMessage());
            return cached = GuestProfile.create();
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

    @Override
    public void save(GuestProfile profile) throws IOException {
        if (loadFailure != null) throw loadFailure;
        Properties properties = new Properties();
        properties.setProperty("id", profile.id());
        properties.setProperty("nickname", profile.nickname());
        properties.setProperty("ownedSkins", String.join(",", profile.ownedSkins().stream().sorted().toList()));
        properties.setProperty("equippedSkin", profile.equippedSkin());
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
        String equipped = properties.getProperty("equippedSkin", GuestProfile.DEFAULT_SKIN).trim();
        if (!owned.contains(equipped)) equipped = GuestProfile.DEFAULT_SKIN;
        int points = 0;
        try { points = Math.max(0, Integer.parseInt(properties.getProperty("points", "0").trim())); }
        catch (NumberFormatException broken) { /* 깨진 값은 0 */ }
        return new GuestProfile(id, nickname, owned, equipped, properties.getProperty("serverToken"), points);
    }

    /** 읽어 온 값이 복구 없이 그대로 쓰였는가(아니면 고친 내용을 파일에도 반영한다). */
    private static boolean matches(Properties properties, GuestProfile profile) {
        return profile.id().equals(properties.getProperty("id", "").trim())
                && profile.nickname().equals(properties.getProperty("nickname", ""))
                && profile.equippedSkin().equals(properties.getProperty("equippedSkin", "").trim())
                && String.join(",", profile.ownedSkins().stream().sorted().toList()).equals(properties.getProperty("ownedSkins", ""))
                && java.util.Objects.equals(profile.serverToken(), properties.getProperty("serverToken"));
    }

    private void write(Properties properties) throws IOException {
        com.team10.tetris.io.AtomicFile.store(file, properties, "Tetris guest profile", true);
    }
}
