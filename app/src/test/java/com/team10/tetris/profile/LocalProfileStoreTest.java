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

    @Test void malformedFileSurvivesLoadAndEveryLaterSaveInThatRun() throws Exception {
        Path file = temp.resolve("profile.properties");
        String original = "id=" + GuestProfile.create().id()
                + "\npoints=45000\nownedSkins=default,levi\nnickname=" + "\\" + "uZZZZ\n";
        Files.writeString(file, original);
        var store = new LocalProfileStore(file);
        GuestProfile temporary = store.load();
        assertSame(temporary, store.load());
        assertThrows(IOException.class, () -> store.save(temporary));
        assertEquals(original, Files.readString(file));
        var recovered = new GuestProfile(GuestProfile.create().id(), "리바이", Set.of("default", "levi"), "levi", null, 45000);
        Files.delete(file);
        new LocalProfileStore(file).save(recovered);
        assertThrows(IOException.class, () -> store.save(temporary), "읽기 실패한 실행의 저장은 계속 차단");
        assertEquals(recovered, new LocalProfileStore(file).load(), "다음 실행에는 자산을 정상적으로 읽는다");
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
