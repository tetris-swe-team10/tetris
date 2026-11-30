package com.team10.tetris.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortraitWindowSizeTest {
    @Test
    void fitsShortWorkAreaIncludingWindowFrame() {
        assertFits(1600, 500, 460);
    }

    @Test
    void fitsNarrowWorkAreaIncludingWindowFrame() {
        assertFits(320, 900, 427.5);
    }

    @Test
    void capsHeightOnLargeMonitor() {
        assertFits(1920, 2160, 1200);
    }

    private void assertFits(double width, double height, double expectedHeight) {
        double sceneHeight = com.team10.tetris.ui.AppWindow.fitPortraitSceneHeight(width, height, 16, 40);
        assertEquals(expectedHeight, sceneHeight, 0.001);
        assertTrue(sceneHeight + 40 <= height);
        assertTrue(sceneHeight * 640 / 900 + 16 <= width);
    }
}
