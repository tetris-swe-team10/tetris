package com.team10.tetris.screen.p2p;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * P2P 최근 접속 서버 주소 저장소. (역할 B, P-8)
 *
 * <p>클라이언트가 접속에 성공한 주소만 최근 {@link #MAX}개까지 최신순으로 저장한다. 같은 주소는 맨 앞으로 옮긴다.
 * 파일은 한 줄에 주소 하나인 UTF-8 텍스트이며, 점수·2인 키 파일과 같은 폴더에 따로 둔다.
 * 파일이 없거나 읽을 수 없거나 형식이 틀린 줄은 무시한다. 저장에 실패해도 예외를 던지지 않는다(접속은 계속).
 */
public final class RecentHosts {

    /** 저장하는 최대 개수. */
    public static final int MAX = 5;

    private final Path file;

    public RecentHosts(Path file) {
        this.file = Objects.requireNonNull(file);
    }

    /** 기본 위치: {@code 사용자 홈/.team10-tetris/p2p-recent-hosts.txt} */
    public static Path defaultFile() {
        return Path.of(System.getProperty("user.home"), ".team10-tetris", "p2p-recent-hosts.txt");
    }

    /** 저장된 주소, 최신순. 읽을 수 없으면 빈 목록. */
    public List<String> load() {
        if (!Files.isRegularFile(file)) return List.of();
        try {
            List<String> hosts = new ArrayList<>();
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String host = P2pConnectFlow.normalizeHost(line);
                if (host != null && !hosts.contains(host)) hosts.add(host);
                if (hosts.size() == MAX) break;
            }
            return List.copyOf(hosts);
        } catch (IOException | UncheckedIOException e) {
            return List.of();
        }
    }

    /**
     * 접속에 성공한 주소를 맨 앞에 저장하고 새 목록을 돌려준다. 형식이 틀린 주소는 무시한다.
     * 파일에 쓰지 못해도 새 목록은 돌려준다.
     */
    public List<String> remember(String host) {
        String normalized = P2pConnectFlow.normalizeHost(host);
        if (normalized == null) return load();
        List<String> hosts = new ArrayList<>(load());
        hosts.remove(normalized);
        hosts.add(0, normalized);
        if (hosts.size() > MAX) hosts.subList(MAX, hosts.size()).clear();
        try {
            Path parent = file.getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.write(file, hosts, StandardCharsets.UTF_8);
        } catch (IOException | UncheckedIOException e) {
            // 저장 실패는 접속을 막지 않는다. 다음 실행에서 목록이 비어 보일 뿐이다.
        }
        return List.copyOf(hosts);
    }
}
