package com.team10.tetris.server;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** 서버별 게스트 로그인 정보. 비밀 토큰은 공개 프로필·게임 메시지·로그에 넣지 않는다. */
public final class GuestCredentials {
    public record Credential(UUID id, String token) {
        @Override public String toString() { return "Credential[id=" + id + ", token=REDACTED]"; }
    }
    private final Path file;
    public GuestCredentials(Path file) { this.file = file.toAbsolutePath(); }
    public Optional<Credential> load(String server) throws IOException {
        Properties p = read();
        String id = p.getProperty(server + ".id"), token = p.getProperty(server + ".token");
        if (id == null && token == null) return Optional.empty();
        try {
            if (token == null || token.isBlank()) throw new IllegalArgumentException();
            return Optional.of(new Credential(UUID.fromString(id), token));
        } catch (IllegalArgumentException | NullPointerException invalid) { throw new IOException("Invalid guest credential file", invalid); }
    }
    public void save(String server, UUID id, String token) throws IOException {
        Properties p = read();
        p.setProperty(server + ".id", id.toString()); p.setProperty(server + ".token", token);
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "guest-", ".tmp");
        try {
            try { Files.setPosixFilePermissions(temporary, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")); }
            catch (UnsupportedOperationException windows) { /* Windows는 사용자 폴더 권한을 따른다. */ }
            try (OutputStream out = Files.newOutputStream(temporary)) { p.store(out, "Server guest credentials: keep private"); }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
    }
    private Properties read() throws IOException {
        Properties p = new Properties();
        if (Files.exists(file)) try (InputStream in = Files.newInputStream(file)) { p.load(in); }
        return p;
    }
}
