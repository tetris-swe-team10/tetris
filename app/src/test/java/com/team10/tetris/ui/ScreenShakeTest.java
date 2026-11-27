package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ScreenShakeTest {
    private static double peak(ScreenShake shake, int totalMs) {
        double max = 0;
        for (int t = 0; t < totalMs; t++) { shake.advance(1); max = Math.max(max, Math.abs(shake.offsetY())); }
        return max;
    }

    @Test void idleShakeHasNoOffset() {
        ScreenShake shake = new ScreenShake();
        assertFalse(shake.active());
        assertEquals(0, shake.offsetY());
    }

    @Test void shakesUpAndDownWithinTheAmplitudeThenStops() {
        ScreenShake shake = new ScreenShake();
        shake.start(ScreenShake.LAND_PX, ScreenShake.LAND_MS);
        boolean up = false, down = false;
        for (int t = 0; t < ScreenShake.LAND_MS; t++) {
            shake.advance(1);
            up |= shake.offsetY() < 0; down |= shake.offsetY() > 0;
            assertTrue(Math.abs(shake.offsetY()) <= ScreenShake.LAND_PX);
        }
        assertTrue(up && down, "위아래로 모두 움직인다");
        assertFalse(shake.active());
        assertEquals(0, shake.offsetY());
    }

    @Test void tetrisShakeIsBiggerAndLongerThanAnOrdinaryClear() {
        ScreenShake clear = new ScreenShake(), tetris = new ScreenShake();
        clear.start(ScreenShake.CLEAR_PX, ScreenShake.CLEAR_MS);
        tetris.start(ScreenShake.TETRIS_PX, ScreenShake.TETRIS_MS);
        assertTrue(peak(tetris, ScreenShake.TETRIS_MS) > 2 * peak(clear, ScreenShake.CLEAR_MS) - 1);
        assertTrue(ScreenShake.TETRIS_MS > ScreenShake.CLEAR_MS);
    }

    @Test void clearShakeIsStrongerThanLandingShake() {
        ScreenShake landing = new ScreenShake(), clear = new ScreenShake();
        landing.start(ScreenShake.LAND_PX, ScreenShake.LAND_MS);
        clear.start(ScreenShake.CLEAR_PX, ScreenShake.CLEAR_MS);
        assertTrue(peak(clear, ScreenShake.CLEAR_MS) > 2 * peak(landing, ScreenShake.LAND_MS));
    }

    @Test void weakShakeDoesNotReplaceAStrongOneInProgress() {
        ScreenShake shake = new ScreenShake();
        shake.start(ScreenShake.CLEAR_PX, ScreenShake.CLEAR_MS);
        shake.advance(20);
        shake.start(ScreenShake.LAND_PX, ScreenShake.LAND_MS);
        assertTrue(peak(shake, ScreenShake.CLEAR_MS) > ScreenShake.LAND_PX);
    }

    @Test void glowFadesFromPeakToZero() {
        GlowPulse glow = new GlowPulse();
        assertFalse(glow.active());
        glow.start();
        assertEquals(GlowPulse.PEAK, glow.level(), 1e-9);
        glow.advance(GlowPulse.DURATION_MS / 2);
        assertEquals(GlowPulse.PEAK / 2, glow.level(), 0.02);
        glow.advance(GlowPulse.DURATION_MS);
        assertFalse(glow.active());
        assertEquals(0, glow.level());
    }
}
