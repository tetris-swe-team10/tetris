package com.team10.tetris.chat;

import java.util.List;

import com.team10.tetris.chat.ChatSession.Result;

/** {@link ChatPanel}이 보여 주고 보내는 채팅 한 곳. 2인 P2P({@link ChatSession})와 다인 방이 같은 화면 조각을 쓴다. */
public interface ChatFeed {
    /** 화면에 그릴 한 줄. 글이면 text, 이모티콘이면 emoji가 채워진다. */
    record Line(boolean mine, String who, String text, ChatEmoji emoji, long atMs) {
        public boolean isEmoji() { return emoji != null; }
    }

    /** 오래된 것부터. */
    List<Line> lines();

    Result sendText(String raw);

    Result sendEmoji(ChatEmoji emoji);

    boolean isMuted();

    void setMuted(boolean muted);

    /** 이 채팅이 쓰는 현재 시각(ms). {@link Line#atMs}와 같은 시계다. */
    long nowMs();

    void addOnUpdate(Runnable listener);

    void removeOnUpdate(Runnable listener);
}
