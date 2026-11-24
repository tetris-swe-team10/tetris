package com.team10.tetris.achievement;

import static org.junit.jupiter.api.Assertions.*;

import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.game.versus.VersusResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AchievementManagerTest {
    @TempDir Path dir;

    private AchievementManager manager() { return new AchievementManager(dir.resolve("achievements.properties")); }
    private static VersusResult win(PlayerSide side) { return new VersusResult(side, VersusResult.Reason.TOPPED_OUT); }
    private static VersusResult draw() { return new VersusResult(null, VersusResult.Reason.TIME_UP); }

    @Test void scoreThresholdsUnlockOnceEach() {
        AchievementManager m = manager();
        assertEquals(List.of(), m.recordScore(2_999));
        assertEquals(List.of(Achievement.SCORE_3000), m.recordScore(3_000));
        assertEquals(List.of(Achievement.SCORE_10000, Achievement.SCORE_30000), m.recordScore(40_000));
        assertEquals(List.of(), m.recordScore(99_999));
    }

    @Test void firstWinUnlocksOnlyOnTheFirstWin() {
        AchievementManager m = manager();
        assertEquals(List.of(), m.recordVersusResult(draw()));
        assertEquals(List.of(Achievement.FIRST_WIN), m.recordVersusResult(win(PlayerSide.PLAYER1)));
        assertEquals(List.of(), m.recordVersusResult(win(PlayerSide.PLAYER2)));
    }

    @Test void fiveWinsAreCountedPerSideEvenWithLossesInBetween() {
        AchievementManager m = manager();
        for (int i = 0; i < 4; i++) {
            m.recordVersusResult(win(PlayerSide.PLAYER1));
            m.recordVersusResult(win(PlayerSide.PLAYER2)); // 서로 번갈아 이겨도 각자의 승수는 그대로 쌓인다
        }
        assertFalse(m.isUnlocked(Achievement.WINS_5));
        assertEquals(List.of(Achievement.WINS_5), m.recordVersusResult(win(PlayerSide.PLAYER1)));
        assertEquals(5, m.wins(PlayerSide.PLAYER1));
        assertEquals(4, m.wins(PlayerSide.PLAYER2));
    }

    @Test void streakNeedsFiveInARowAndIsBrokenByLossOrDraw() {
        AchievementManager m = manager();
        for (int i = 0; i < 4; i++) m.recordVersusResult(win(PlayerSide.PLAYER1));
        assertEquals(4, m.streak(PlayerSide.PLAYER1));
        m.recordVersusResult(draw());
        assertEquals(0, m.streak(PlayerSide.PLAYER1));
        for (int i = 0; i < 4; i++) m.recordVersusResult(win(PlayerSide.PLAYER1));
        m.recordVersusResult(win(PlayerSide.PLAYER2));
        assertEquals(0, m.streak(PlayerSide.PLAYER1));
        assertFalse(m.isUnlocked(Achievement.STREAK_5));
        for (int i = 0; i < 4; i++) m.recordVersusResult(win(PlayerSide.PLAYER1));
        assertEquals(List.of(Achievement.STREAK_5), m.recordVersusResult(win(PlayerSide.PLAYER1)));
    }

    @Test void progressSurvivesRestartAndDoesNotUnlockTwice() {
        AchievementManager first = manager();
        first.recordScore(5_000);
        for (int i = 0; i < 3; i++) first.recordVersusResult(win(PlayerSide.PLAYER2));
        AchievementManager second = manager();
        assertTrue(second.isUnlocked(Achievement.SCORE_3000));
        assertTrue(second.isUnlocked(Achievement.FIRST_WIN));
        assertEquals(3, second.wins(PlayerSide.PLAYER2));
        assertEquals(3, second.streak(PlayerSide.PLAYER2));
        assertEquals(List.of(), second.recordScore(5_000));
        assertEquals(List.of(), second.recordVersusResult(win(PlayerSide.PLAYER2)));
    }

    @Test void brokenFileStartsOverAndIsReplacedOnNextSave() throws IOException {
        Path file = dir.resolve("achievements.properties");
        Files.writeString(file, "unlocked=NOPE,FIRST_WIN\nwins.PLAYER1=abc\nstreak.PLAYER1=-4\n");
        AchievementManager m = new AchievementManager(file);
        assertTrue(m.isUnlocked(Achievement.FIRST_WIN));
        assertEquals(0, m.wins(PlayerSide.PLAYER1));
        assertEquals(0, m.streak(PlayerSide.PLAYER1));
        m.recordScore(3_000);
        assertTrue(new AchievementManager(file).isUnlocked(Achievement.SCORE_3000));
    }
}
