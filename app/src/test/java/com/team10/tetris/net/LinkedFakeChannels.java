package com.team10.tetris.net;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;

/**
 * 서로 연결된 가짜 채널 한 쌍. 한쪽에서 보낸 메시지가 직렬화를 거쳐 다른 쪽 핸들러로 바로 전달된다.
 * 소켓 없이 한 스레드에서 서버·클라이언트 양쪽을 함께 돌려 볼 때 쓴다. (테스트 도구)
 *
 * <p>{@link ConnectionChannel} 계약을 따른다: 도착 순서대로 하나씩 전달, 핸들러 실행 중 교체하면 다음 메시지부터
 * 새 핸들러, 핸들러가 없으면 보관. 한쪽을 닫으면 양쪽이 {@link ConnectionState#DISCONNECTED}가 된다.
 */
public final class LinkedFakeChannels {

    private final End server = new End();
    private final End client = new End();

    public LinkedFakeChannels() {
        server.peer = client;
        client.peer = server;
    }

    public ConnectionChannel server() {
        return server;
    }

    public ConnectionChannel client() {
        return client;
    }

    /** 한쪽 끝. */
    private static final class End implements ConnectionChannel {
        private final Deque<NetMessage> inbox = new ArrayDeque<>();
        private End peer;
        private Consumer<NetMessage> onMessage;
        private Consumer<ConnectionState> onStateChanged = state -> { };
        private ConnectionState state = ConnectionState.CONNECTED;
        private long latencyMs = 1;
        private boolean dispatching;

        @Override
        public void send(NetMessage message) {
            if (state == ConnectionState.DISCONNECTED) return;
            peer.deliver(FakeConnectionChannel.roundTrip(message));
        }

        @Override
        public void setOnMessage(Consumer<NetMessage> handler) {
            onMessage = handler;
            drain();
        }

        @Override
        public void setOnStateChanged(Consumer<ConnectionState> handler) {
            onStateChanged = handler == null ? s -> { } : handler;
        }

        @Override
        public ConnectionState state() {
            return state;
        }

        @Override
        public long latencyMs() {
            return latencyMs;
        }

        @Override
        public void close() {
            changeState(ConnectionState.DISCONNECTED);
            peer.changeState(ConnectionState.DISCONNECTED);
        }

        private void deliver(NetMessage message) {
            if (state == ConnectionState.DISCONNECTED) return;
            inbox.add(message);
            drain();
        }

        private void changeState(ConnectionState newState) {
            if (state == newState || state == ConnectionState.DISCONNECTED) return;
            state = newState;
            onStateChanged.accept(newState);
        }

        private void drain() {
            if (dispatching) return;
            dispatching = true;
            try {
                while (onMessage != null && !inbox.isEmpty()) onMessage.accept(inbox.poll());
            } finally {
                dispatching = false;
            }
        }
    }
}
