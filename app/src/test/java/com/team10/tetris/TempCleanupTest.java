package com.team10.tetris;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TempCleanupTest {
    @TempDir Path dir;

    private Path file(String name, Duration age) throws Exception {
        Path file = Files.writeString(dir.resolve(name), "x");
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().minus(age)));
        return file;
    }

    @Test
    void onlyOldGameTempFilesAreDeletedAndFreshOrUnrelatedFilesStay() throws Exception {
        Path oldMusic = file("team10-music-123.mp3", Duration.ofDays(2));
        Path oldClip = file("team10-finish-456.mp4", Duration.ofDays(3));
        Path freshMusic = file("team10-music-789.mp3", Duration.ofMinutes(5));
        Path otherOld = file("report.mp3", Duration.ofDays(30));
        Path otherGame = file("team10-other-1.tmp", Duration.ofDays(30));

        assertEquals(2, TempCleanup.clean(dir, Instant.now()));

        assertFalse(Files.exists(oldMusic));
        assertFalse(Files.exists(oldClip));
        assertTrue(Files.exists(freshMusic), "하루 안 된 파일은 다른 실행 중인 게임이 쓸 수 있어 남긴다");
        assertTrue(Files.exists(otherOld), "게임 파일 이름이 아니면 건드리지 않는다");
        assertTrue(Files.exists(otherGame));
    }

    @Test
    void aMissingFolderIsNotAnError() {
        assertEquals(0, TempCleanup.clean(dir.resolve("nope"), Instant.now()));
    }
}
