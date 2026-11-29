package com.team10.tetris.multi;

import java.util.Locale;
import com.team10.tetris.net.NetMessage;

/** 다인 방 전용 요청/서버 응답. 발신자 정보는 Send에 넣지 않는다. */
public final class RoomChat {
    private RoomChat() { }
    public static final int MAX_TEXT = 100;
    public record Send(String text, String emoji) implements NetMessage { }
    public record Event(long sequence, int senderId, String nickname, String text, String emoji) implements NetMessage { }
    public record Failure(String code, String message) implements NetMessage { }
    public static final class Rejected extends IllegalArgumentException {
        public final String code;
        Rejected(String code, String message) { super(message); this.code = code; }
    }
    /** 시간은 호스트의 단조 시계만 사용한다. 글/이모티콘을 합쳐 좌석당 1초에 한 번 허용한다. */
    public static final class Limiter {
        private long lastSent;
        private boolean sent;
        public Send accept(Send request, long nowNanos) {
            Send accepted = normalize(request);
            if (sent && nowNanos - lastSent < 1_000_000_000L)
                throw new Rejected("CHAT_TOO_FAST", "채팅과 이모티콘은 1초에 한 번 보낼 수 있습니다.");
            lastSent = nowNanos; sent = true;
            return accepted;
        }
    }
    /** 수신 클라이언트도 내용은 재검증하지만 여러 발신자에게 하나의 쿨다운을 적용하지 않는다. */
    public static Send normalize(Send request) {
        if ((request.text() == null) == (request.emoji() == null))
            throw new Rejected("CHAT_INVALID", "글 또는 이모티콘 하나만 보내 주세요.");
        String text = null, emoji = null;
        if (request.text() != null) {
            if (request.text().length() > 4096) throw new Rejected("CHAT_TOO_LONG", "채팅은 100자까지 가능합니다.");
            StringBuilder clean = new StringBuilder();
            for (char c : request.text().toCharArray()) if (!Character.isISOControl(c)) clean.append(c);
            text = clean.toString().strip();
            if (text.isEmpty() || text.length() > MAX_TEXT)
                throw new Rejected("CHAT_INVALID", "채팅은 빈 글을 제외한 100자까지 가능합니다.");
        } else {
            if (request.emoji().length() > 32) throw new Rejected("CHAT_INVALID", "알 수 없는 이모티콘입니다.");
            emoji = switch (request.emoji().toLowerCase(Locale.ROOT)) {
                case "thumbs_up" -> "thumbs_up";
                case "thumbs_down", "boom" -> "thumbs_down";
                case "cry" -> "cry";
                case "laugh", "smile" -> "laugh";
                case "fire" -> "fire";
                case "question" -> "question";
                default -> throw new Rejected("CHAT_INVALID", "알 수 없는 이모티콘입니다.");
            };
        }
        return new Send(text, emoji);
    }
}
