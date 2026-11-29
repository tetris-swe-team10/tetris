package com.team10.tetris.net;

import java.util.Objects;

/** 상대에게 보내는 채팅 글. 길이·내용 검증은 받는 쪽({@code ChatSession})이 한다. */
public record ChatMessage(String text) implements NetMessage {
    public ChatMessage {
        Objects.requireNonNull(text);
    }
}
