package com.team10.tetris.chat;

import java.util.Optional;

/** 보낼 수 있는 이모티콘 6개. 이 목록에 없는 것은 주고받지 않는다. */
public enum ChatEmoji {
    THUMBS_UP("따봉", "👍"),
    THUMBS_DOWN("붐따", "👎"),
    CRY("우는 얼굴", "😭"),
    LAUGH("웃는 얼굴", "😄"),
    FIRE("불", "🔥"),
    QUESTION("물음표", "❓");

    private final String label;
    private final String glyph;

    ChatEmoji(String label, String glyph) {
        this.label = label;
        this.glyph = glyph;
    }

    /** 서버·다른 구현과 맞추는 소문자 이름(thumbs_up · thumbs_down · cry · laugh · fire · question). */
    public String serverId() { return name().toLowerCase(java.util.Locale.ROOT); }

    public String label() { return label; }
    public String glyph() { return glyph; }

    public static Optional<ChatEmoji> fromId(String id) {
        // 공유 이름(소문자 serverId)이 기준이고, 대소문자만 다른 이름도 받아 준다.
        for (ChatEmoji emoji : values()) if (emoji.serverId().equalsIgnoreCase(id)) return Optional.of(emoji);
        return Optional.empty();
    }
}
