package com.team10.tetris.multi;

import java.util.*;
import java.util.function.Consumer;
import com.team10.tetris.net.*;

/** 화면 전환과 독립된 다인 채팅 수신. 보내기 직후 기록하지 않고 서버 에코를 한 번만 기록한다. */
public final class RoomChatSession implements ConnectionChannel {
    private final ConnectionChannel channel;
    private final Deque<NetMessage> pending = new ArrayDeque<>();
    private final List<RoomChat.Event> entries = new ArrayList<>();
    /** entries와 같은 순서로, 받은 시각(ms). 게임 화면에서 오래된 글을 치우는 데 쓴다. */
    private final List<Long> receivedAt = new ArrayList<>();
    private final List<Runnable> listeners = new ArrayList<>();
    private Consumer<NetMessage> handler;
    private Runnable updated = () -> {};
    private int myId = -1;
    private String roomKey;
    private long lastSequence;
    private boolean muted;
    private RoomChat.Failure failure;

    public RoomChatSession(ConnectionChannel channel) {
        this.channel = Objects.requireNonNull(channel);
        channel.setOnMessage(this::receive);
    }
    public void enterRoom(String key, int myId) {
        if (!Objects.equals(roomKey, key)) { clear(); roomKey = key; }
        this.myId = myId;
    }
    public void clear() { roomKey = null; myId = -1; lastSequence = 0; entries.clear(); receivedAt.clear(); failure = null; fire(); }
    public List<RoomChat.Event> entries() { return List.copyOf(entries); }
    public Optional<RoomChat.Failure> failure() { return Optional.ofNullable(failure); }
    public void setMuted(boolean value) { muted = value; fire(); }
    public boolean isMuted() { return muted; }
    public void setOnUpdate(Runnable callback) { updated = callback == null ? () -> {} : callback; }
    /** 화면이 붙어 있는 동안만 알림을 받으려고 여러 곳이 등록·해제할 수 있다. */
    public void addOnUpdate(Runnable listener) { if (!listeners.contains(listener)) listeners.add(listener); }
    public void removeOnUpdate(Runnable listener) { listeners.remove(listener); }
    private void fire() { updated.run(); List.copyOf(listeners).forEach(Runnable::run); }
    /** entries()의 index번째 글을 받은 시각(ms). */
    public long receivedAtMs(int index) { return receivedAt.get(index); }
    public int myId() { return myId; }
    public void sendText(String text) { send(new RoomChat.Send(text, null)); }
    public void sendEmoji(String id) { send(new RoomChat.Send(null, id)); }
    private void receive(NetMessage message) {
        if (message instanceof RoomChat.Event event) {
            if (event.sequence() <= lastSequence) return;
            try {
                var clean = RoomChat.normalize(new RoomChat.Send(event.text(), event.emoji()));
                if (event.nickname() == null || event.senderId() < 1) return;
                String name = com.team10.tetris.profile.Nickname.clean(event.nickname());
                if (name.isEmpty() || name.length() > 12) return;
                event = new RoomChat.Event(event.sequence(), event.senderId(), name, clean.text(), clean.emoji());
            } catch (RoomChat.Rejected invalid) { return; }
            lastSequence = event.sequence();
            if (muted && event.senderId() != myId) return;
            entries.add(event); receivedAt.add(System.currentTimeMillis());
            if (entries.size() > 100) { entries.remove(0); receivedAt.remove(0); }
            failure = null; fire();
        } else if (message instanceof RoomChat.Failure rejected) {
            failure = rejected; fire();
        } else if (handler == null) {
            if (pending.size() >= 32) { channel.close(); return; }
            pending.add(message);
        } else handler.accept(message);
    }
    @Override public void send(NetMessage message) { channel.send(message); }
    @Override public void setOnMessage(Consumer<NetMessage> callback) {
        handler = callback;
        while (handler != null && !pending.isEmpty()) handler.accept(pending.remove());
    }
    @Override public void setOnStateChanged(Consumer<ConnectionState> callback) { channel.setOnStateChanged(callback); }
    @Override public ConnectionState state() { return channel.state(); }
    @Override public long latencyMs() { return channel.latencyMs(); }
    @Override public String remoteAddress() { return channel.remoteAddress(); }
    @Override public void close() { channel.close(); }
}
