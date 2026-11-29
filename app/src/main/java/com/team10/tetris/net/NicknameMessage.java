package com.team10.tetris.net;

import java.util.Objects;

/** 내 닉네임을 상대에게 알린다. 길이·내용 검증은 받는 쪽({@code ChatSession})이 한다. */
public record NicknameMessage(String nickname) implements NetMessage {
    public NicknameMessage {
        Objects.requireNonNull(nickname);
    }
}
