package com.team10.tetris.multi;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.chat.ChatEmoji;
import com.team10.tetris.chat.ChatFeed;
import com.team10.tetris.chat.ChatSession;
import com.team10.tetris.chat.ChatSession.Result;
import com.team10.tetris.net.ConnectionState;

/**
 * 다인 방 채팅({@link RoomChatSession})을 2인 채팅과 같은 화면 조각({@code ChatPanel})에 연결한다.
 * 길이·빈 글·연결 끊김·1초 제한은 보내기 전에 여기서 먼저 확인해 화면에 바로 알려 주고, 서버도 같은 규칙으로 한 번 더 막는다.
 */
public final class RoomChatFeed implements ChatFeed {
    private final RoomChatSession session;
    private long lastSentMs = Long.MIN_VALUE;

    public RoomChatFeed(RoomChatSession session) {
        this.session = Objects.requireNonNull(session);
    }

    @Override
    public List<Line> lines() {
        List<RoomChat.Event> events = session.entries();
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < events.size(); i++) {
            RoomChat.Event event = events.get(i);
            ChatEmoji emoji = event.emoji() == null ? null : ChatEmoji.fromId(event.emoji()).orElse(null);
            if (event.text() == null && emoji == null) continue;
            lines.add(new Line(event.senderId() == session.myId(), event.nickname(), event.text(), emoji,
                    session.receivedAtMs(i)));
        }
        return lines;
    }

    @Override
    public Result sendText(String raw) {
        StringBuilder clean = new StringBuilder();
        for (char c : raw.toCharArray()) if (!Character.isISOControl(c)) clean.append(c);
        String text = clean.toString().strip();
        if (text.isEmpty()) return Result.EMPTY;
        if (text.length() > ChatSession.MAX_TEXT) return Result.TOO_LONG;
        Result blocked = blocked();
        if (blocked != null) return blocked;
        session.sendText(text);
        return Result.SENT;
    }

    @Override
    public Result sendEmoji(ChatEmoji emoji) {
        Objects.requireNonNull(emoji);
        Result blocked = blocked();
        if (blocked != null) return blocked;
        session.sendEmoji(emoji.serverId());
        return Result.SENT;
    }

    private Result blocked() {
        if (session.state() == ConnectionState.DISCONNECTED) return Result.DISCONNECTED;
        long now = nowMs();
        if (lastSentMs != Long.MIN_VALUE && now - lastSentMs < ChatSession.MIN_INTERVAL_MS) return Result.TOO_FAST;
        lastSentMs = now;
        return null;
    }

    @Override public boolean isMuted() { return session.isMuted(); }
    @Override public void setMuted(boolean muted) { session.setMuted(muted); }
    @Override public long nowMs() { return System.currentTimeMillis(); }
    @Override public void addOnUpdate(Runnable listener) { session.addOnUpdate(listener); }
    @Override public void removeOnUpdate(Runnable listener) { session.removeOnUpdate(listener); }
}
