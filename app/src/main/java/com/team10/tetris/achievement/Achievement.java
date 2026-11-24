package com.team10.tetris.achievement;

/** 달성하면 오른쪽 아래에 알림이 뜨는 도전과제. 점수형은 requiredScore가 0보다 크다. */
public enum Achievement {
    SCORE_3000("점수 3,000", "한 판에서 3,000점을 넘겼어요", 3_000),
    SCORE_10000("점수 10,000", "한 판에서 10,000점을 넘겼어요", 10_000),
    SCORE_30000("점수 30,000", "한 판에서 30,000점을 넘겼어요", 30_000),
    FIRST_WIN("첫 승리", "대전에서 처음으로 이겼어요", 0),
    WINS_5("5승", "대전에서 5번 이겼어요", 0),
    STREAK_5("5연승", "대전에서 5번 연속으로 이겼어요", 0);

    private final String title;
    private final String description;
    private final int requiredScore;

    Achievement(String title, String description, int requiredScore) {
        this.title = title;
        this.description = description;
        this.requiredScore = requiredScore;
    }

    public String title() { return title; }
    public String description() { return description; }
    public int requiredScore() { return requiredScore; }
}
