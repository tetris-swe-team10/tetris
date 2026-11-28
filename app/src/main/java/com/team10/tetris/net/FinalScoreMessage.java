package com.team10.tetris.net;

/** 클라이언트의 제한시간 종료 시 확정된 점수. 주기적 보드 갱신과 구분한다. */
public record FinalScoreMessage(int score) implements NetMessage {
    public FinalScoreMessage {
        if (score < 0) throw new IllegalArgumentException("Negative final score");
    }
}
