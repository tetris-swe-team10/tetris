package com.team10.tetris.net;

import java.util.Objects;

/** 미리 정해 둔 이모티콘 하나. 그림이나 파일은 보내지 않고 이름(id)만 보낸다. 모르는 id는 받는 쪽이 버린다. */
public record EmojiMessage(String id) implements NetMessage {
    public EmojiMessage {
        Objects.requireNonNull(id);
    }
}
