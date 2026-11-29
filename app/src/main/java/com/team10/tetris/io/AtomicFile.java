package com.team10.tetris.io;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Properties;

/** 같은 폴더의 임시 파일에 먼저 쓴 뒤 옮겨 덮어쓴다. 쓰다가 실패해도 기존 파일은 그대로 남는다. */
public final class AtomicFile {
    private AtomicFile() { }

    /** 내용을 UTF-8로 쓴다. {@code ownerOnly}면 POSIX에서 본인만 읽고 쓸 수 있게 한다(Windows는 사용자 폴더 권한에 맡긴다). */
    public static void write(Path target, String content, boolean ownerOnly) throws IOException {
        Path file = target.toAbsolutePath();
        Path parent = file.getParent();
        Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, "tmp-", ".tmp");
        try {
            if (ownerOnly) {
                try { Files.setPosixFilePermissions(temporary, PosixFilePermissions.fromString("rw-------")); }
                catch (UnsupportedOperationException | IOException notPosix) { /* Windows */ }
            }
            Files.writeString(temporary, content, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static void write(Path target, String content) throws IOException {
        write(target, content, false);
    }

    /** {@link Properties}를 UTF-8 {@code .properties} 형식으로 쓴다. */
    public static void store(Path target, Properties properties, String comment, boolean ownerOnly) throws IOException {
        StringWriter text = new StringWriter();
        properties.store(text, comment);
        write(target, text.toString(), ownerOnly);
    }
}
