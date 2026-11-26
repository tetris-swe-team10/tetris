package com.team10.tetris.ui;

/** 색맹 모드에서 블록을 색 없이도 구분하기 위한 무늬. */
public enum BlockPattern {
    NONE,
    HORIZONTAL_LINES,
    DOTS,
    GRID,
    DIAGONAL_RIGHT,
    DIAGONAL_LEFT,
    VERTICAL_LINES,
    CROSS_DIAGONAL,
    /** V12 돌 벽돌 질감(색맹 모드가 아닌 일반 블록). {@link BrickTexture}로 그린다. */
    STONE
}
