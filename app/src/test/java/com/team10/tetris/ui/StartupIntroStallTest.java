package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class StartupIntroStallTest {
    @Test
    void movingPlaybackIsNeverStalled() {
        var detector = new StartupIntro.StallDetector(4, 8);
        for (int i = 1; i <= 50; i++) assertFalse(detector.tick(i * 500.0, true));
    }

    @Test
    void positionStuckForFourChecksIsStalled() {
        var detector = new StartupIntro.StallDetector(4, 8);
        assertFalse(detector.tick(1000, true));
        assertFalse(detector.tick(1500, true));
        assertFalse(detector.tick(1500, true));
        assertFalse(detector.tick(1500, true));
        assertFalse(detector.tick(1500, true));
        assertTrue(detector.tick(1500, true), "위치가 4번 연속 그대로면 멈춤");
    }

    @Test
    void aResumeInTheMiddleResetsTheCount() {
        var detector = new StartupIntro.StallDetector(4, 8);
        detector.tick(1000, true);
        detector.tick(1000, true);
        detector.tick(1000, true);
        assertFalse(detector.tick(1300, true));
        assertFalse(detector.tick(1300, true));
    }

    @Test
    void neverStartingIsFailedAfterTheStartLimitButAFinishedClipIsNot() {
        var waiting = new StartupIntro.StallDetector(4, 8);
        for (int i = 0; i < 7; i++) assertFalse(waiting.tick(0, false));
        assertTrue(waiting.tick(0, false), "4초 동안 재생이 시작되지 않음");

        var ran = new StartupIntro.StallDetector(4, 8);
        ran.tick(500, true);
        for (int i = 0; i < 20; i++) assertFalse(ran.tick(900, false), "한 번 재생된 뒤 멈춘 상태는 끝 처리가 따로 한다");
    }
}
