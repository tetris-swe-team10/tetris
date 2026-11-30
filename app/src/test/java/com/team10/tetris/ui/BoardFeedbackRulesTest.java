package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class BoardFeedbackRulesTest {
    @Test void landingStrengthAndDurationFollowTheNumberOfRows() {
        int[] rows = {0, 1, 3, 4, 5};
        double[] strength = {ScreenShake.LAND_PX, ScreenShake.CLEAR_PX, ScreenShake.CLEAR_PX,
                ScreenShake.TETRIS_PX, ScreenShake.TETRIS_PX};
        int[] duration = {ScreenShake.LAND_MS, ScreenShake.CLEAR_MS, ScreenShake.CLEAR_MS,
                ScreenShake.TETRIS_MS, ScreenShake.TETRIS_MS};
        for (int i = 0; i < rows.length; i++) {
            var shake = new ScreenShake();
            shake.startForLanding(rows[i]);
            shake.advance(10);
            assertEquals(strength[i] * (1 - 10.0 / duration[i]) * Math.sin(2 * Math.PI * 16 * .01), shake.offsetY(), 1e-9);
            shake.advance(duration[i] - 11);
            assertTrue(shake.active());
            shake.advance(1);
            assertFalse(shake.active());
        }
    }

    @Test void clearingGlowStartsOnlyForClearedRowsAndLastsLongerForTetris() {
        var glow = new GlowPulse();
        glow.startForCleared(0);
        assertFalse(glow.active());
        glow.startForCleared(1);
        assertEquals(GlowPulse.PEAK, glow.level());
        glow.advance(GlowPulse.DURATION_MS);
        assertFalse(glow.active());
        glow.startForCleared(4);
        assertEquals(GlowPulse.TETRIS_PEAK, glow.level());
        glow.advance(GlowPulse.TETRIS_DURATION_MS - 1);
        assertTrue(glow.active());
        glow.advance(1);
        assertFalse(glow.active());
    }
}
