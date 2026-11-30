package com.team10.tetris.achievement;

import static org.junit.jupiter.api.Assertions.*;

import com.team10.tetris.p2p.P2pMatch.Outcome;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AchievementManagerTest {
    @TempDir Path dir;

    private AchievementManager manager() { return new AchievementManager(dir.resolve("achievements.properties")); }

    @Test void scoreThresholdsUnlockOnceEach() {
        AchievementManager m = manager();
        assertEquals(List.of(), m.recordScore(999));
        assertEquals(List.of(Achievement.SCORE_1000), m.recordScore(1_000));
        assertEquals(List.of(Achievement.SCORE_5000, Achievement.SCORE_20000), m.recordScore(40_000));
        assertEquals(List.of(), m.recordScore(99_999));
    }

    @Test void firstWinUnlocksOnlyOnTheFirstP2pWin() {
        AchievementManager m = manager();
        assertEquals(List.of(), m.recordP2pResult(Outcome.DRAW));
        assertEquals(List.of(), m.recordP2pResult(Outcome.LOSE));
        assertEquals(List.of(Achievement.FIRST_WIN), m.recordP2pResult(Outcome.WIN));
        assertEquals(List.of(), m.recordP2pResult(Outcome.WIN));
    }

    @Test void fiveWinsAreCountedEvenWithLossesInBetween() {
        AchievementManager m = manager();
        for (int i = 0; i < 4; i++) {
            m.recordP2pResult(Outcome.WIN);
            m.recordP2pResult(Outcome.LOSE);
        }
        assertFalse(m.isUnlocked(Achievement.WINS_5));
        assertEquals(List.of(Achievement.WINS_5), m.recordP2pResult(Outcome.WIN));
        assertEquals(5, m.wins());
    }

    @Test void streakNeedsFiveInARowAndIsBrokenByLossOrDraw() {
        AchievementManager m = manager();
        for (int i = 0; i < 4; i++) m.recordP2pResult(Outcome.WIN);
        assertEquals(4, m.streak());
        m.recordP2pResult(Outcome.DRAW);
        assertEquals(0, m.streak());
        for (int i = 0; i < 4; i++) m.recordP2pResult(Outcome.WIN);
        m.recordP2pResult(Outcome.LOSE);
        assertEquals(0, m.streak());
        assertFalse(m.isUnlocked(Achievement.STREAK_5));
        for (int i = 0; i < 4; i++) m.recordP2pResult(Outcome.WIN);
        assertEquals(List.of(Achievement.STREAK_5), m.recordP2pResult(Outcome.WIN));
    }

    @Test void aDisconnectChangesNothing() {
        AchievementManager m = manager();
        for (int i = 0; i < 3; i++) m.recordP2pResult(Outcome.WIN);
        assertEquals(List.of(), m.recordP2pResult(Outcome.DISCONNECTED));
        assertEquals(3, m.wins());
        assertEquals(3, m.streak());
    }

    @Test void progressSurvivesRestartAndDoesNotUnlockTwice() {
        AchievementManager first = manager();
        first.recordScore(1_500);
        for (int i = 0; i < 3; i++) first.recordP2pResult(Outcome.WIN);
        AchievementManager second = manager();
        assertTrue(second.isUnlocked(Achievement.SCORE_1000));
        assertTrue(second.isUnlocked(Achievement.FIRST_WIN));
        assertEquals(3, second.wins());
        assertEquals(3, second.streak());
        assertEquals(List.of(), second.recordScore(1_500));
        assertEquals(List.of(), second.recordP2pResult(Outcome.WIN));
    }

    @Test void oldPerSideWinCountsFromLocalPlayAreIgnored() throws IOException {
        Path file = dir.resolve("achievements.properties");
        Files.writeString(file, "unlocked=FIRST_WIN\nwins.PLAYER1=4\nstreak.PLAYER1=4\n");
        AchievementManager m = new AchievementManager(file);
        assertEquals(0, m.wins(), "같은 PC 대전으로 쌓은 승수는 세지 않는다");
        assertEquals(0, m.streak());
        assertTrue(m.isUnlocked(Achievement.FIRST_WIN), "이미 달성한 도전과제는 그대로");
    }

    @Test void brokenFileStartsOverAndIsReplacedOnNextSave() throws IOException {
        Path file = dir.resolve("achievements.properties");
        Files.writeString(file, "unlocked=NOPE,FIRST_WIN\nwins=abc\nstreak=-4\n");
        AchievementManager m = new AchievementManager(file);
        assertTrue(m.isUnlocked(Achievement.FIRST_WIN));
        assertEquals(0, m.wins());
        assertEquals(0, m.streak());
        m.recordScore(1_000);
        assertTrue(new AchievementManager(file).isUnlocked(Achievement.SCORE_1000));
    }

    /** 깨진 파일은 원본을 백업한 뒤 새로 센다. 예전에는 다음 저장 때 업적·승수가 빈 값으로 덮어써졌다. */
    @Test
    void brokenFileIsBackedUpBeforeItIsReplaced(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        java.nio.file.Path file = dir.resolve("achievements.properties");
        String original = "unlocked=FIRST_WIN\nwins=4\nbroken=\\uZZZZ\n";
        java.nio.file.Files.writeString(file, original);
        new AchievementManager(file).recordP2pResult(com.team10.tetris.p2p.P2pMatch.Outcome.WIN);
        try (var files = java.nio.file.Files.list(dir)) {
            var backups = files.filter(p -> p.getFileName().toString().startsWith("achievements.properties.broken-")).toList();
            assertEquals(1, backups.size(), "깨진 원본을 백업한다");
            assertEquals(original, java.nio.file.Files.readString(backups.get(0)));
        }
    }
}
