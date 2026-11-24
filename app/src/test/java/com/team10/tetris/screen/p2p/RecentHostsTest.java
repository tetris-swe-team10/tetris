package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 최근 접속 주소 저장소 (P-8, 8-30·8-31). */
class RecentHostsTest {

    @TempDir
    Path dir;

    private Path file() {
        return dir.resolve("nested").resolve("p2p-recent-hosts.txt");
    }

    @Test
    void emptyWhenFileDoesNotExist() {
        assertEquals(List.of(), new RecentHosts(file()).load());
    }

    @Test
    void remembersNewestFirstAndSurvivesRestart() {
        RecentHosts hosts = new RecentHosts(file());
        hosts.remember("192.168.0.10");
        assertEquals(List.of("192.168.0.11", "192.168.0.10"), hosts.remember("192.168.0.11"));

        // 게임을 다시 켠 것처럼 새 저장소로 읽는다.
        assertEquals(List.of("192.168.0.11", "192.168.0.10"), new RecentHosts(file()).load());
    }

    @Test
    void sameHostMovesToFrontWithoutDuplicate() {
        RecentHosts hosts = new RecentHosts(file());
        hosts.remember("10.0.0.1");
        hosts.remember("10.0.0.2");
        assertEquals(List.of("10.0.0.1", "10.0.0.2"), hosts.remember(" 10.0.0.1 "));
    }

    @Test
    void keepsOnlyFiveMostRecent() {
        RecentHosts hosts = new RecentHosts(file());
        for (int i = 1; i <= 7; i++) hosts.remember("10.0.0." + i);
        assertEquals(List.of("10.0.0.7", "10.0.0.6", "10.0.0.5", "10.0.0.4", "10.0.0.3"), hosts.load());
        assertEquals(RecentHosts.MAX, hosts.load().size());
    }

    @Test
    void invalidAddressIsNotRemembered() {
        RecentHosts hosts = new RecentHosts(file());
        hosts.remember("192.168.0.1");
        assertEquals(List.of("192.168.0.1"), hosts.remember("999.1.1.1"));
        assertEquals(List.of("192.168.0.1"), hosts.load());
    }

    @Test
    void brokenLinesAreIgnored() throws Exception {
        Files.createDirectories(file().getParent());
        Files.write(file(), List.of("", "garbage", "192.168.0.5", "192.168.0.5", "  10.0.0.9  ", "1.2.3"),
                StandardCharsets.UTF_8);
        assertEquals(List.of("192.168.0.5", "10.0.0.9"), new RecentHosts(file()).load());
    }

    @Test
    void unreadableOrUnwritableFileDoesNotThrow() throws Exception {
        // 파일 자리에 폴더가 있으면 읽기·쓰기 모두 실패한다.
        Files.createDirectories(file());
        RecentHosts hosts = new RecentHosts(file());
        assertEquals(List.of(), hosts.load());
        assertEquals(List.of("192.168.0.1"), assertDoesNotThrow(() -> hosts.remember("192.168.0.1")));
    }

    @Test
    void notUtf8FileIsIgnored() throws Exception {
        Files.createDirectories(file().getParent());
        Files.write(file(), new byte[] {(byte) 0xFF, (byte) 0xFE, (byte) 0x00, 0x41});
        assertEquals(List.of(), new RecentHosts(file()).load());
    }

    @Test
    void defaultFileIsInTeamFolder() {
        Path path = RecentHosts.defaultFile();
        assertEquals("p2p-recent-hosts.txt", path.getFileName().toString());
        assertEquals(".team10-tetris", path.getParent().getFileName().toString());
    }
}
