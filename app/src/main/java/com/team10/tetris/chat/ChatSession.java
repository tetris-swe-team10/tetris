package com.team10.tetris.chat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import com.team10.tetris.net.ChatMessage;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.EmojiMessage;
import com.team10.tetris.net.NetMessage;
import com.team10.tetris.net.NicknameMessage;

/**
 * 한 연결의 채팅 기록과 보내기 규칙. 연결 통로를 감싸서 채팅·이모티콘 메시지만 가로채고, 나머지 메시지(대기실·게임)는
 * 원래 순서와 전달 계약({@link ConnectionChannel}) 그대로 뒤쪽 핸들러에 넘긴다. 그래서 대기실→게임→대기실로 핸들러가
 * 바뀌어도 채팅은 끊기지 않는다. FX 스레드에서 쓴다.
 *
 * <p>규칙(첫 버전, 값은 팀 합의 전): 글은 {@value #MAX_TEXT}자까지, 글·이모티콘 합쳐 {@value #MIN_INTERVAL_MS}ms에 한 번만 보낸다.
 * 받는 글은 제어 문자를 지우고 길이·이모티콘 id를 다시 확인한 뒤 틀리면 버린다. 기록은 최근 {@value #MAX_LOG}개만 둔다.
 * 채팅을 끄면({@link #setMuted}) 상대의 글·이모티콘을 기록하지 않는다. 게임 진행·공격 안내와는 상관없다.
 */
public final class ChatSession implements ConnectionChannel, ChatFeed {
    public static final int MAX_TEXT = 100;
    public static final int MIN_INTERVAL_MS = 1_000;
    public static final int MAX_LOG = 100;
    /** 닉네임 길이 상한(프로필의 닉네임 규칙과 같다). */
    public static final int MAX_NICKNAME = 12;
    /** 상대가 1초에 보낼 수 있다고 인정하는 글·이모티콘 수(받는 쪽 제한). */
    public static final int MAX_INCOMING_PER_SECOND = 5;

    /** 보내기 결과. */
    public enum Result { SENT, EMPTY, TOO_LONG, TOO_FAST, DISCONNECTED }

    /** 기록 한 줄. 글이면 text, 이모티콘이면 emoji가 채워진다. */
    public record Entry(boolean mine, String text, ChatEmoji emoji, long atMs) {
        public boolean isEmoji() { return emoji != null; }
    }

    private final ConnectionChannel channel;
    private final LongSupplier clock;
    private final Deque<NetMessage> pending = new ArrayDeque<>();
    private final List<Entry> log = new ArrayList<>();
    private final Deque<Long> incomingTimes = new ArrayDeque<>();
    private Consumer<NetMessage> handler;
    private final List<Runnable> updateListeners = new ArrayList<>();
    private final List<Runnable> nameListeners = new ArrayList<>();
    private String myNickname, peerNickname;
    private boolean muted;
    private long lastSentMs = Long.MIN_VALUE;

    public ChatSession(ConnectionChannel channel) {
        this(channel, System::currentTimeMillis);
    }

    public ChatSession(ConnectionChannel channel, LongSupplier clock) {
        this.channel = Objects.requireNonNull(channel);
        this.clock = Objects.requireNonNull(clock);
        channel.setOnMessage(this::onIncoming);
    }

    // ---- 보내기 ----

    @Override
    public Result sendText(String raw) {
        String text = clean(raw);
        if (text.isEmpty()) return Result.EMPTY;
        if (text.length() > MAX_TEXT) return Result.TOO_LONG;
        Result blocked = blocked();
        if (blocked != null) return blocked;
        channel.send(new ChatMessage(text));
        record(new Entry(true, text, null, clock.getAsLong()));
        return Result.SENT;
    }

    @Override
    public Result sendEmoji(ChatEmoji emoji) {
        Objects.requireNonNull(emoji);
        Result blocked = blocked();
        if (blocked != null) return blocked;
        channel.send(new EmojiMessage(emoji.serverId()));
        record(new Entry(true, null, emoji, clock.getAsLong()));
        return Result.SENT;
    }

    private Result blocked() {
        if (channel.state() == ConnectionState.DISCONNECTED) return Result.DISCONNECTED;
        long now = clock.getAsLong();
        if (lastSentMs != Long.MIN_VALUE && now - lastSentMs < MIN_INTERVAL_MS) return Result.TOO_FAST;
        lastSentMs = now;
        return null;
    }

    // ---- 받기 ----

    private void onIncoming(NetMessage message) {
        // 받는 쪽 제한: 고친 상대 빌드가 아주 빠르게 보내도 기록과 화면이 계속 밀리지 않게 1초에 {@value #MAX_INCOMING_PER_SECOND}개만 받는다.
        if ((message instanceof ChatMessage || message instanceof EmojiMessage) && !allowIncoming()) return;
        if (message instanceof ChatMessage chat) {
            String text = clean(chat.text());
            if (!muted && !text.isEmpty() && text.length() <= MAX_TEXT) record(new Entry(false, text, null, clock.getAsLong()));
        } else if (message instanceof EmojiMessage emoji) {
            ChatEmoji.fromId(emoji.id()).filter(known -> !muted)
                    .ifPresent(known -> record(new Entry(false, null, known, clock.getAsLong())));
        } else if (message instanceof NicknameMessage nickname) {
            String name = clean(nickname.nickname());
            if (!name.isEmpty() && name.length() <= MAX_NICKNAME) {
                peerNickname = name;
                nameListeners.forEach(Runnable::run);
            }
        } else if (handler == null) {
            pending.add(message);
        } else {
            handler.accept(message);
        }
    }

    private boolean allowIncoming() {
        long now = clock.getAsLong();
        while (!incomingTimes.isEmpty() && now - incomingTimes.peekFirst() >= 1_000) incomingTimes.pollFirst();
        if (incomingTimes.size() >= MAX_INCOMING_PER_SECOND) return false;
        incomingTimes.addLast(now);
        return true;
    }

    /**
     * 제어 문자(줄바꿈 포함)와 눈에 안 보이거나 글자 방향을 바꾸는 서식 문자(폭 0 문자, 방향 바꿈 U+202E 등)·줄/문단 구분 문자를
     * 지우고 앞뒤 공백을 뺀다. 이런 문자로 다른 이름이나 글처럼 보이게 하는 것을 막는다.
     */
    static String clean(String raw) {
        StringBuilder out = new StringBuilder();
        for (char c : raw.toCharArray()) {
            int type = Character.getType(c);
            if (!Character.isISOControl(c) && type != Character.FORMAT && type != Character.LINE_SEPARATOR
                    && type != Character.PARAGRAPH_SEPARATOR) out.append(c);
        }
        return out.toString().strip();
    }

    private void record(Entry entry) {
        log.add(entry);
        if (log.size() > MAX_LOG) log.remove(0);
        updateListeners.forEach(Runnable::run);
    }

    // ---- 상태 ----

    /** 오래된 것부터 최근 {@value #MAX_LOG}개. */
    public List<Entry> entries() { return List.copyOf(log); }

    @Override
    public List<Line> lines() {
        return log.stream().map(e -> new Line(e.mine(), e.mine() ? myName() : peerName(), e.text(), e.emoji(), e.atMs())).toList();
    }

    @Override
    public boolean isMuted() { return muted; }

    /** 이 세션이 쓰는 현재 시각(ms). 기록의 시각과 같은 시계다. */
    @Override
    public long nowMs() { return clock.getAsLong(); }

    @Override
    public void setMuted(boolean muted) {
        this.muted = muted;
        updateListeners.forEach(Runnable::run);
    }

    /** 기록이나 끄기 상태가 바뀔 때 부른다(여러 곳이 등록할 수 있다). */
    @Override
    public void addOnUpdate(Runnable listener) {
        if (!updateListeners.contains(Objects.requireNonNull(listener))) updateListeners.add(listener);
    }

    /** 화면이 사라질 때 등록을 지운다(안 지우면 재대전할 때마다 지난 화면이 계속 다시 그려진다). */
    @Override
    public void removeOnUpdate(Runnable listener) { updateListeners.remove(listener); }

    /** 등록된 갱신 알림 수(테스트용). */
    int updateListenerCount() { return updateListeners.size(); }

    /** 내 닉네임을 정하고 상대에게 알린다. 비었거나 {@value #MAX_NICKNAME}자를 넘으면 무시한다. */
    public void setMyNickname(String raw) {
        String name = clean(raw);
        if (name.isEmpty() || name.length() > MAX_NICKNAME) return;
        myNickname = name;
        if (channel.state() != ConnectionState.DISCONNECTED) channel.send(new NicknameMessage(name));
        nameListeners.forEach(Runnable::run);
    }

    /** 화면에 보일 내 이름·상대 이름. 닉네임을 모르면 「나」·「상대」. */
    public String myName() { return myNickname != null ? myNickname : "나"; }
    public String peerName() { return peerNickname != null ? peerNickname : "상대"; }

    /** 내·상대 닉네임이 바뀔 때만 부른다(화면의 이름 표시를 다시 그리기 위해). */
    public void addOnNameChange(Runnable listener) { nameListeners.add(Objects.requireNonNull(listener)); }

    // ---- ConnectionChannel: 채팅이 아닌 메시지는 그대로 전달 ----

    @Override public void send(NetMessage message) { channel.send(message); }

    @Override
    public void setOnMessage(Consumer<NetMessage> newHandler) {
        handler = newHandler;
        while (handler != null && !pending.isEmpty()) handler.accept(pending.poll());
    }

    @Override public void setOnStateChanged(Consumer<ConnectionState> stateHandler) { channel.setOnStateChanged(stateHandler); }
    @Override public ConnectionState state() { return channel.state(); }
    @Override public long latencyMs() { return channel.latencyMs(); }
    @Override public String remoteAddress() { return channel.remoteAddress(); }
    @Override public void close() { channel.close(); }
}
