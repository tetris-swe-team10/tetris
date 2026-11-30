package com.team10.tetris.profile;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalProfileStoreTest {
    @TempDir Path temp;

    @Test void malformedFileIsBackedUpAndRecoveredProfileCanBeSavedAcrossRestarts() throws Exception {
        Path file = temp.resolve("profile.properties");
        String original = "id=" + GuestProfile.create().id()
                + "\npoints=45000\nownedSkins=default,levi\nnickname=" + "\\" + "uZZZZ\n";
        Files.writeString(file, original);
        var store = new LocalProfileStore(file);
        GuestProfile fresh = store.load();
        assertSame(fresh, store.load());
        java.util.List<Path> backups;
        try (var files = Files.list(temp)) {
            backups = files.filter(p -> p.getFileName().toString().startsWith("profile.properties.broken-")).toList();
        }
        assertEquals(1, backups.size());
        assertEquals(original, Files.readString(backups.getFirst()), "손상 원본은 별도 파일로 남긴다");
        var recovered = new GuestProfile(fresh.id(), "리바이", Set.of("default", "levi"), "default", "levi", null, 45000);
        assertDoesNotThrow(() -> store.save(recovered));
        assertEquals(recovered, new LocalProfileStore(file).load(), "복구 후 변경은 다음 실행에도 유지");
        assertEquals(original, Files.readString(backups.getFirst()), "새 프로필 저장으로 백업을 덮어쓰지 않는다");
    }

    @Test void readIoFailureAlsoDisablesWrites() throws Exception {
        Path file = Files.createDirectory(temp.resolve("profile.properties"));
        var store = new LocalProfileStore(file);
        GuestProfile temporary = store.load();
        Files.delete(file);
        assertThrows(IOException.class, () -> store.save(temporary));
        assertFalse(Files.exists(file), "잠금이 풀려도 빈 프로필을 뒤늦게 저장하지 않는다");
    }
}
