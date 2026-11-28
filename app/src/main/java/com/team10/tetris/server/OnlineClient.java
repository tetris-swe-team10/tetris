package com.team10.tetris.server;

import java.util.concurrent.Executor;
import java.util.function.Consumer;
import com.team10.tetris.net.*;
import com.team10.tetris.multi.RoomChatSession;

/** Claude 화면에서 사용할 비동기 클라이언트. 콜백 실행기는 UI라면 Platform::runLater를 넘긴다. */
public final class OnlineClient implements AutoCloseable {
    private final RoomChatSession channel;
    private OnlineClient(ConnectionChannel channel) { this.channel = new RoomChatSession(channel); }
    public RoomChatSession chat() { return channel; }
    public static OnlineClient connect(String host, int port, boolean tls, Executor executor) {
        if (!tls && !java.util.Set.of("localhost", "127.0.0.1", "::1").contains(host))
            throw new IllegalArgumentException("Remote servers require TLS");
        return new OnlineClient(SocketConnectionChannel.connectDedicated(host, port, 5000, tls, executor));
    }
    public void send(NetMessage request) { channel.send(request); }
    public void onMessage(Consumer<NetMessage> listener) {
        channel.setOnMessage(listener == null ? null : message -> {
            if (message instanceof OnlineProtocol.RoomState room) channel.enterRoom(room.room().code(), room.myId());
            else if (message instanceof OnlineProtocol.LeftRoom) channel.clear();
            listener.accept(message);
        });
    }
    public void onStateChanged(Consumer<ConnectionState> listener) { channel.setOnStateChanged(listener); }
    public ConnectionState state() { return channel.state(); }
    public long latencyMs() { return channel.latencyMs(); }
    @Override public void close() { channel.close(); }
}
