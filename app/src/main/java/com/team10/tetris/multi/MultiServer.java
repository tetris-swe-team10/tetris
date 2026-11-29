package com.team10.tetris.multi;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.SecureRandom;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import com.team10.tetris.net.SocketConnectionChannel;

/**
 * 방장 PC 안에서 도는 다인 대전 서버. 포트를 열고 여러 접속을 받아 {@link MultiRoom}에 넘긴다.
 *
 * <p>방 상태는 서버 전용 스레드 하나에서만 바꾼다: 접속 채널의 콜백, 시간제한 점검이 모두 이 스레드에서 실행된다.
 * 방장도 이 서버에 localhost로 접속하는 참가자이며, 입장할 때 {@link #hostKey()}를 보내 방장이 된다.
 * 방장이 나가거나 {@link #close()}하면 모든 연결을 끊는다.
 */
public final class MultiServer implements AutoCloseable {

    private final ServerSocket serverSocket;
    private final ScheduledExecutorService loop;
    private final MultiRoom room;
    private final long hostKey;
    private final String roomCode;
    private volatile boolean closed;

    private MultiServer(ServerSocket serverSocket, long hostKey, String roomCode) {
        this.serverSocket = serverSocket;
        this.hostKey = hostKey;
        this.roomCode = roomCode;
        this.room = new MultiRoom(hostKey, roomCode);
        this.loop = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "multi-room");
            thread.setDaemon(true);
            return thread;
        });
        room.setOnClosed(this::close);
    }

    /**
     * 서버를 연다. 포트를 열 수 없으면 바로 예외를 던진다.
     *
     * @param port 0이면 비어 있는 포트를 자동 선택한다({@link #port()}로 확인)
     */
    public static MultiServer open(int port) throws IOException {
        long key;
        SecureRandom random = new SecureRandom();
        do {
            key = random.nextLong();
        } while (key == 0);
        String code = String.format(java.util.Locale.ROOT, "%06d", random.nextInt(1_000_000));
        MultiServer server = new MultiServer(new ServerSocket(port), key, code);
        server.start();
        return server;
    }

    private void start() {
        long[] previous = {System.nanoTime()};
        loop.scheduleAtFixedRate(() -> {
            long now = System.nanoTime();
            int elapsed = (int) TimeUnit.NANOSECONDS.toMillis(now - previous[0]);
            previous[0] += TimeUnit.MILLISECONDS.toNanos(elapsed);
            room.advance(elapsed);
        }, MultiRoom.TICK_MS, MultiRoom.TICK_MS, TimeUnit.MILLISECONDS);
        Thread accept = new Thread(this::acceptLoop, "multi-accept");
        accept.setDaemon(true);
        accept.start();
    }

    private void acceptLoop() {
        while (!closed && !serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                execute(() -> room.attach(SocketConnectionChannel.accepted(socket, this::execute)));
            } catch (IOException e) {
                // 한 접속의 일시 오류(중단된 연결 등)로 방 전체를 닫지 않는다. 서버 소켓이 닫혔으면 루프가 끝난다.
                if (closed || serverSocket.isClosed()) return;
                try { Thread.sleep(50); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); return; }
            }
        }
    }

    /** 서버 스레드에서 실행한다. 이미 닫혔으면 무시한다. */
    private void execute(Runnable task) {
        try {
            loop.execute(task);
        } catch (RejectedExecutionException ignored) {
            // 서버가 닫힌 뒤 도착한 콜백은 버린다.
        }
    }

    /** 실제로 연 포트. */
    public int port() {
        return serverSocket.getLocalPort();
    }

    /** 손님이 입장할 때 입력하는 방 코드(숫자 6자리). 방장 화면에 보여 준다. 같은 네트워크의 낯선 사람이 방을 채우는 것을 막는다. */
    public String roomCode() {
        return roomCode;
    }

    /** 방장 입장용 열쇠. 방장 클라이언트만 안다. */
    public long hostKey() {
        return hostKey;
    }

    public boolean closed() {
        return closed;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        try {
            serverSocket.close();
        } catch (IOException ignored) {
            // 이미 닫힌 포트
        }
        execute(room::close);
        loop.shutdown();
    }
}
