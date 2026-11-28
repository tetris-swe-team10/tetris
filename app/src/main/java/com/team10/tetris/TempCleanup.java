package com.team10.tetris;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

/**
 * 음악·영상을 재생하려고 임시 폴더에 푼 파일은 정상 종료 때만 지워진다(deleteOnExit). 강제 종료나 충돌이 나면 남으므로
 * 시작할 때 오래된 것만 치운다. 다른 실행 중인 게임의 파일을 지우지 않도록 하루 넘은 것만 지우고, 지우지 못해도 넘어간다.
 */
final class TempCleanup {
    static final Duration MAX_AGE = Duration.ofDays(1);
    private static final String[] PATTERNS = {"team10-music-*.mp3", "team10-finish-*.mp4"};

    private TempCleanup() { }

    /** 기본 임시 폴더의 오래된 파일을 치운다. 지운 개수를 돌려준다. */
    static int run() {
        return clean(Path.of(System.getProperty("java.io.tmpdir")), Instant.now());
    }

    static int clean(Path dir, Instant now) {
        int deleted = 0;
        for (String pattern : PATTERNS) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, pattern)) {
                for (Path file : files) {
                    try {
                        if (Files.isRegularFile(file) && Files.getLastModifiedTime(file).toInstant().isBefore(now.minus(MAX_AGE))) {
                            Files.delete(file);
                            deleted++;
                        }
                    } catch (IOException inUse) {
                        // 아직 열려 있는 파일은 다음에 치운다.
                    }
                }
            } catch (IOException unreadable) {
                // 임시 폴더를 못 읽으면 건너뛴다.
            }
        }
        return deleted;
    }
}
