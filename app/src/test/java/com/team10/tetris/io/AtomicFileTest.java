package com.team10.tetris.io;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AtomicFileTest {
    @TempDir Path temp;

    @Test void brokenBackupsAreUniqueAndKeepTheOriginalBytes() throws Exception {
        Path file = temp.resolve("profile.properties");
        byte[] original = {0, 1, 2, (byte) 255};
        Files.write(file, original);
        Path first = AtomicFile.backupBroken(file), second = AtomicFile.backupBroken(file);
        assertNotEquals(first, second);
        assertArrayEquals(original, Files.readAllBytes(first));
        assertArrayEquals(original, Files.readAllBytes(second));
        assertArrayEquals(original, Files.readAllBytes(file));
    }

    @Test void failedBackupLeavesNoEmptyBackupFile() throws Exception {
        assertThrows(java.io.IOException.class, () -> AtomicFile.backupBroken(temp.resolve("missing.properties")));
        try (var files = Files.list(temp)) { assertEquals(0, files.count()); }
    }

    @Test
    void writesCreatesFoldersOverwritesAndLeavesNoTemporaryFile() throws Exception {
        Path file = temp.resolve("a").resolve("b.txt");
        AtomicFile.write(file, "첫 번째");
        assertEquals("첫 번째", Files.readString(file, StandardCharsets.UTF_8));
        AtomicFile.write(file, "두 번째");
        assertEquals("두 번째", Files.readString(file, StandardCharsets.UTF_8));
        try (Stream<Path> files = Files.list(file.getParent())) {
            assertEquals(1, files.count(), "임시 파일이 남지 않는다");
        }
    }

    @Test
    void storesPropertiesThatReadBackTheSame() throws Exception {
        Path file = temp.resolve("p.properties");
        Properties out = new Properties();
        out.setProperty("name", "리바이");
        out.setProperty("key.LEFT", "A");
        AtomicFile.store(file, out, "test", true);
        Properties in = new Properties();
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { in.load(reader); }
        assertEquals(out, in);
    }

    @Test
    void aFailedWriteKeepsTheOldFileAndRemovesTheTemporaryFile() throws Exception {
        Path file = temp.resolve("keep.txt");
        AtomicFile.write(file, "그대로");
        Path blocked = temp.resolve("dir");
        Files.createDirectory(blocked);
        Files.writeString(blocked.resolve("inside"), "x");
        assertThrows(java.io.IOException.class, () -> AtomicFile.write(blocked, "덮어쓰기 실패"));
        assertEquals("그대로", Files.readString(file, StandardCharsets.UTF_8));
        try (Stream<Path> files = Files.list(temp)) {
            assertTrue(files.noneMatch(path -> path.getFileName().toString().endsWith(".tmp")), "임시 파일이 남지 않는다");
        }
    }
}
