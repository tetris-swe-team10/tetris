package com.team10.tetris.server;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.function.Consumer;
import com.team10.tetris.net.*;

/** MultiRoom과 서버 소유 MultiMatch를 잇는 내부 채널. 외부 클라이언트 보드를 엔진으로 받지 않는다. */
final class RoomChannel implements ConnectionChannel {
    private RoomChannel peer;
    private boolean closed, dispatching;
    private final Queue<NetMessage> inbox = new ArrayDeque<>();
    private Consumer<NetMessage> handler;
    private Consumer<ConnectionState> stateChanged = state -> { };

    static RoomChannel[] pair() {
        RoomChannel a = new RoomChannel(), b = new RoomChannel();
        a.peer = b; b.peer = a;
        return new RoomChannel[]{a, b};
    }
    @Override public void send(NetMessage message) {
        if (closed) return;
        peer.inbox.add(message); peer.drain();
    }
    @Override public void setOnMessage(Consumer<NetMessage> handler) { this.handler = handler; drain(); }
    private void drain() {
        if (dispatching) return;
        dispatching = true;
        try { while (!closed && handler != null && !inbox.isEmpty()) handler.accept(inbox.remove()); }
        finally { dispatching = false; }
    }
    @Override public void setOnStateChanged(Consumer<ConnectionState> handler) { stateChanged = handler; }
    @Override public ConnectionState state() { return closed ? ConnectionState.DISCONNECTED : ConnectionState.CONNECTED; }
    @Override public long latencyMs() { return 0; }
    @Override public void close() {
        if (closed) return;
        closed = true; peer.closed = true;
        inbox.clear(); peer.inbox.clear();
        stateChanged.accept(ConnectionState.DISCONNECTED);
        peer.stateChanged.accept(ConnectionState.DISCONNECTED);
    }
}
