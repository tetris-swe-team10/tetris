package com.team10.tetris.chat;

import java.util.Optional;

/** 보낼 수 있는 이모티콘 6개. 이 목록에 없는 것은 주고받지 않는다. */
public enum ChatEmoji {
    THUMBS_UP("따봉", "👍"),
    BOOM("붐따", "💥"),
    CRY("우는 얼굴", "😭"),
    SMILE("웃는 얼굴", "😄"),
    FIRE("불", "🔥"),
    QUESTION("물음표", "❓");

    private final String label;
    private final String glyph;

    ChatEmoji(String label, String glyph) {
        this.label = label;
        this.glyph = glyph;
    }

    public String label() { return label; }
    public String glyph() { return glyph; }

    public static Optional<ChatEmoji> fromId(String id) {
        for (ChatEmoji emoji : values()) if (emoji.name().equals(id)) return Optional.of(emoji);
        return Optional.empty();
    }
}
