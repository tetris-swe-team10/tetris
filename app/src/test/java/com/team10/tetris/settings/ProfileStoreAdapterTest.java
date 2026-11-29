package com.team10.tetris.settings;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.team10.tetris.profile.GuestProfile;
import com.team10.tetris.profile.ProfileStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 서버 연결부가 설정·상점과 같은 프로필 캐시를 읽고 쓰는 어댑터. */
class ProfileStoreAdapterTest {
    @TempDir Path temp;

    @Test
    void adapterReadsAndWritesTheSameCacheTheSettingsScreensSee() throws Exception {
        GameSettings settings = new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
        ProfileStore store = settings.profileStore();
        assertSame(settings.getProfile(), store.load(), "load는 설정이 보는 캐시를 그대로 돌려준다");

        GuestProfile fromServer = settings.getProfile().withNickname("서버값").withServerToken("tok-1");
        store.save(fromServer);
        assertEquals("서버값", settings.getNickname(), "저장 성공 뒤 화면이 쓰는 캐시가 바뀐다");
        assertEquals("tok-1", settings.getProfile().serverToken());
        assertEquals(fromServer, new GameSettings(new SettingsManager(temp.resolve("settings.properties"))).getProfile(),
                "재실행해도 파일에서 같은 값");
    }

    @Test
    void aFailedSaveIsReportedAndLeavesTheCacheAndFileUntouched() throws Exception {
        Path blocker = Files.writeString(temp.resolve("blocker"), "일반 파일이라 폴더를 만들 수 없다");
        GameSettings settings = new GameSettings(new SettingsManager(blocker.resolve("settings.properties")));
        GuestProfile before = settings.getProfile(); // 처음 만들기는 저장 실패를 로그로만 남기고 계속한다
        assertThrows(IOException.class, () -> settings.saveProfile(before.withNickname("저장실패")));
        assertEquals(before, settings.getProfile(), "저장에 실패하면 캐시를 바꾸지 않는다");
        assertThrows(IOException.class, () -> settings.profileStore().save(before.withNickname("저장실패")));
        assertEquals(before.nickname(), settings.getNickname());
    }
}
