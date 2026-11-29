package com.team10.tetris.net;

import java.util.Objects;

import com.team10.tetris.game.versus.VersusResult;

/**
 * 서버가 판정한 P2P 대전 결과를 클라이언트에 알린다. 승자는 {@code PLAYER1}=서버, {@code PLAYER2}=클라이언트, 무승부면 null.
 */
public record MatchResultMessage(VersusResult result) implements NetMessage {
    public MatchResultMessage {
        Objects.requireNonNull(result);
    }
}
