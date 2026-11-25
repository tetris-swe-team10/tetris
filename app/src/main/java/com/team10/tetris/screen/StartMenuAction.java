package com.team10.tetris.screen;

/** Declaration order defines the order shown on the start screen. */
public enum StartMenuAction {
    START_GAME("게임 시작"),
    LOCAL_VERSUS("같은 PC 대전"),
    P2P_VERSUS("P2P 대전"),
    OPEN_SHOP("상점"),
    AI_VERSUS("AI 대전"),
    OPEN_SCOREBOARD("스코어보드"),
    OPEN_SETTINGS("설정"),
    EXIT("게임 종료");

    private final String label;

    StartMenuAction(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
